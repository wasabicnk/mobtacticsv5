package com.mobtactics.core;

import java.util.*;

/** Immutable copy of everything the UI needs, built on the server thread and read on the client thread. */
public final class Snap {
    public record UnitView(int id, String name, String mob, int star, int cost, String origin, String role,
                           List<String> items, int slot, boolean onBoard) {
        public String label() { return name + " " + "\u2605".repeat(star); }
    }
    public record ShopView(String name, int cost, String origin, String role, boolean empty, boolean affordable, int owned) {}
    public record ItemView(String name, boolean comp, String stats) {}
    public record AugView(String label, String desc) {}
    public record CarView(String name, int cost, String origin, String role, String item, int takenBy, String takenByName) {}
    public record TraitView(String label, int count, int level, int next, boolean origin, String desc, int[] breaks) {}
    public record PlayerView(String name, int hp, boolean alive, int level, boolean me, int streak) {}

    public int version;
    public Game.Phase phase;
    public Game.RoundType roundType;
    public int round, timerSec, gold, level, xp, xpNeed, hp, streak, interest, rerollCost, boardLimit, boardCount, placement;
    public boolean locked, alive, inCombat, carMyTurn, ready;
    public String opponent = "";
    public List<ShopView> shop = new ArrayList<>();
    public UnitView[] bench = new UnitView[Unit.BENCH_SIZE];
    public UnitView[] board = new UnitView[Unit.BOARD_CELLS];
    public List<ItemView> items = new ArrayList<>();
    public List<String> augments = new ArrayList<>();
    public List<AugView> augChoices = new ArrayList<>();
    public List<CarView> carousel = new ArrayList<>();
    public List<TraitView> traits = new ArrayList<>();
    public List<PlayerView> players = new ArrayList<>();
    public List<String> log = new ArrayList<>();

    private static UnitView view(Unit u) {
        List<String> it = new ArrayList<>();
        for (Item i : u.items) it.add(i.name());
        return new UnitView(u.id, u.champ.name, u.champ.mob, u.star, u.champ.cost, u.champ.origin.label, u.champ.role.label,
                it, u.slot, u.onBoard());
    }

    public static Snap of(Game g) {
        Snap s = new Snap();
        PlayerState me = g.me();
        s.version = g.uiVersion;
        s.phase = g.phase;
        s.roundType = g.roundType;
        s.round = g.round;
        s.timerSec = Math.max(0, (g.timer + 19) / 20);
        s.gold = me.gold; s.level = me.level; s.xp = me.xp; s.xpNeed = me.xpNeeded(); s.hp = me.hp;
        s.streak = me.streak;
        s.interest = Math.min(me.interestCap(), me.gold / 10);
        s.rerollCost = me.rerollCost();
        s.boardLimit = me.level;
        s.boardCount = me.boardCount();
        s.placement = g.humanPlacement;
        s.locked = me.locked;
        s.alive = me.alive;
        s.ready = g.humanReady;
        s.inCombat = g.phase == Game.Phase.COMBAT;
        s.opponent = g.opponentName;
        for (Champ c : me.shop) {
            if (c == null) { s.shop.add(new ShopView("", 0, "", "", true, false, 0)); continue; }
            int owned = 0;
            for (Unit u : me.allUnits()) if (u.champ == c && u.star == 1) owned++;
            s.shop.add(new ShopView(c.name, c.cost, c.origin.label, c.role.label, false, me.gold >= c.cost, owned));
        }
        for (int i = 0; i < Unit.BENCH_SIZE; i++) if (me.bench[i] != null) s.bench[i] = view(me.bench[i]);
        for (int i = 0; i < Unit.BOARD_CELLS; i++) if (me.board[i] != null) s.board[i] = view(me.board[i]);
        for (Item it : me.items) s.items.add(new ItemView(it.name(), it.isComp(), it.statText()));
        for (Augment a : me.augments) s.augments.add(a.label);
        for (Augment a : g.augChoices) s.augChoices.add(new AugView(a.label, a.desc));
        for (Game.CarEntry e : g.carousel)
            s.carousel.add(new CarView(e.champ.name, e.champ.cost, e.champ.origin.label, e.champ.role.label, e.item.name(),
                    e.takenBy, e.takenBy >= 0 ? g.players[e.takenBy].name : ""));
        s.carMyTurn = g.phase == Game.Phase.CAROUSEL && g.carouselTurn() == 0;
        Map<Trait, Integer> counts = Game.traitCounts(me.boardUnits(), me.has(Augment.TRAIT_BOOST));
        List<TraitView> tv = new ArrayList<>();
        for (var e : counts.entrySet()) {
            Trait t = e.getKey();
            int lvl = t.level(e.getValue());
            int next = lvl + 1 < t.breaks.length ? t.breaks[lvl + 1] : 0;
            tv.add(new TraitView(t.label, e.getValue(), lvl, next, t.origin, t.desc, t.breaks));
        }
        tv.sort(Comparator.comparingInt((TraitView t) -> -t.level()).thenComparingInt(t -> -t.count()));
        s.traits = tv;
        List<PlayerState> ps = new ArrayList<>(Arrays.asList(g.players));
        ps.sort(Comparator.comparingInt((PlayerState p) -> p.alive ? 0 : 1).thenComparingInt(p -> -p.hp));
        for (PlayerState p : ps) s.players.add(new PlayerView(p.name, Math.max(0, p.hp), p.alive, p.level, p.index == 0, p.streak));
        s.log = g.logTail(6);
        return s;
    }
}
