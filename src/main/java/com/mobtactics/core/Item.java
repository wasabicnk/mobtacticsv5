package com.mobtactics.core;

/** An item: either a basic component (b < 0) or a combination of two components. */
public record Item(int a, int b) {
    public enum Comp {
        SWORD("Iron Sword", 15, 0, 0, 0, 0, 0, 0, 0),
        BOW("Bow", 0, 20, 0, 0, 0, 0, 0, 0),
        ROD("Blaze Rod", 0, 0, 25, 0, 0, 0, 0, 0),
        TEAR("Ghast Tear", 0, 0, 0, 20, 0, 0, 0, 0),
        VEST("Iron Plate", 0, 0, 0, 0, 20, 0, 0, 0),
        CLOAK("Phantom Membrane", 0, 0, 0, 0, 0, 20, 0, 0),
        BELT("Golden Apple", 0, 0, 0, 0, 0, 0, 160, 0),
        GLOVE("Diamond", 0, 0, 0, 0, 0, 0, 0, 15);

        public final String label;
        public final int adPct, asPct, ap, mana, armor, mr, hp, crit;

        Comp(String label, int adPct, int asPct, int ap, int mana, int armor, int mr, int hp, int crit) {
            this.label = label; this.adPct = adPct; this.asPct = asPct; this.ap = ap; this.mana = mana;
            this.armor = armor; this.mr = mr; this.hp = hp; this.crit = crit;
        }
    }

    /** Names of combined items, index by pair (i <= j) in lexicographic order. */
    private static final String[] COMBO_NAMES = {
        "Netherite Blade", "Crossbow", "Fire Aspect Blade", "Mana Cleaver", "Shield Breaker", "Spirit Saber", "Vampiric Sword", "Executioner Axe",
        "Machine Bow", "Flame Bow", "Sculk Bow", "Phalanx Bow", "Phantom Bow", "Hunter Bow", "Sniper Bow",
        "Wither Rod", "Arcane Staff", "Thorn Staff", "Void Staff", "Healing Wand", "Jeweled Wand",
        "Heart of the Sea", "Beacon Core", "Conduit", "Nether Star Shard", "Echo Shard",
        "Netherite Chestplate", "Shield of Ages", "Bastion Plate", "Thorn Mail",
        "Dragon Scale", "Warden Heart", "Ender Cloak",
        "Notch Apple", "Jeweled Gauntlet",
        "Lucky Clover"
    };

    public static final int COMP_COUNT = Comp.values().length;

    public static Item comp(int c) { return new Item(c, -1); }

    public boolean isComp() { return b < 0; }

    public static Item combine(Item x, Item y) {
        int lo = Math.min(x.a, y.a), hi = Math.max(x.a, y.a);
        return new Item(lo, hi);
    }

    public String name() {
        if (isComp()) return Comp.values()[a].label;
        int n = COMP_COUNT, idx = 0;
        for (int i = 0; i < a; i++) idx += n - i;
        idx += b - a;
        return COMBO_NAMES[idx];
    }

    private Comp ca() { return Comp.values()[a]; }
    private Comp cb() { return Comp.values()[b]; }

    private int sum(java.util.function.ToIntFunction<Comp> f) {
        return f.applyAsInt(ca()) + (isComp() ? 0 : f.applyAsInt(cb()));
    }

    public int adPct() { return sum(c -> c.adPct); }
    public int asPct() { return sum(c -> c.asPct); }
    public int ap() { return sum(c -> c.ap); }
    public int mana() { return sum(c -> c.mana); }
    public int armor() { return sum(c -> c.armor); }
    public int mr() { return sum(c -> c.mr); }
    public int hp() { return sum(c -> c.hp); }
    public int crit() { return sum(c -> c.crit); }
    public int lifesteal() { return (!isComp() && ((a == 0 && b == 6))) ? 20 : 0; }

    public String statText() {
        StringBuilder sb = new StringBuilder();
        add(sb, adPct(), "% AD"); add(sb, asPct(), "% AS"); add(sb, ap(), " AP"); add(sb, mana(), " Mana");
        add(sb, armor(), " Armor"); add(sb, mr(), " MR"); add(sb, hp(), " HP"); add(sb, crit(), "% Crit");
        if (lifesteal() > 0) sb.append(", ").append(lifesteal()).append("% Lifesteal");
        return sb.toString();
    }

    private static void add(StringBuilder sb, int v, String s) {
        if (v == 0) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append('+').append(v).append(s);
    }
}
