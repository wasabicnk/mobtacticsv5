package com.mobtactics.core;

/** Origins (races) and classes. Bonuses apply to members of the trait. */
public enum Trait {
    UNDEAD("Undead", true, new int[]{2, 4, 6}, "Lifesteal 10% / 20% / 35%"),
    NETHER("Nether", true, new int[]{2, 4, 6}, "Attacks burn: 2% / 4% / 7% of target max HP"),
    ENDER("Ender", true, new int[]{2, 3, 4}, "Dodge 15% / 25% / 40%"),
    ILLAGER("Illager", true, new int[]{2, 3, 4}, "Spell power +30% / +60% / +100%"),
    WILD("Wild", true, new int[]{2, 4, 6}, "Attack speed +15% / +30% / +50%"),
    AQUATIC("Aquatic", true, new int[]{2, 4}, "Start with a shield: 150 / 400"),

    WARRIOR("Warrior", false, new int[]{2, 4, 6}, "Armor +20 / +45 / +80"),
    ARCHER("Archer", false, new int[]{2, 4}, "Attack damage +25% / +60%"),
    MAGE("Mage", false, new int[]{2, 4}, "Spell power +25% / +60%, start mana +20 / +40"),
    ASSASSIN("Assassin", false, new int[]{2, 4}, "Leap to backline, crit +20% / +40%"),
    GUARDIAN("Guardian", false, new int[]{2, 4}, "Damage reduction 15% / 30%");

    public final String label;
    public final boolean origin;
    public final int[] breaks;
    public final String desc;

    Trait(String label, boolean origin, int[] breaks, String desc) {
        this.label = label; this.origin = origin; this.breaks = breaks; this.desc = desc;
    }

    /** @return index of the highest reached breakpoint, or -1. */
    public int level(int count) {
        int l = -1;
        for (int i = 0; i < breaks.length; i++) if (count >= breaks[i]) l = i;
        return l;
    }
}
