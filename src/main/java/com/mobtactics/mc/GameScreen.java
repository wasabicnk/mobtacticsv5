package com.mobtactics.mc;

import com.mobtactics.core.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** The main control screen: shop, bench, board, items, traits and standings. Built only from plain buttons. */
final class GameScreen extends Screen {
    private static int tab;
    private static int selUnit = -1;      // unit id
    private static int selItem = -1;      // inventory index

    private Snap snap;
    private int builtVersion = -1, builtTimer = -1;
    private Game.Phase builtPhase;
    private long builtToast;

    GameScreen() { super(Component.literal("Mob Tactics")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        snap = Manager.snap;
        build();
    }

    @Override
    public void tick() {
        Snap s = Manager.snap;
        if (s == null) { onClose(); return; }
        long toast = System.currentTimeMillis() < Manager.toastUntil ? Manager.toastUntil : 0;
        if (s.version != builtVersion || s.timerSec != builtTimer || s.phase != builtPhase || toast != builtToast) {
            snap = s;
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ layout
    private void build() {
        Snap s = snap;
        if (s == null) return;
        builtVersion = s.version; builtTimer = s.timerSec; builtPhase = s.phase;
        builtToast = System.currentTimeMillis() < Manager.toastUntil ? Manager.toastUntil : 0;
        int w = this.width;
        int m = 6;

        // tabs
        String[] names = {"Board", "Traits", "Players"};
        int tw = Math.min(100, (w - 2 * m - 70) / 3);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button b = Button.builder(Component.literal(names[i]), x -> { tab = idx; rebuildWidgets(); })
                    .bounds(m + i * (tw + 4), 4, tw, 18).build();
            b.active = tab != i;
            addRenderableWidget(b);
        }
        addRenderableWidget(Button.builder(Component.literal("Close"), x -> onClose())
                .bounds(w - m - 60, 4, 60, 18).build());

        String phase = switch (s.phase) {
            case PLANNING -> "Planning " + s.timerSec + "s";
            case COMBAT -> "Combat vs " + s.opponent;
            case RESULT -> "Round over";
            case CAROUSEL -> "Carousel";
            case AUGMENT -> "Augment";
            case OVER -> s.placement == 1 ? "VICTORY" : "Eliminated #" + s.placement;
        };
        label(m, 24, w - 2 * m, "R" + s.round + " " + phase + "  |  Gold " + s.gold + (s.interest > 0 ? " (+" + s.interest + " int)" : "")
                + "  |  Lv " + s.level + (s.xpNeed > 0 ? " " + s.xp + "/" + s.xpNeed : "") + "  |  HP " + s.hp
                + "  |  Board " + s.boardCount + "/" + s.boardLimit);

        int y = 46;
        if (System.currentTimeMillis() < Manager.toastUntil) {
            label(m, y, w - 2 * m, "\u00a7c" + Manager.toast);
            y += 22;
        }

        if (tab == 1) { buildTraits(y); return; }
        if (tab == 2) { buildPlayers(y); return; }
        switch (s.phase) {
            case CAROUSEL -> buildCarousel(y);
            case AUGMENT -> buildAugment(y);
            case OVER -> buildOver(y);
            default -> buildBoard(y);
        }
    }

    private void label(int x, int y, int wd, String text) {
        Button b = Button.builder(Component.literal(text), x0 -> { }).bounds(x, y, wd, 18).build();
        b.active = false;
        addRenderableWidget(b);
    }

    private Button btn(int x, int y, int wd, int h, String text, Runnable r) {
        Button b = Button.builder(Component.literal(text), x0 -> r.run()).bounds(x, y, wd, h).build();
        addRenderableWidget(b);
        return b;
    }

    private static String costColor(int cost) {
        return switch (cost) { case 1 -> "\u00a77"; case 2 -> "\u00a7a"; case 3 -> "\u00a79"; case 4 -> "\u00a7d"; default -> "\u00a76"; };
    }

    private static String abbr(String name) {
        String n = name.replace(" ", "");
        return n.length() <= 6 ? n : n.substring(0, 6);
    }

    // ------------------------------------------------------------------ main board tab
    private void buildBoard(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        boolean planning = s.phase == Game.Phase.PLANNING;

        // actions
        int aw = (w - 2 * m - 12) / 4;
        Button ready = btn(m, y, aw, 20, planning ? (s.ready ? "Waiting..." : "Fight now!") : "In combat", () -> Manager.act(g -> g.ready()));
        ready.active = planning && !s.ready;
        Button xp = btn(m + (aw + 4), y, aw, 20, "Buy XP (4g)", () -> Manager.act(g -> g.buyXp(g.me())));
        xp.active = s.level < 9 && s.gold >= 4;
        Button rr = btn(m + 2 * (aw + 4), y, aw, 20, "Reroll (" + s.rerollCost + "g)", () -> Manager.act(g -> g.reroll(g.me())));
        rr.active = s.gold >= s.rerollCost;
        btn(m + 3 * (aw + 4), y, aw, 20, s.locked ? "Shop: LOCKED" : "Shop: unlocked", () -> Manager.act(g -> g.toggleLock(g.me())));
        y += 24;

        // shop
        int sw5 = (w - 2 * m - 16) / 5;
        for (int i = 0; i < s.shop.size(); i++) {
            Snap.ShopView sv = s.shop.get(i);
            final int slot = i;
            String t = sv.empty() ? "- sold -" : costColor(sv.cost()) + sv.name() + " \u00a7e" + sv.cost() + "g"
                    + (sv.owned() > 0 ? " \u00a7b(x" + sv.owned() + ")" : "");
            Button b = btn(m + i * (sw5 + 4), y, sw5, 20, t, () -> Manager.act(g -> g.buy(g.me(), slot)));
            b.active = !sv.empty() && sv.affordable();
        }
        y += 22;
        // shop trait line (origin/role of the shop champions)
        StringBuilder tl = new StringBuilder();
        for (int i = 0; i < s.shop.size(); i++) {
            Snap.ShopView sv = s.shop.get(i);
            tl.append(i == 0 ? "" : "   ").append(sv.empty() ? "-" : sv.origin() + "/" + sv.role());
        }
        label(m, y, w - 2 * m, tl.toString());
        y += 22;

        // selection info
        Snap.UnitView sel = findUnit(selUnit);
        if (selUnit != -1 && sel == null) selUnit = -1;
        String info;
        if (selItem >= 0 && selItem < s.items.size()) {
            Snap.ItemView iv = s.items.get(selItem);
            info = "Item: " + iv.name() + " (" + iv.stats() + ") - click a champion to equip";
        } else if (sel != null) {
            info = costColor(sel.cost()) + sel.label() + "\u00a7r  " + sel.origin() + "/" + sel.role()
                    + (sel.items().isEmpty() ? "" : "  Items: " + String.join(", ", sel.items()));
        } else {
            info = "Click a champion, then a slot to move it. Click an item, then a champion to equip.";
        }
        int bw = 70;
        label(m, y, w - 2 * m - 2 * (bw + 4), info);
        Button sell = btn(w - m - 2 * bw - 4, y, bw, 18, sel != null ? "Sell +" + sellValue(sel) + "g" : "Sell", () -> {
            if (selUnit != -1) { final int id = selUnit; selUnit = -1; Manager.act(g -> g.sell(g.me(), id)); }
        });
        sell.active = sel != null && !(sel.onBoard() && s.inCombat);
        Button strip = btn(w - m - bw, y, bw, 18, "Strip items", () -> {
            if (selUnit != -1) { final int id = selUnit; Manager.act(g -> { String e = null; for (int i = 0; i < 3; i++) e = g.unequip(g.me(), id, 0); return null; }); }
        });
        strip.active = sel != null && !sel.items().isEmpty();
        y += 22;

        // board: front row (3) at the top, back row (0) at the bottom
        int cw = Math.min(90, (w - 2 * m - 6 * 4) / 7);
        int bx = (w - (7 * cw + 6 * 4)) / 2;
        for (int r = 3; r >= 0; r--) {
            for (int c = 0; c < 7; c++) {
                final int cell = r * 7 + c;
                Snap.UnitView u = s.board[cell];
                btn(bx + c * (cw + 4), y, cw, 18, cellText(u), () -> clickSlot(Unit.BOARD0 + cell, u)).active = true;
            }
            y += 20;
        }
        y += 2;
        // bench
        int bw9 = (w - 2 * m - 8 * 4) / 9;
        for (int i = 0; i < 9; i++) {
            final int slot = i;
            Snap.UnitView u = s.bench[i];
            btn(m + i * (bw9 + 4), y, bw9, 18, cellText(u), () -> clickSlot(slot, u));
        }
        y += 22;
        // items
        int n = Math.min(10, s.items.size());
        if (n == 0) label(m, y, w - 2 * m, "No items yet - monsters (PvE rounds) and the carousel drop item components.");
        else {
            int iw = (w - 2 * m - (n - 1) * 4) / n;
            for (int i = 0; i < n; i++) {
                final int idx = i;
                Snap.ItemView iv = s.items.get(i);
                String t = (selItem == i ? "\u00a7e> " : iv.comp() ? "\u00a7f" : "\u00a7d") + iv.name();
                btn(m + i * (iw + 4), y, iw, 18, t, () -> clickItem(idx));
            }
        }
    }

    private String cellText(Snap.UnitView u) {
        if (u == null) return "\u00a78\u00b7";
        String t = costColor(u.cost()) + abbr(u.name()) + "\u00a7e" + "\u2605".repeat(u.star()) + (u.items().isEmpty() ? "" : "\u00a7d+" + u.items().size());
        return u.id() == selUnit ? "\u00a7l> " + t : t;
    }

    private static int sellValue(Snap.UnitView u) {
        int base = u.cost();
        if (u.star() == 2) return base == 1 ? 3 : base * 3 - 1;
        if (u.star() == 3) return base * 9 - 1;
        return base;
    }

    private Snap.UnitView findUnit(int id) {
        if (id == -1 || snap == null) return null;
        for (Snap.UnitView u : snap.bench) if (u != null && u.id() == id) return u;
        for (Snap.UnitView u : snap.board) if (u != null && u.id() == id) return u;
        return null;
    }

    private void clickItem(int idx) {
        if (selItem == idx) { selItem = -1; rebuildWidgets(); return; }
        if (selItem >= 0) {
            final int a = selItem, b = idx;
            selItem = -1;
            Manager.act(g -> g.combineInventory(g.me(), a, b));
            return;
        }
        selItem = idx;
        selUnit = -1;
        rebuildWidgets();
    }

    private void clickSlot(int slot, Snap.UnitView u) {
        if (selItem >= 0) {
            if (u == null) return;
            final int item = selItem, id = u.id();
            selItem = -1;
            Manager.act(g -> g.equip(g.me(), item, id));
            return;
        }
        if (selUnit == -1) {
            if (u != null) { selUnit = u.id(); rebuildWidgets(); }
            return;
        }
        if (u != null && u.id() == selUnit) { selUnit = -1; rebuildWidgets(); return; }
        final int id = selUnit;
        selUnit = -1;
        Manager.act(g -> g.move(g.me(), id, slot));
    }

    // ------------------------------------------------------------------ other tabs
    private void buildTraits(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        if (s.traits.isEmpty()) label(m, y, w - 2 * m, "Put champions on the board to activate traits.");
        for (Snap.TraitView t : s.traits) {
            StringBuilder bp = new StringBuilder();
            for (int i = 0; i < t.breaks().length; i++) {
                if (i > 0) bp.append(" / ");
                bp.append(t.level() >= i ? "\u00a7a" : "\u00a77").append(t.breaks()[i]).append("\u00a7r");
            }
            String col = t.level() >= 0 ? "\u00a7a" : "\u00a77";
            label(m, y, w - 2 * m, col + t.label() + " " + t.count() + "\u00a7r  [" + bp + "]  " + t.desc());
            y += 20;
        }
        y += 6;
        label(m, y, w - 2 * m, s.augments.isEmpty() ? "Augments: none yet" : "Augments: " + String.join(", ", s.augments));
    }

    private void buildPlayers(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        int rank = 1;
        for (Snap.PlayerView p : s.players) {
            String t = (p.alive() ? "#" + rank++ : "out") + "  " + (p.me() ? "\u00a7e" : "") + p.name() + "\u00a7r  HP " + p.hp() + "  Lv " + p.level()
                    + (p.streak() >= 2 ? "  \u00a7aW" + p.streak() : p.streak() <= -2 ? "  \u00a7cL" + (-p.streak()) : "");
            label(m, y, w - 2 * m, t);
            y += 20;
        }
    }

    private void buildCarousel(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        label(m, y, w - 2 * m, s.carMyTurn ? "\u00a7aYour turn! Pick a champion (it comes with an item component)."
                : "Waiting for other players to pick...");
        y += 24;
        int cols = 2, cw = (w - 2 * m - 4) / cols;
        for (int i = 0; i < s.carousel.size(); i++) {
            Snap.CarView c = s.carousel.get(i);
            final int idx = i;
            String t = c.takenBy() >= 0 ? "\u00a78" + c.name() + " - " + c.takenByName()
                    : costColor(c.cost()) + c.name() + " \u00a7e" + c.cost() + "g\u00a7r  " + c.origin() + "/" + c.role() + "  + " + c.item();
            Button b = btn(m + (i % cols) * (cw + 4), y + (i / cols) * 22, cw, 20, t, () -> Manager.act(g -> g.pickCarousel(idx)));
            b.active = s.carMyTurn && c.takenBy() < 0;
        }
    }

    private void buildAugment(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        label(m, y, w - 2 * m, "\u00a7dChoose an augment - it lasts for the whole match.");
        y += 24;
        for (int i = 0; i < s.augChoices.size(); i++) {
            Snap.AugView a = s.augChoices.get(i);
            final int idx = i;
            btn(m, y, w - 2 * m, 24, "\u00a7e" + a.label() + "\u00a7r  -  " + a.desc(), () -> Manager.act(g -> g.pickAugment(idx)));
            y += 28;
        }
    }

    private void buildOver(int y) {
        Snap s = snap;
        int w = this.width, m = 6;
        label(m, y, w - 2 * m, s.placement == 1 ? "\u00a76VICTORY! You finished 1st." : "You finished #" + s.placement + " of 8.");
        y += 24;
        btn(m, y, 160, 20, "End match & remove arena", () -> { Manager.stop(); onClose(); });
    }

    // ------------------------------------------------------------------ open
    static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (Manager.snap == null) return;
        Ui.open(mc, new GameScreen());
    }

    static boolean isOpen() {
        return Ui.currentScreen(Minecraft.getInstance()) instanceof GameScreen;
    }

    @SuppressWarnings("unused")
    private static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
