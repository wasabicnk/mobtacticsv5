package com.mobtactics.core;

import java.util.*;

/** Deterministic-ish auto battle on a 7x8 grid. Home owns rows 0..3, away owns rows 4..7. */
public final class Battle {
    public static final int W = 7, H = 8, MAX_TICKS = 900, SUDDEN_DEATH = 500, MOVE_TICKS = 10;

    public enum BType { DAMAGE, CAST, HEAL, DEATH, STUN, LEAP, MISS }

    public record BEvent(BType type, int a, int b, double v, boolean crit, boolean auto) {}

    /** Team-wide modifiers (from augments). */
    public static final class Buff {
        public double hpPct, adPct, asPct, regenPct;
        public int mana, armor, mr;
        public boolean traitBonus;

        public static Buff of(Set<Augment> a) {
            Buff b = new Buff();
            if (a == null) return b;
            if (a.contains(Augment.FORTRESS)) b.hpPct += 0.15;
            if (a.contains(Augment.SHARPENED)) b.adPct += 0.12;
            if (a.contains(Augment.HASTE)) b.asPct += 0.15;
            if (a.contains(Augment.MANA_POTION)) b.mana += 15;
            if (a.contains(Augment.REGEN)) b.regenPct += 0.02;
            if (a.contains(Augment.RESILIENT)) { b.armor += 20; b.mr += 20; }
            if (a.contains(Augment.TRAIT_BOOST)) b.traitBonus = true;
            return b;
        }
    }

    public static final class CUnit {
        public int id;            // unique in this battle
        public int unitId;        // owning Unit id (0 for creeps)
        public int team;          // 0 home, 1 away
        public Champ champ;
        public int star;
        public String name;
        public int x, y, fromX, fromY, moveStart = -100;
        public double hp, maxHp, shield, mana, maxMana;
        public double ad, as, armor, mr, crit = 0.05, critDmg = 1.5, ap, dodge, lifesteal, dr, burnPct, regenPct;
        public int range;
        public int atkCd, moveCd, stun, frenzy;
        public boolean alive = true, leap;
        public CUnit target;
        public List<String> itemNames = new ArrayList<>();
    }

    public final List<CUnit> units = new ArrayList<>();
    public final List<BEvent> events = new ArrayList<>();
    private final CUnit[][] grid = new CUnit[W][H];
    private final Random rng;
    public int tick;
    public boolean over;
    /** 0 home won, 1 away won, 2 draw. */
    public int winner = -1;

    public Battle(List<Unit> home, Buff hb, List<Unit> away, Buff ab, double awayScale, Random rng) {
        this.rng = rng;
        build(home, hb, 0, 1.0);
        build(away, ab, 1, awayScale);
        for (CUnit u : units) if (u.leap && u.alive) leap(u);
        // never start in an "already over" state with empty teams
        checkEnd();
    }

    private void build(List<Unit> team, Buff buff, int side, double scale) {
        Map<Trait, Set<Integer>> counts = new EnumMap<>(Trait.class);
        for (Unit u : team) {
            if (u.champ.creep) continue;
            counts.computeIfAbsent(u.champ.origin, k -> new HashSet<>()).add(u.champ.idx);
            counts.computeIfAbsent(u.champ.role, k -> new HashSet<>()).add(u.champ.idx);
        }
        Map<Trait, Integer> lvl = new EnumMap<>(Trait.class);
        for (var e : counts.entrySet()) {
            int n = e.getValue().size() + (buff.traitBonus ? 1 : 0);
            lvl.put(e.getKey(), e.getKey().level(n));
        }
        List<CUnit> mine = new ArrayList<>();
        for (Unit u : team) {
            CUnit c = make(u, side, scale, buff);
            if (!u.champ.creep) {
                applyTrait(c, u.champ.origin, lvl.getOrDefault(u.champ.origin, -1));
                applyTrait(c, u.champ.role, lvl.getOrDefault(u.champ.role, -1));
            }
            c.hp = c.maxHp;
            mine.add(c);
        }
        for (CUnit c : mine) { units.add(c); }
    }

    private static final double[][] T = {
        // role: hp, ad, armor, mr, as, range, maxMana, startMana, crit
        {650, 50, 35, 25, 0.75, 1, 80, 20, 0.05},   // WARRIOR
        {480, 52, 20, 20, 0.85, 4, 80, 0, 0.05},    // ARCHER
        {450, 38, 15, 20, 0.65, 3, 60, 10, 0.05},   // MAGE
        {520, 62, 25, 20, 0.90, 1, 80, 20, 0.15},   // ASSASSIN
        {800, 36, 55, 40, 0.60, 1, 70, 30, 0.05},   // GUARDIAN
    };

