package com.mobtactics.mc;

import com.mobtactics.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * The 3D board: a platform with 7x8 cells (2x2 blocks each), a bench strip on the player's side, and
 * "puppet" mobs that visualise the simulation. Rows run along +X (home rows nearest the player), columns along +Z.
 */
final class Arena {
    static final int CELL = 2, COLS = 7, ROWS = 8;
    private static final int FLAGS = 18;   // send to clients, no neighbour updates

    final ServerLevel level;
    final int ax, ay, az;     // ax,az = min corner of the board; ay = floor block Y
    private final int xMin, xMax, zMin, zMax, yMax;
    private BlockState[] saved;
    private BlockState homeDark, homeLight, awayDark, awayLight;
    private final Map<String, Puppet> puppets = new HashMap<>();
    private int syncTick;

    private static final class Puppet {
        Entity e;
        Champ champ;
        boolean ally;
        String lastName = "";
        double lastYaw = Double.NaN;
    }

    Arena(ServerLevel level, BlockPos playerPos) {
        this.level = level;
        this.ax = playerPos.getX() + 4;
        this.az = playerPos.getZ() - 7;
        this.ay = playerPos.getY() - 1;
        xMin = ax - 4; xMax = ax + ROWS * CELL; zMin = az - 1; zMax = az + COLS * CELL; yMax = ay + 8;
    }

    private int idx(int x, int y, int z) {
        return ((x - xMin) * (yMax - ay + 1) + (y - ay)) * (zMax - zMin + 1) + (z - zMin);
    }

    void build() {
        int nx = xMax - xMin + 1, ny = yMax - ay + 1, nz = zMax - zMin + 1;
        saved = new BlockState[nx * ny * nz];
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState border = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        BlockState benchA = Fx.block("LIGHT_BLUE_CONCRETE", "LAPIS_BLOCK", "PRISMARINE");
        BlockState benchB = Fx.block("CYAN_CONCRETE", "DARK_PRISMARINE", "WARPED_PLANKS");
        homeDark = Fx.block("GREEN_CONCRETE", "MOSS_BLOCK", "EMERALD_BLOCK");
        homeLight = Fx.block("LIME_CONCRETE", "GRASS_BLOCK", "SLIME_BLOCK");
        awayDark = Fx.block("RED_CONCRETE", "RED_NETHER_BRICKS", "NETHERRACK");
        awayLight = Fx.block("ORANGE_CONCRETE", "NETHER_BRICKS", "CRIMSON_PLANKS");
        for (int x = xMin; x <= xMax; x++)
            for (int y = ay; y <= yMax; y++)
                for (int z = zMin; z <= zMax; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    saved[idx(x, y, z)] = level.getBlockState(pos);
                    BlockState st;
                    if (y > ay) st = air;
                    else st = floor(x, z, border, benchA, benchB);
                    level.setBlock(pos, st, FLAGS);
                }
    }

    private BlockState floor(int x, int z, BlockState border, BlockState benchA, BlockState benchB) {
        int rx = x - ax, rz = z - az;
        if (rz >= 0 && rz < COLS * CELL) {
            if (rx >= 0 && rx < ROWS * CELL) {
                int r = rx / CELL, c = rz / CELL;
                boolean dark = ((r + c) & 1) == 0;
                boolean home = r < 4;
                if (home) return dark ? homeDark : homeLight;
                return dark ? awayDark : awayLight;
            }
            if (rx >= -3 && rx < -1) return (((rz / 2) & 1) == 0 ? benchA : benchB);
        }
        return border;
    }

    void teardown() {
        removeAllPuppets();
        cleanupTagged(level);
        if (saved == null) return;
        try {
            for (int x = xMin; x <= xMax; x++)
                for (int y = ay; y <= yMax; y++)
                    for (int z = zMin; z <= zMax; z++) {
                        BlockState st = saved[idx(x, y, z)];
                        if (st != null) level.setBlock(new BlockPos(x, y, z), st, FLAGS);
                    }
        } catch (Throwable t) {
            MobTactics.LOG.warn("Arena restore failed: {}", t.toString());
        }
        saved = null;
    }

    static void cleanupTagged(ServerLevel level) {
        try {
            List<Entity> kill = new ArrayList<>();
            for (Entity e : level.getAllEntities()) if (Fx.isPuppet(e)) kill.add(e);
            for (Entity e : kill) e.discard();
        } catch (Throwable t) {
            MobTactics.LOG.warn("cleanup failed: {}", t.toString());
        }
    }

    // ---------- world coordinates ----------
    private double wx(double row) { return ax + row * CELL + CELL / 2.0; }
    private double wz(double col) { return az + col * CELL + CELL / 2.0; }
    private double benchX() { return ax - 2.0; }
    private double benchZ(int i) { return az + (i + 0.5) * (COLS * CELL) / (double) Unit.BENCH_SIZE; }
    private double floorY() { return ay + 1.0; }

    // ---------- puppets ----------
    private void removeAllPuppets() {
        for (Puppet p : puppets.values()) kill(p);
        puppets.clear();
    }

    private void kill(Puppet p) {
        try { if (p.e != null) p.e.discard(); } catch (Throwable ignored) { }
    }

