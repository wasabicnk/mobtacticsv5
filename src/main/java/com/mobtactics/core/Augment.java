package com.mobtactics.core;

public enum Augment {
    TREASURE("Treasure Chest", "Gain 10 gold now."),
    ENCHANTED_BOOK("Enchanted Book", "Gain 12 XP now."),
    LOOT_GOBLIN("Loot Goblin", "Gain 3 random item components."),
    MENTOR("Mentor", "Gain 2 random 1-cost champions."),
    FORTRESS("Nether Fortress", "Team +15% max HP."),
    SHARPENED("Sharpened Edge", "Team +12% attack damage."),
    HASTE("Haste", "Team +15% attack speed."),
    MANA_POTION("Mana Potion", "Team starts combat with +15 mana."),
    REGEN("Regeneration", "Team heals 2% max HP per second."),
    RESILIENT("Resilient", "Team +20 armor and +20 magic resist."),
    CHEAP_ROLLS("Cheap Rolls", "Rerolls cost 1 gold."),
    BANKER("Banker", "Interest cap raised to 8 gold."),
    TRAIT_BOOST("Rally Banner", "All trait breakpoints count 1 extra champion.");

    public final String label, desc;

    Augment(String label, String desc) { this.label = label; this.desc = desc; }
}