    private static double[] tmpl(Trait role) {
        return switch (role) {
            case WARRIOR -> T[0]; case ARCHER -> T[1]; case MAGE -> T[2]; case ASSASSIN -> T[3]; default -> T[4];
        };
    }

    private int nextId = 1;

    private CUnit make(Unit u, int side, double scale, Buff buff) {
        double[] t = tmpl(u.champ.role);
        int cost = u.champ.cost;
        double starMul = Math.pow(1.8, u.star - 1);
        double hp = t[0] * (1 + 0.65 * (cost - 1)) * starMul;
        double ad = t[1] * (1 + 0.50 * (cost - 1)) * starMul;
        CUnit c = new CUnit();
        c.id = nextId++;
        c.unitId = u.champ.creep ? 0 : u.id;
        c.team = side;
        c.champ = u.champ;
        c.star = u.star;
        c.name = u.champ.name;
        c.armor = t[2] + buff.armor;
        c.mr = t[3] + buff.mr;
        c.as = t[4];
        c.range = (int) t[5];
        c.maxMana = t[6];
        c.mana = t[7] + buff.mana;
        c.crit = t[8];
        int bonusHp = 0, bonusAdPct = 0, bonusAs = 0, bonusAp = 0, bonusMana = 0, bonusArmor = 0, bonusMr = 0, bonusCrit = 0, ls = 0;
        for (Item it : u.items) {
            bonusHp += it.hp(); bonusAdPct += it.adPct(); bonusAs += it.asPct(); bonusAp += it.ap();
            bonusMana += it.mana(); bonusArmor += it.armor(); bonusMr += it.mr(); bonusCrit += it.crit(); ls += it.lifesteal();
            c.itemNames.add(it.name());
        }
        c.maxHp = (hp * scale + bonusHp) * (1 + buff.hpPct);
        c.ad = ad * scale * (1 + bonusAdPct / 100.0 + buff.adPct);
        c.as *= 1 + bonusAs / 100.0 + buff.asPct;
        c.ap = bonusAp;
        c.mana += bonusMana;
        c.armor += bonusArmor;
        c.mr += bonusMr;
        c.crit += bonusCrit / 100.0;
        c.lifesteal = ls / 100.0;
        c.regenPct = buff.regenPct;
        int col = u.col(), row = u.row();
        if (side == 0) { c.x = col; c.y = row; } else { c.x = W - 1 - col; c.y = H - 1 - row; }
        c.fromX = c.x; c.fromY = c.y;
        grid[c.x][c.y] = c;
        return c;
    }

    private void applyTrait(CUnit c, Trait t, int l) {
        if (l < 0) return;
        switch (t) {
            case UNDEAD -> c.lifesteal += new double[]{0.10, 0.20, 0.35}[l];
            case NETHER -> c.burnPct += new double[]{0.02, 0.04, 0.07}[l];
            case ENDER -> c.dodge += new double[]{0.15, 0.25, 0.40}[l];
            case ILLAGER -> c.ap += new int[]{30, 60, 100}[l];
            case WILD -> c.as *= 1 + new double[]{0.15, 0.30, 0.50}[l];
            case AQUATIC -> c.shield += new int[]{150, 400}[l];
            case WARRIOR -> c.armor += new int[]{20, 45, 80}[l];
            case ARCHER -> c.ad *= 1 + new double[]{0.25, 0.60}[l];
            case MAGE -> { c.ap += new int[]{25, 60}[l]; c.mana += new int[]{20, 40}[l]; }
            case ASSASSIN -> { c.crit += new double[]{0.20, 0.40}[l]; c.leap = true; }
            case GUARDIAN -> c.dr += new double[]{0.15, 0.30}[l];
        }
    }

