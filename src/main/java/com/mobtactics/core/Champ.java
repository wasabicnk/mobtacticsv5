package com.mobtactics.core;

import java.util.ArrayList;
import java.util.List;

/** Champion definition (one per Minecraft mob). */
public final class Champ {
    public enum Ab { BOLT, BLAST, HEAL, SHIELD, FRENZY, STUN, VOLLEY, EXECUTE }

    public final int idx;
    public final String name, mob, abName;
    public final Trait origin, role;
    public final int cost;
    public final Ab ab;
    public final boolean creep;

    Champ(int idx, String name, String mob, Trait origin, Trait role, int cost, Ab ab, String abName, boolean creep) {
        this.idx = idx; this.name = name; this.mob = mob; this.origin = origin; this.role = role;
        this.cost = cost; this.ab = ab; this.abName = abName; this.creep = creep;
    }

    public static final int[] POOL_SIZE = {0, 29, 22, 18, 12, 10};
    public static final List<Champ> ALL = new ArrayList<>();
    public static final List<Champ> CREEPS = new ArrayList<>();

    private static void c(String name, String mob, Trait o, Trait r, int cost, Ab ab, String abName) {
        ALL.add(new Champ(ALL.size(), name, mob, o, r, cost, ab, abName, false));
    }

    private static void creep(String name, String mob, Trait r, Ab ab) {
        CREEPS.add(new Champ(1000 + CREEPS.size(), name, mob, Trait.WILD, r, 1, ab, "Creep Attack", true));
    }

    static {
        // cost 1
        c("Zombie", "ZOMBIE", Trait.UNDEAD, Trait.WARRIOR, 1, Ab.SHIELD, "Rotten Resolve");
        c("Skeleton", "SKELETON", Trait.UNDEAD, Trait.ARCHER, 1, Ab.VOLLEY, "Arrow Rain");
        c("Piglin", "PIGLIN", Trait.NETHER, Trait.ARCHER, 1, Ab.BOLT, "Golden Bolt");
        c("Pillager", "PILLAGER", Trait.ILLAGER, Trait.ARCHER, 1, Ab.BOLT, "Piercing Bolt");
        c("Wolf", "WOLF", Trait.WILD, Trait.ASSASSIN, 1, Ab.EXECUTE, "Pounce");
        c("Endermite", "ENDERMITE", Trait.ENDER, Trait.ASSASSIN, 1, Ab.BOLT, "Warp Bite");
        c("Turtle", "TURTLE", Trait.AQUATIC, Trait.GUARDIAN, 1, Ab.SHIELD, "Shell Up");
        c("Frog", "FROG", Trait.AQUATIC, Trait.ASSASSIN, 1, Ab.STUN, "Tongue Lash");
        // cost 2
        c("Husk", "HUSK", Trait.UNDEAD, Trait.GUARDIAN, 2, Ab.STUN, "Sand Slam");
        c("Blaze", "BLAZE", Trait.NETHER, Trait.MAGE, 2, Ab.BLAST, "Fireball");
        c("Vindicator", "VINDICATOR", Trait.ILLAGER, Trait.WARRIOR, 2, Ab.EXECUTE, "Axe Cleave");
        c("Spider", "SPIDER", Trait.WILD, Trait.ASSASSIN, 2, Ab.STUN, "Web Trap");
        c("Drowned", "DROWNED", Trait.AQUATIC, Trait.ARCHER, 2, Ab.BOLT, "Trident Throw");
        c("Magma Cube", "MAGMA_CUBE", Trait.NETHER, Trait.GUARDIAN, 2, Ab.BLAST, "Molten Slam");
        c("Silverfish", "SILVERFISH", Trait.ENDER, Trait.WARRIOR, 2, Ab.FRENZY, "Swarm");
        c("Creeper", "CREEPER", Trait.WILD, Trait.MAGE, 2, Ab.BLAST, "Detonate");
        // cost 3
        c("Wither Skeleton", "WITHER_SKELETON", Trait.UNDEAD, Trait.ASSASSIN, 3, Ab.EXECUTE, "Wither Strike");
        c("Hoglin", "HOGLIN", Trait.NETHER, Trait.WARRIOR, 3, Ab.STUN, "Tusk Charge");
        c("Evoker", "EVOKER", Trait.ILLAGER, Trait.MAGE, 3, Ab.BLAST, "Fang Summon");
        c("Enderman", "ENDERMAN", Trait.ENDER, Trait.ASSASSIN, 3, Ab.EXECUTE, "Blink Slash");
        c("Polar Bear", "POLAR_BEAR", Trait.WILD, Trait.GUARDIAN, 3, Ab.STUN, "Maul");
        c("Guardian", "GUARDIAN", Trait.AQUATIC, Trait.MAGE, 3, Ab.BOLT, "Laser Beam");
        // cost 4
        c("Stray", "STRAY", Trait.UNDEAD, Trait.ARCHER, 4, Ab.VOLLEY, "Frost Volley");
        c("Piglin Brute", "PIGLIN_BRUTE", Trait.NETHER, Trait.WARRIOR, 4, Ab.EXECUTE, "Brutal Swing");
        c("Witch", "WITCH", Trait.ILLAGER, Trait.MAGE, 4, Ab.HEAL, "Healing Brew");
        c("Shulker", "SHULKER", Trait.ENDER, Trait.GUARDIAN, 4, Ab.SHIELD, "Shell Bunker");
        c("Axolotl", "AXOLOTL", Trait.AQUATIC, Trait.MAGE, 4, Ab.HEAL, "Regen Dance");
        // cost 5
        c("Warden", "WARDEN", Trait.WILD, Trait.WARRIOR, 5, Ab.BOLT, "Sonic Boom");
        c("Ravager", "RAVAGER", Trait.ILLAGER, Trait.GUARDIAN, 5, Ab.STUN, "Roar");
        c("Wither", "WITHER", Trait.UNDEAD, Trait.MAGE, 5, Ab.BLAST, "Skull Barrage");

        creep("Zombie Grunt", "ZOMBIE", Trait.WARRIOR, Ab.BOLT);
        creep("Skeleton Archer", "SKELETON", Trait.ARCHER, Ab.BOLT);
        creep("Cave Spider", "CAVE_SPIDER", Trait.ASSASSIN, Ab.BOLT);
        creep("Slime", "SLIME", Trait.GUARDIAN, Ab.BOLT);
    }

    public static List<Champ> ofCost(int cost) {
        List<Champ> l = new ArrayList<>();
        for (Champ c : ALL) if (c.cost == cost) l.add(c);
        return l;
    }

    @Override public String toString() { return name; }
}