    private Puppet ensure(String key, Champ champ, boolean ally) {
        Puppet p = puppets.get(key);
        if (p != null) return p;
        Entity e = Fx.create(level, champ.mob);
        if (e == null) return null;
        Fx.freeze(e);
        e.setPos(ax, floorY(), az);
        try { level.addFreshEntity(e); } catch (Throwable t) { MobTactics.LOG.warn("addFreshEntity failed: {}", t.toString()); return null; }
        p = new Puppet();
        p.e = e; p.champ = champ; p.ally = ally;
        puppets.put(key, p);
        return p;
    }

    void sync(Game g) {
        syncTick++;
        Battle b = g.battle;
        boolean fighting = b != null && (g.phase == Game.Phase.COMBAT || g.phase == Game.Phase.RESULT);
        Set<String> want = new HashSet<>();
        try {
            if (fighting) syncBattle(b, want);
            else syncBoard(g.me(), want);
        } catch (Throwable t) {
            MobTactics.LOG.warn("arena sync failed: {}", t.toString());
        }
        Iterator<Map.Entry<String, Puppet>> it = puppets.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            if (!want.contains(en.getKey())) { kill(en.getValue()); it.remove(); }
        }
        for (Puppet p : puppets.values()) { try { p.e.clearFire(); } catch (Throwable ignored) { } }
    }

    private static String stars(int n) { return "\u2605".repeat(n); }

    private void syncBoard(PlayerState me, Set<String> want) {
        for (Unit u : me.allUnits()) {
            String key = "u" + u.id;
            want.add(key);
            Puppet p = ensure(key, u.champ, true);
            if (p == null) continue;
            double x, z;
            if (u.onBoard()) { x = wx(u.row()); z = wz(u.col()); }
            else { x = benchX(); z = benchZ(u.slot); }
            p.e.setPos(x, floorY(), z);
            Fx.face(p.e, -90);
            String nm = "\u00a7a" + u.champ.name + " \u00a7e" + stars(u.star)
                    + (u.items.isEmpty() ? "" : " \u00a7d[" + u.items.size() + "]");
            if (!nm.equals(p.lastName)) { p.lastName = nm; Fx.name(p.e, nm); }
        }
    }

    private void syncBattle(Battle b, Set<String> want) {
        for (Battle.CUnit cu : b.units) {
            if (!cu.alive) continue;
            String key = "b" + cu.id;
            want.add(key);
            Puppet p = ensure(key, cu.champ, cu.team == 0);
            if (p == null) continue;
            double t = 1.0;
            int since = b.tick - cu.moveStart;
            if (since >= 0 && since < Battle.MOVE_TICKS) t = (since + 1) / (double) Battle.MOVE_TICKS;
            double row = cu.fromY + (cu.y - cu.fromY) * t;
            double col = cu.fromX + (cu.x - cu.fromX) * t;
            double x = wx(row), z = wz(col);
            p.e.setPos(x, floorY(), z);
            if (cu.target != null && cu.target.alive) {
                double dx = wx(cu.target.y) - x, dz = wz(cu.target.x) - z;
                if (dx * dx + dz * dz > 0.01) Fx.face(p.e, Math.toDegrees(Math.atan2(-dx, dz)));
            }
            if (syncTick % 4 == 0 || p.lastName.isEmpty()) {
                String nm = (cu.team == 0 ? "\u00a7a" : "\u00a7c") + cu.name + " \u00a7e" + stars(cu.star)
                        + " \u00a7f" + (int) Math.ceil(cu.hp) + (cu.shield > 0 ? "\u00a7b+" + (int) cu.shield : "");
                if (!nm.equals(p.lastName)) { p.lastName = nm; Fx.name(p.e, nm); }
            }
        }
        for (Battle.BEvent ev : b.drainEvents()) {
            Puppet a = puppets.get("b" + ev.a()), t = puppets.get("b" + ev.b());
            switch (ev.type()) {
                case DAMAGE -> {
                    if (ev.auto() && a != null) Fx.swing(a.e);
                    if (t != null) Fx.particle(level, ev.crit() ? "CRIT" : "DAMAGE_INDICATOR", t.e.getX(), t.e.getY() + 1.0, t.e.getZ(), ev.crit() ? 8 : 2);
                }
                case CAST -> { if (a != null) { Fx.swing(a.e); Fx.particle(level, "ENCHANT", a.e.getX(), a.e.getY() + 1.2, a.e.getZ(), 20); } }
                case HEAL -> { if (t != null) Fx.particle(level, "HEART", t.e.getX(), t.e.getY() + 1.4, t.e.getZ(), 3); }
                case STUN -> { if (t != null) Fx.particle(level, "ANGRY_VILLAGER", t.e.getX(), t.e.getY() + 1.6, t.e.getZ(), 3); }
                case DEATH -> {
                    Puppet d = puppets.remove("b" + ev.b());
                    if (d != null) { Fx.particle(level, "POOF", d.e.getX(), d.e.getY() + 0.8, d.e.getZ(), 15); kill(d); }
                }
                default -> { }
            }
        }
    }
}