    // ---------- helpers ----------
    private static int cheb(CUnit a, CUnit b) { return Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)); }
    private static int dist2(CUnit a, CUnit b) { int dx = a.x - b.x, dy = a.y - b.y; return dx * dx + dy * dy; }

    private List<CUnit> alive(int team) {
        List<CUnit> l = new ArrayList<>();
        for (CUnit u : units) if (u.alive && u.team == team) l.add(u);
        return l;
    }

    public int survivors(int team) { return alive(team).size(); }

    private CUnit nearestEnemy(CUnit u) {
        CUnit best = null;
        for (CUnit e : units) {
            if (!e.alive || e.team == u.team) continue;
            if (best == null || cheb(u, e) < cheb(u, best)
                    || (cheb(u, e) == cheb(u, best) && (dist2(u, e) < dist2(u, best)
                    || (dist2(u, e) == dist2(u, best) && e.id < best.id)))) best = e;
        }
        return best;
    }

    private void leap(CUnit u) {
        CUnit tgt = null;
        for (CUnit e : units) {
            if (!e.alive || e.team == u.team) continue;
            int back = u.team == 0 ? e.y : -e.y;      // enemy "deepest" from u's point of view
            int bb = tgt == null ? Integer.MIN_VALUE : (u.team == 0 ? tgt.y : -tgt.y);
            if (tgt == null || back > bb) tgt = e;
        }
        if (tgt == null) return;
        int bx = -1, by = -1, bestD = Integer.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            if (dx == 0 && dy == 0) continue;
            int nx = tgt.x + dx, ny = tgt.y + dy;
            if (nx < 0 || ny < 0 || nx >= W || ny >= H || grid[nx][ny] != null) continue;
            int d = Math.abs(nx - u.x) + Math.abs(ny - u.y);
            if (d < bestD) { bestD = d; bx = nx; by = ny; }
        }
        if (bx < 0) return;
        grid[u.x][u.y] = null;
        u.fromX = u.x; u.fromY = u.y;
        u.x = bx; u.y = by;
        grid[bx][by] = u;
        u.moveStart = 0;
        u.moveCd = 6;
        events.add(new BEvent(BType.LEAP, u.id, tgt.id, 0, false, false));
    }

    // ---------- simulation ----------
    public void run() {
        while (!over) step();
    }

    public void step() {
        if (over) return;
        tick++;
        if (tick > SUDDEN_DEATH && tick % 20 == 0) {
            // sudden death: everyone bleeds a growing share of max HP so no fight stalls forever
            double pct = 0.02 * ((tick - SUDDEN_DEATH) / 20 + 1);
            for (CUnit u : units) if (u.alive) damage(null, u, u.maxHp * pct, 2, false, false, false);
        }
        int n = units.size();
        int off = tick % Math.max(1, n);
        for (int k = 0; k < n; k++) {
            CUnit u = units.get((k + off) % n);
            if (!u.alive) continue;
            if (u.regenPct > 0 && tick % 20 == 0) heal(u, u, u.maxHp * u.regenPct);
            if (u.stun > 0) { u.stun--; continue; }
            if (u.frenzy > 0) u.frenzy--;
            if (u.atkCd > 0) u.atkCd--;
            if (u.moveCd > 0) u.moveCd--;
            if (u.maxMana > 0 && u.mana >= u.maxMana && u.moveCd <= 0) { cast(u); continue; }
            CUnit t = u.target;
            if (t == null || !t.alive) { t = nearestEnemy(u); u.target = t; }
            if (t == null) continue;
            if (cheb(u, t) <= u.range) {
                if (u.atkCd <= 0 && u.moveCd <= 0) attack(u, t);
            } else if (u.moveCd <= 0) {
                // re-target to nearest each time we need to move, to avoid chasing far targets
                CUnit nt = nearestEnemy(u);
                if (nt != null) { u.target = nt; t = nt; }
                move(u, t);
            }
        }
        checkEnd();
    }

    private void move(CUnit u, CUnit t) {
        int bestD = dist2(u, t), bx = -1, by = -1;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            if (dx == 0 && dy == 0) continue;
            int nx = u.x + dx, ny = u.y + dy;
            if (nx < 0 || ny < 0 || nx >= W || ny >= H || grid[nx][ny] != null) continue;
            int ddx = nx - t.x, ddy = ny - t.y;
            int d = ddx * ddx + ddy * ddy;
            if (d < bestD) { bestD = d; bx = nx; by = ny; }
        }
        if (bx < 0) return;
        grid[u.x][u.y] = null;
        u.fromX = u.x; u.fromY = u.y;
        u.x = bx; u.y = by;
        grid[bx][by] = u;
        u.moveStart = tick;
        u.moveCd = MOVE_TICKS;
    }

    private double asNow(CUnit u) {
        double v = u.as * (u.frenzy > 0 ? 1.7 : 1.0);
        return Math.min(v, 3.0);
    }

    private void attack(CUnit u, CUnit t) {
        u.atkCd = Math.max(3, (int) Math.round(20.0 / asNow(u)));
        u.mana += 10;
        if (rng.nextDouble() < t.dodge) {
            events.add(new BEvent(BType.MISS, u.id, t.id, 0, false, true));
            return;
        }
        boolean crit = rng.nextDouble() < u.crit;
        double dmg = u.ad * (crit ? u.critDmg : 1.0);
        damage(u, t, dmg, 0, crit, true);
        if (u.burnPct > 0 && t.alive) damage(u, t, u.burnPct * t.maxHp, 1, false, true, false);
    }

    private void damage(CUnit src, CUnit t, double amt, int type, boolean crit, boolean auto) {
        damage(src, t, amt, type, crit, auto, true);
    }

    private void damage(CUnit src, CUnit t, double amt, int type, boolean crit, boolean auto, boolean emit) {
        if (!t.alive) return;
        double red = type == 0 ? 100.0 / (100 + t.armor) : type == 1 ? 100.0 / (100 + t.mr) : 1.0;
        amt = amt * red * (1 - t.dr);
        if (amt < 1) amt = 1;
        double absorbed = Math.min(t.shield, amt);
        t.shield -= absorbed;
        double real = amt - absorbed;
        t.hp -= real;
        t.mana += 4;
        if (src != null && src.lifesteal > 0) heal(src, src, amt * src.lifesteal);
        if (emit) events.add(new BEvent(BType.DAMAGE, src == null ? 0 : src.id, t.id, amt, crit, auto));
        if (t.hp <= 0) {
            t.alive = false;
            grid[t.x][t.y] = null;
            events.add(new BEvent(BType.DEATH, src == null ? 0 : src.id, t.id, 0, false, false));
        }
    }

    private void heal(CUnit src, CUnit t, double amt) {
        if (!t.alive) return;
        double before = t.hp;
        t.hp = Math.min(t.maxHp, t.hp + amt);
        if (t.hp - before >= 1) events.add(new BEvent(BType.HEAL, src.id, t.id, t.hp - before, false, false));
    }

    private double power(CUnit u, double base) {
        double starMul = new double[]{1, 1.7, 3.0}[Math.min(2, u.star - 1)];
        return base * (1 + 0.55 * (u.champ.cost - 1)) * starMul * (1 + u.ap / 100.0);
    }

    private void cast(CUnit u) {
        CUnit t = u.target;
        if (t == null || !t.alive) { t = nearestEnemy(u); u.target = t; }
        boolean needsTarget = u.champ.ab != Champ.Ab.HEAL && u.champ.ab != Champ.Ab.SHIELD && u.champ.ab != Champ.Ab.FRENZY;
        if (needsTarget && (t == null || cheb(u, t) > Math.max(u.range, 1) + (u.range <= 1 ? 1 : 0))) {
            // out of reach: keep mana and keep moving instead of wasting the spell
            u.mana = u.maxMana;
            if (t != null && u.moveCd <= 0) move(u, t);
            return;
        }
        u.mana = 0;
        events.add(new BEvent(BType.CAST, u.id, t == null ? 0 : t.id, 0, false, false));
        switch (u.champ.ab) {
            case BOLT -> { if (t != null) damage(u, t, power(u, 260), 1, false, false); }
            case BLAST -> {
                if (t == null) break;
                for (CUnit e : alive(1 - u.team)) if (cheb(e, t) <= 1) damage(u, e, power(u, 190), 1, false, false);
            }
            case HEAL -> {
                CUnit low = null;
                for (CUnit a : alive(u.team)) if (low == null || a.hp / a.maxHp < low.hp / low.maxHp) low = a;
                if (low != null) heal(u, low, power(u, 280));
            }
            case SHIELD -> {
                for (CUnit a : alive(u.team)) if (cheb(a, u) <= 1) a.shield += power(u, 280);
            }
            case FRENZY -> {
                for (CUnit a : alive(u.team)) if (cheb(a, u) <= 2) a.frenzy = 100;
            }
            case STUN -> {
                if (t == null) break;
                damage(u, t, power(u, 120), 1, false, false);
                t.stun = Math.max(t.stun, 30 + 5 * u.star);
                events.add(new BEvent(BType.STUN, u.id, t.id, 0, false, false));
            }
            case VOLLEY -> {
                List<CUnit> es = alive(1 - u.team);
                es.sort(Comparator.comparingInt((CUnit e) -> cheb(u, e)).thenComparingInt(e -> e.id));
                for (int i = 0; i < Math.min(3, es.size()); i++) damage(u, es.get(i), power(u, 130), 0, false, false);
            }
            case EXECUTE -> {
                if (t == null) break;
                double dmg = power(u, 290) * (t.hp / t.maxHp < 0.4 ? 1.5 : 1.0);
                damage(u, t, dmg, 0, false, false);
            }
        }
    }

    private void checkEnd() {
        int a = 0, b = 0;
        double ha = 0, hb = 0;
        for (CUnit u : units) if (u.alive) { if (u.team == 0) { a++; ha += u.hp; } else { b++; hb += u.hp; } }
        if (a == 0 && b == 0) { over = true; winner = 2; return; }
        if (b == 0) { over = true; winner = 0; return; }
        if (a == 0) { over = true; winner = 1; return; }
        if (tick >= MAX_TICKS) {
            over = true;
            winner = ha > hb ? 0 : hb > ha ? 1 : 2;
        }
    }

    public List<BEvent> drainEvents() {
        List<BEvent> l = new ArrayList<>(events);
        events.clear();
        return l;
    }

    public CUnit byId(int id) {
        for (CUnit u : units) if (u.id == id) return u;
        return null;
    }
}
