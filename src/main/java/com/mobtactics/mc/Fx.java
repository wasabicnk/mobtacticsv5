package com.mobtactics.mc;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.lang.reflect.Method;

/** Small helpers. Anything whose signature changed between versions is done through reflection and wrapped in try/catch. */
final class Fx {
    private static boolean warnedCreate, warnedParticle;

    private Fx() {}

    /** Creates (but does not add) an entity for the given EntityType constant name, e.g. "ZOMBIE". */
    static Entity create(ServerLevel level, String mob) {
        try {
            EntityType<?> type = (EntityType<?>) EntityType.class.getField(mob).get(null);
            for (Method m : EntityType.class.getMethods()) {
                if (!m.getName().equals("create")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && pt[0].isInstance(level)) {
                    Object o = m.invoke(type, level);
                    if (o instanceof Entity e) return e;
                }
            }
            for (Method m : EntityType.class.getMethods()) {
                if (!m.getName().equals("create")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 2 && pt[0].isInstance(level) && pt[1].isEnum()) {
                    Object[] consts = pt[1].getEnumConstants();
                    Object pick = consts[0];
                    for (Object c : consts) {
                        String n = ((Enum<?>) c).name();
                        if (n.equals("COMMAND")) { pick = c; break; }
                        if (n.equals("EVENT")) pick = c;
                    }
                    Object o = m.invoke(type, level, pick);
                    if (o instanceof Entity e) return e;
                }
            }
            if (!warnedCreate) { warnedCreate = true; MobTactics.LOG.warn("No usable EntityType.create overload found"); }
        } catch (Throwable t) {
            if (!warnedCreate) { warnedCreate = true; MobTactics.LOG.warn("Could not create mob {}: {}", mob, t.toString()); }
        }
        return null;
    }

    static void freeze(Entity e) {
        try {
            if (e instanceof Mob m) { m.setNoAi(true); m.setPersistenceRequired(); }
            e.setNoGravity(true);
            invulnerable(e);
            e.setSilent(true);
            e.setCustomNameVisible(true);
            e.addTag("mobtactics");
        } catch (Throwable t) {
            MobTactics.LOG.warn("freeze failed: {}", t.toString());
        }
    }

    static void name(Entity e, String text) {
        try { e.setCustomName(Component.literal(text)); } catch (Throwable ignored) { }
    }

    static void face(Entity e, double yawDeg) {
        try {
            float y = (float) yawDeg;
            e.setYRot(y);
            e.setXRot(0f);
            if (e instanceof LivingEntity le) { le.setYHeadRot(y); le.setYBodyRot(y); }
        } catch (Throwable ignored) { }
    }

    static void swing(Entity e) {
        try {
            if (!(e instanceof LivingEntity le)) return;
            for (Method m : LivingEntity.class.getMethods()) {
                if (!m.getName().equals("swing")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 0 || pt[0] != InteractionHand.class) continue;
                if (pt.length == 1) { m.invoke(le, InteractionHand.MAIN_HAND); return; }
                Object[] args = new Object[pt.length];
                args[0] = InteractionHand.MAIN_HAND;
                boolean ok = true;
                for (int i = 1; i < pt.length; i++) {
                    if (pt[i] == boolean.class) args[i] = Boolean.TRUE;
                    else if (pt[i].isEnum()) args[i] = pt[i].getEnumConstants()[0];
                    else { Object v = anyConstant(pt[i]); if (v == null) { ok = false; break; } args[i] = v; }
                }
                if (ok) { m.invoke(le, args); return; }
            }
        } catch (Throwable ignored) { }
    }

    /** Finds a public static constant of the given type (used for parameter types we cannot name). */
    private static Object anyConstant(Class<?> type) {
        try {
            for (java.lang.reflect.Field f : type.getFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && type.isAssignableFrom(f.getType())) {
                    Object v = f.get(null);
                    if (v != null) return v;
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /** Makes the entity unhurtable if this version still has the method; otherwise does nothing. */
    static void invulnerable(Entity e) {
        try {
            for (Method m : Entity.class.getMethods()) {
                if (m.getName().equals("setInvulnerable") && m.getParameterCount() == 1 && m.getParameterTypes()[0] == boolean.class) {
                    m.invoke(e, true);
                    return;
                }
            }
        } catch (Throwable ignored) { }
    }

    /** True for entities spawned by this mod (scoreboard tag, or a name/flag heuristic when tags are unavailable). */
    static boolean isPuppet(Entity e) {
        try {
            for (Method m : Entity.class.getMethods()) {
                if (m.getName().equals("getTags") && m.getParameterCount() == 0) {
                    Object o = m.invoke(e);
                    if (o instanceof java.util.Collection<?> c) return c.contains("mobtactics");
                }
            }
        } catch (Throwable ignored) { }
        try {
            if (e instanceof Mob mob && mob.isNoAi() && e.getCustomName() != null) return e.getCustomName().getString().contains("\u2605");
        } catch (Throwable ignored) { }
        return false;
    }

    /** Returns the default state of the first block name that exists in this version. */
    static net.minecraft.world.level.block.state.BlockState block(String... names) {
        for (String n : names) {
            try {
                Object o = net.minecraft.world.level.block.Blocks.class.getField(n).get(null);
                if (o instanceof net.minecraft.world.level.block.Block b) return b.defaultBlockState();
            } catch (Throwable ignored) { }
        }
        return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
    }

    static void particle(ServerLevel level, String type, double x, double y, double z, int count) {
        try {
            Object p = net.minecraft.core.particles.ParticleTypes.class.getField(type).get(null);
            for (Method m : ServerLevel.class.getMethods()) {
                if (!m.getName().equals("sendParticles") || m.getParameterCount() != 9) continue;
                if (!m.getParameterTypes()[0].isInstance(p)) continue;
                m.invoke(level, p, x, y, z, count, 0.25, 0.3, 0.25, 0.02);
                return;
            }
        } catch (Throwable t) {
            if (!warnedParticle) { warnedParticle = true; MobTactics.LOG.warn("Particles unavailable: {}", t.toString()); }
        }
    }
}
