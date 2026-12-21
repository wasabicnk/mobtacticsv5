package com.mobtactics.core;

import java.util.*;

/** Whole match state: 1 human (index 0) + 7 bots. Pure logic, no Minecraft classes. Call tick() 20 times per second. */
public final class Game {
    public enum Phase { CAROUSEL, AUGMENT, PLANNING, COMBAT, RESULT, OVER }
    public enum RoundType { PVP, PVE, CAROUSEL }

    public static final int PLAYERS = 8;
    public static final int PLANNING_TICKS = 600, RESULT_TICKS = 70, AUGMENT_TICKS = 600, CAROUSEL_PICK_TICKS = 400, BOT_PICK_DELAY = 12;
    private static final int[][] ODDS = {
        {100, 0, 0, 0, 0}, {100, 0, 0, 0, 0}, {75, 25, 0, 0, 0}, {55, 30, 15, 0, 0}, {45, 33, 20, 2, 0},
        {30, 40, 25, 5, 0}, {19, 30, 35, 15, 1}, {15, 20, 35, 25, 5}, {10, 15, 25, 35, 15}};
    public static final int[] AUGMENT_ROUNDS = {4, 11, 19};

    public final PlayerState[] players = new PlayerState[PLAYERS];
    public final Random rng;
    public final int[] pool = new int[Champ.ALL.size()];

    public int round = 0;
    public Phase phase = Phase.PLANNING;
    public RoundType roundType = RoundType.PVP;
    public int timer;
    public int uiVersion;
    public boolean humanReady;
    public int humanPlacement;

    // combat
    public Battle battle;                 // the human's battle (live)
    public String opponentName = "";
    private final Outcome[] outcomes = new Outcome[PLAYERS];
    private boolean humanBattleDone;

    // carousel
    public static final class CarEntry { public Champ champ; public Item item; public int takenBy = -1; }
    public final List<CarEntry> carousel = new ArrayList<>();
    private List<Integer> carOrder = new ArrayList<>();
    private int carPos, carDelay;

    // augments
    public List<Augment> augChoices = new ArrayList<>();

    private final List<String> log = new ArrayList<>();
    public int logSeq;                    // number of log lines ever written

    private static final class Outcome { boolean won, draw, pve; int enemySurvivors; }

    public Game(long seed, String humanName) {
        rng = new Random(seed);
        for (Champ c : Champ.ALL) pool[c.idx] = Champ.POOL_SIZE[c.cost];
        players[0] = new PlayerState(0, humanName, false);
        String[] botNames = {"Steve", "Alex", "Herobrine", "Notch", "Jeb", "Dinnerbone", "Creeperslayer"};
        for (int i = 1; i < PLAYERS; i++) players[i] = new PlayerState(i, botNames[i - 1] + " (bot)", true);
        for (PlayerState p : players) rollShop(p);
        beginRound();
    }

    public PlayerState me() { return players[0]; }

    public void touch() { uiVersion++; }

    public void say(String s) { log.add(s); logSeq++; if (log.size() > 60) log.remove(0); }

    public List<String> logTail(int n) { return new ArrayList<>(log.subList(Math.max(0, log.size() - n), log.size())); }

    public int aliveCount() {
        int n = 0;
        for (PlayerState p : players) if (p.alive) n++;
        return n;
    }

    // ================= round flow =================
    public static RoundType typeOf(int r) {
        if (r == 1 || (r > 1 && (r - 1) % 8 == 0)) return RoundType.CAROUSEL;
        if ((r >= 2 && r <= 4) || (r > 4 && r % 6 == 0)) return RoundType.PVE;
        return RoundType.PVP;
    }

    private void beginRound() {
        round++;
        roundType = typeOf(round);
        humanReady = false;
        for (PlayerState p : players) {
            if (!p.alive) continue;
            if (round > 1) { income(p); addXp(p, 2); }
            if (!p.locked || round == 1) rollShop(p);
            if (p.bot) p.locked = false;
        }
        if (!me().alive) return;
        say("\u00a76Round " + round + " \u00a77(" + roundType.name().toLowerCase() + ")");
        if (roundType == RoundType.CAROUSEL) startCarousel();
        else if (isAugmentRound(round)) startAugment();
        else startPlanning();
        touch();
    }

    private static boolean isAugmentRound(int r) {
        for (int a : AUGMENT_ROUNDS) if (a == r) return true;
        return false;
    }

    private void income(PlayerState p) {
        int base = round <= 2 ? 2 : round == 3 ? 3 : round == 4 ? 4 : 5;
        int interest = Math.min(p.interestCap(), p.gold / 10);
        int s = Math.abs(p.streak);
        int streakBonus = s >= 5 ? 3 : s == 4 ? 2 : s >= 2 ? 1 : 0;
        p.gold += base + interest + streakBonus;
        if (!p.bot) say("\u00a7eIncome: +" + base + " base, +" + interest + " interest, +" + streakBonus + " streak");
    }

    private void startPlanning() {
        for (PlayerState p : players) if (p.alive && p.bot) BotAI.act(this, p);
        phase = Phase.PLANNING;
        timer = PLANNING_TICKS;
        touch();
    }

    // ---------- augments ----------
    private void startAugment() {
        List<Augment> all = new ArrayList<>(Arrays.asList(Augment.values()));
        for (PlayerState p : players) if (p.alive && p.bot) {
            Augment a = all.get(rng.nextInt(all.size()));
            if (!p.has(a)) applyAugment(p, a);
        }
        List<Augment> pick = new ArrayList<>(all);
        pick.removeAll(me().augments);
        Collections.shuffle(pick, rng);
        augChoices = new ArrayList<>(pick.subList(0, Math.min(3, pick.size())));
        phase = Phase.AUGMENT;
        timer = AUGMENT_TICKS;
        say("\u00a7dChoose an augment!");
    }

    public String pickAugment(int i) {
        if (phase != Phase.AUGMENT) return "No augment to pick.";
        if (i < 0 || i >= augChoices.size()) return "Invalid choice.";
        Augment a = augChoices.get(i);
        applyAugment(me(), a);
        say("\u00a7dAugment: " + a.label);
        augChoices = new ArrayList<>();
        startPlanning();
        return null;
    }

    private void applyAugment(PlayerState p, Augment a) {
        p.augments.add(a);
        switch (a) {
            case TREASURE -> p.gold += 10;
            case ENCHANTED_BOOK -> addXp(p, 12);
            case LOOT_GOBLIN -> { for (int i = 0; i < 3; i++) p.items.add(Item.comp(rng.nextInt(Item.COMP_COUNT))); }
            case MENTOR -> { for (int i = 0; i < 2; i++) giveUnit(p, randomChamp(1), false); }
            default -> { }
        }
    }

    // ---------- carousel ----------
    private void startCarousel() {
        carousel.clear();
        int n = aliveCount();
        int[][] w = round <= 1 ? new int[][]{{1, 100}} : round <= 9 ? new int[][]{{1, 40}, {2, 40}, {3, 20}}
                : round <= 17 ? new int[][]{{2, 30}, {3, 40}, {4, 30}} : new int[][]{{3, 30}, {4, 40}, {5, 30}};
        for (int i = 0; i < n; i++) {
            int roll = rng.nextInt(100), acc = 0, cost = w[0][0];
            for (int[] e : w) { acc += e[1]; if (roll < acc) { cost = e[0]; break; } }
            CarEntry e = new CarEntry();
            e.champ = randomChamp(cost);
            e.item = Item.comp(rng.nextInt(Item.COMP_COUNT));
            carousel.add(e);
        }
        carOrder = new ArrayList<>();
        for (PlayerState p : players) if (p.alive) carOrder.add(p.index);
        if (round == 1) Collections.shuffle(carOrder, rng);
        else carOrder.sort(Comparator.comparingInt((Integer i) -> players[i].hp).thenComparingInt(i -> i));
        carPos = 0;
        carDelay = BOT_PICK_DELAY;
        timer = CAROUSEL_PICK_TICKS;
        phase = Phase.CAROUSEL;
        say("\u00a7bCarousel! Lowest HP picks first.");
    }

    public int carouselTurn() { return carPos < carOrder.size() ? carOrder.get(carPos) : -1; }

    public String pickCarousel(int i) {
        if (phase != Phase.CAROUSEL) return "No carousel now.";
        if (carouselTurn() != 0) return "Not your turn.";
        if (i < 0 || i >= carousel.size() || carousel.get(i).takenBy >= 0) return "Already taken.";
        takeCarousel(0, i);
        return null;
    }

    private void takeCarousel(int player, int i) {
        CarEntry e = carousel.get(i);
        e.takenBy = player;
        PlayerState p = players[player];
        giveUnit(p, e.champ, true);
        p.items.add(e.item);
        if (!p.bot) say("\u00a7bYou took " + e.champ.name + " + " + e.item.name());
        carPos++;
        timer = CAROUSEL_PICK_TICKS;
        carDelay = BOT_PICK_DELAY;
        if (carPos >= carOrder.size()) finishCarousel();
        touch();
    }

    private void finishCarousel() {
        carousel.clear();
        if (!me().alive) return;
        beginRound();
    }

    // ---------- combat ----------
    private void startCombat() {
        phase = Phase.COMBAT;
        humanBattleDone = false;
        Arrays.fill(outcomes, null);
        List<PlayerState> alive = new ArrayList<>();
        for (PlayerState p : players) if (p.alive) alive.add(p);
        if (roundType == RoundType.PVE) {
            for (PlayerState p : alive) {
                List<Unit> creeps = makeCreeps();
                Battle b = new Battle(p.boardUnits(), Battle.Buff.of(p.augments), creeps, new Battle.Buff(), 1.0, rng);
                if (p.index == 0) { battle = b; opponentName = "Monsters"; }
                else { b.run(); outcomes[p.index] = outcomeOf(b, true, false); }
            }
        } else {
            List<PlayerState> order = new ArrayList<>(alive);
            Collections.shuffle(order, rng);
            humanOpp = -1;
            for (int i = 0; i < order.size(); i += 2) {
                PlayerState a = order.get(i);
                if (i + 1 >= order.size()) {
                    // odd player out fights a "ghost" copy of someone else; the ghost owner is unaffected
                    List<PlayerState> others = new ArrayList<>(alive);
                    others.remove(a);
                    PlayerState g = others.get(rng.nextInt(others.size()));
                    Battle bt = new Battle(a.boardUnits(), Battle.Buff.of(a.augments), copyBoard(g), Battle.Buff.of(g.augments), 1.0, rng);
                    if (a.index == 0) { battle = bt; opponentName = g.name + " (ghost)"; }
                    else { bt.run(); outcomes[a.index] = outcomeOf(bt, false, false); }
                    continue;
                }
                PlayerState b = order.get(i + 1);
                if (a.index == 0 || b.index == 0) {
                    PlayerState h = a.index == 0 ? a : b, o = a.index == 0 ? b : a;
                    battle = new Battle(h.boardUnits(), Battle.Buff.of(h.augments), copyBoard(o), Battle.Buff.of(o.augments), 1.0, rng);
                    opponentName = o.name;
                    humanOpp = o.index;
                } else {
                    Battle bt = new Battle(a.boardUnits(), Battle.Buff.of(a.augments), copyBoard(b), Battle.Buff.of(b.augments), 1.0, rng);
                    bt.run();
                    outcomes[a.index] = outcomeOf(bt, false, false);
                    outcomes[b.index] = outcomeOf(bt, false, true);
                }
            }
        }
        touch();
    }

    private int humanOpp = -1;

    private Outcome outcomeOf(Battle b, boolean pve, boolean mirrored) {
        Outcome o = new Outcome();
        o.pve = pve;
        int me = mirrored ? 1 : 0;
        o.draw = b.winner == 2;
        o.won = b.winner == me;
        o.enemySurvivors = b.survivors(1 - me);
        return o;
    }

    private List<Unit> copyBoard(PlayerState p) {
        List<Unit> l = new ArrayList<>();
        for (Unit u : p.boardUnits()) {
            Unit c = new Unit(u.champ, u.star);
            c.slot = u.slot;
            c.items.addAll(u.items);
            l.add(c);
        }
        return l;
    }

    private List<Unit> makeCreeps() {
        List<Unit> l = new ArrayList<>();
        int n = round <= 4 ? round : Math.min(8, 3 + round / 6 + 1);
        double scaleStar = round > 12 ? 2 : 1;
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < n; i++) {
            Champ c = Champ.CREEPS.get(rng.nextInt(Champ.CREEPS.size()));
            Unit u = new Unit(c, scaleStar > 1 ? 2 : 1);
            int cell;
            do { cell = (2 + rng.nextInt(2)) * Unit.COLS + rng.nextInt(Unit.COLS); } while (!used.add(cell));
            u.slot = Unit.BOARD0 + cell;
            l.add(u);
        }
        return l;
    }

    private double creepScale() { return round <= 4 ? 0.55 + 0.08 * round : 1.0 + 0.1 * round; }

    private void finishHumanBattle() {
        humanBattleDone = true;
        Battle b = battle;
        Outcome mine = outcomeOf(b, roundType == RoundType.PVE, false);
        outcomes[0] = mine;
        if (roundType == RoundType.PVP && humanOpp > 0) outcomes[humanOpp] = outcomeOf(b, false, true);
        phase = Phase.RESULT;
        timer = RESULT_TICKS;
        if (mine.pve) say(mine.won ? "\u00a7aYou cleared the monsters!" : "\u00a77The monsters won this one.");
        else if (mine.draw) say("\u00a77Draw vs " + opponentName);
        else if (mine.won) say("\u00a7aYou won vs " + opponentName + "!");
        else say("\u00a7cYou lost vs " + opponentName + ".");
        touch();
    }

    private void endRound() {
        // ghost fights and the human's own pairing may leave a bot without an outcome: treat as no change
        List<PlayerState> died = new ArrayList<>();
        int dmgBase = Math.min(8, 2 + round / 4);
        for (PlayerState p : players) {
            if (!p.alive) continue;
            Outcome o = outcomes[p.index];
            if (o == null) continue;
            if (o.pve) {
                if (o.won) {
                    int drops = round >= 6 ? 2 : 1;
                    for (int i = 0; i < drops; i++) p.items.add(Item.comp(rng.nextInt(Item.COMP_COUNT)));
                    if (!p.bot) say("\u00a7aMonsters dropped " + drops + " item component(s).");
                }
                continue;
            }
            if (o.draw) continue;
            if (o.won) { p.streak = Math.max(1, p.streak + 1); p.gold += 1; }
            else {
                p.streak = Math.min(-1, p.streak - 1);
                int dmg = dmgBase + o.enemySurvivors;
                p.hp -= dmg;
                if (!p.bot) say("\u00a7cYou took " + dmg + " damage.");
                if (p.hp <= 0) died.add(p);
            }
        }
        // placements: lowest HP (most negative) dies first -> worst placement
        died.sort(Comparator.comparingInt((PlayerState p) -> p.hp));
        int place = aliveCount();
        for (PlayerState p : died) {
            p.alive = false;
            p.placement = place--;
            for (Unit u : p.allUnits()) pool[u.champ.idx] += u.poolCopies();
            say("\u00a78" + p.name + " was eliminated (#" + p.placement + ")");
        }
        battle = null;
        humanOpp = -1;
        if (!me().alive) { phase = Phase.OVER; humanPlacement = me().placement; touch(); return; }
        if (aliveCount() == 1) { phase = Phase.OVER; humanPlacement = 1; me().placement = 1; say("\u00a76\u00a7lVICTORY! You are #1!"); touch(); return; }
        beginRound();
    }

    // ================= tick =================
    public void tick() {
        switch (phase) {
            case PLANNING -> {
                if (--timer <= 0 || humanReady) startCombat();
            }
            case COMBAT -> {
                if (battle == null) { phase = Phase.RESULT; timer = 1; return; }
                battle.step();
                if (battle.over && !humanBattleDone) finishHumanBattle();
            }
            case RESULT -> { if (--timer <= 0) endRound(); }
            case AUGMENT -> {
                if (--timer <= 0 && !augChoices.isEmpty()) pickAugment(0);
            }
            case CAROUSEL -> {
                int turn = carouselTurn();
                if (turn < 0) return;
                if (turn == 0) {
                    if (--timer <= 0) {
                        for (int i = 0; i < carousel.size(); i++) if (carousel.get(i).takenBy < 0) { takeCarousel(0, i); break; }
                    }
                } else if (--carDelay <= 0) {
                    int best = -1;
                    for (int i = 0; i < carousel.size(); i++) {
                        CarEntry e = carousel.get(i);
                        if (e.takenBy >= 0) continue;
                        if (best < 0 || e.champ.cost > carousel.get(best).champ.cost) best = i;
                    }
                    if (best >= 0) takeCarousel(turn, best);
                }
            }
            default -> { }
        }
    }

    // ================= economy / shop =================
    public void addXp(PlayerState p, int n) {
        p.xp += n;
        while (p.level < 9 && p.xp >= p.xpNeeded()) {
            p.xp -= p.xpNeeded();
            p.level++;
            if (!p.bot) say("\u00a7aLevel up! You are now level " + p.level + ".");
        }
        if (p.level >= 9) p.xp = 0;
    }

    public Champ randomChamp(int cost) {
        List<Champ> cs = Champ.ofCost(cost);
        int total = 0;
        for (Champ c : cs) total += Math.max(0, pool[c.idx]);
        if (total <= 0) return cs.get(rng.nextInt(cs.size()));
        int r = rng.nextInt(total);
        for (Champ c : cs) { r -= Math.max(0, pool[c.idx]); if (r < 0) return c; }
        return cs.get(0);
    }

    public void rollShop(PlayerState p) {
        int[] odds = ODDS[Math.min(8, Math.max(0, p.level - 1))];
        for (int i = 0; i < p.shop.length; i++) {
            int r = rng.nextInt(100), acc = 0, cost = 1;
            for (int k = 0; k < 5; k++) { acc += odds[k]; if (r < acc) { cost = k + 1; break; } }
            Champ pick = null;
            for (int c = cost; c >= 1 && pick == null; c--) {
                int total = 0;
                for (Champ ch : Champ.ofCost(c)) total += Math.max(0, pool[ch.idx]);
                if (total > 0) pick = randomChamp(c);
            }
            p.shop[i] = pick;
        }
    }

    /** Puts a new 1-star unit in the player's bench (merging or selling it if there is no room). */
    public Unit giveUnit(PlayerState p, Champ c, boolean unused) {
        if (pool[c.idx] > 0) pool[c.idx]--;
        int free = p.freeBench();
        if (free >= 0) {
            Unit u = new Unit(c, 1);
            p.place(u, free);
            merge(p);
            return u;
        }
        List<Unit> same = new ArrayList<>();
        for (Unit x : p.allUnits()) if (x.champ == c && x.star == 1) same.add(x);
        if (same.size() >= 2) {
            same.sort(Comparator.comparingInt((Unit x) -> x.onBoard() ? 0 : 1).thenComparingInt(x -> x.slot));
            Unit a = same.get(0), b = same.get(1);
            int slot = a.slot;
            Unit n = new Unit(c, 2);
            for (Unit x : new Unit[]{a, b}) {
                for (Item it : x.items) { if (n.items.size() < 3) n.items.add(it); else p.items.add(it); }
                p.remove(x);
            }
            p.place(n, slot);
            if (!p.bot) say("\u00a7e" + c.name + " upgraded to \u2605\u2605!");
            merge(p);
            return n;
        }
        p.gold += c.cost;
        pool[c.idx]++;
        if (!p.bot) say("\u00a77Bench full: " + c.name + " was sold for " + c.cost + "g.");
        return null;
    }

    /** Merges 3 copies of the same champion/star into one with +1 star, repeatedly. */
    public void merge(PlayerState p) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Champ c : Champ.ALL) {
                for (int star = 1; star <= 2; star++) {
                    List<Unit> same = new ArrayList<>();
                    for (Unit u : p.allUnits()) if (u.champ == c && u.star == star) same.add(u);
                    if (same.size() < 3) continue;
                    same.sort(Comparator.comparingInt((Unit u) -> u.onBoard() ? 0 : 1).thenComparingInt(u -> u.slot));
                    List<Unit> three = new ArrayList<>(same.subList(0, 3));
                    int slot = three.get(0).slot;
                    Unit n = new Unit(c, star + 1);
                    for (Unit u : three) {
                        for (Item it : u.items) { if (n.items.size() < 3) n.items.add(it); else p.items.add(it); }
                        p.remove(u);
                    }
                    p.place(n, slot);
                    if (!p.bot) say("\u00a7e" + c.name + " upgraded to " + "\u2605".repeat(star + 1) + "!");
                    changed = true;
                    break;
                }
                if (changed) break;
            }
        }
    }

    // ================= player actions (return error text or null) =================
    private boolean inCombat() { return phase == Phase.COMBAT; }

    public String buy(PlayerState p, int slot) {
        if (!p.alive) return "You are eliminated.";
        if (slot < 0 || slot >= p.shop.length || p.shop[slot] == null) return "Nothing to buy.";
        Champ c = p.shop[slot];
        if (p.gold < c.cost) return "Not enough gold.";
        if (pool[c.idx] <= 0) return "Sold out.";
        if (p.freeBench() < 0) {
            int same = 0;
            for (Unit u : p.allUnits()) if (u.champ == c && u.star == 1) same++;
            if (same < 2) return "Bench is full.";
        }
        p.gold -= c.cost;
        p.shop[slot] = null;
        giveUnit(p, c, true);
        touch();
        return null;
    }

    public String reroll(PlayerState p) {
        int cost = p.rerollCost();
        if (p.gold < cost) return "Not enough gold.";
        p.gold -= cost;
        rollShop(p);
        touch();
        return null;
    }

    public String buyXp(PlayerState p) {
        if (p.level >= 9) return "Max level.";
        if (p.gold < 4) return "Not enough gold.";
        p.gold -= 4;
        addXp(p, 4);
        touch();
        return null;
    }

    public String toggleLock(PlayerState p) { p.locked = !p.locked; touch(); return null; }

    private Unit find(PlayerState p, int unitId) {
        for (Unit u : p.allUnits()) if (u.id == unitId) return u;
        return null;
    }

    public String sell(PlayerState p, int unitId) {
        Unit u = find(p, unitId);
        if (u == null) return "Unit not found.";
        if (u.onBoard() && inCombat() && p.index == 0) return "Can't sell a fighting unit.";
        p.remove(u);
        p.items.addAll(u.items);
        p.gold += u.sellValue();
        pool[u.champ.idx] += u.poolCopies();
        touch();
        return null;
    }

    public String move(PlayerState p, int unitId, int target) {
        Unit u = find(p, unitId);
        if (u == null) return "Unit not found.";
        boolean tb = target >= Unit.BOARD0;
        if (target < 0 || (!tb && target >= Unit.BENCH_SIZE) || (tb && target - Unit.BOARD0 >= Unit.BOARD_CELLS)) return "Invalid slot.";
        if (u.slot == target) return null;
        if ((tb || u.onBoard()) && inCombat() && p.index == 0) return "Can't rearrange the board during combat.";
        Unit other = p.at(target);
        if (tb && !u.onBoard() && other == null && p.boardCount() >= p.level) return "Board is full (level " + p.level + ").";
        int old = u.slot;
        p.remove(u);
        if (other != null) { p.remove(other); p.place(other, old); }
        p.place(u, target);
        touch();
        return null;
    }

    public String equip(PlayerState p, int itemIdx, int unitId) {
        if (itemIdx < 0 || itemIdx >= p.items.size()) return "Invalid item.";
        Unit u = find(p, unitId);
        if (u == null) return "Unit not found.";
        Item it = p.items.get(itemIdx);
        if (it.isComp()) {
            for (int i = 0; i < u.items.size(); i++) {
                Item h = u.items.get(i);
                if (h.isComp()) {
                    p.items.remove(itemIdx);
                    Item combo = Item.combine(h, it);
                    u.items.set(i, combo);
                    say("\u00a7dCrafted " + combo.name() + "!");
                    touch();
                    return null;
                }
            }
        }
        if (u.items.size() >= 3) return "That champion already holds 3 items.";
        p.items.remove(itemIdx);
        u.items.add(it);
        touch();
        return null;
    }

    public String unequip(PlayerState p, int unitId, int itemIdx) {
        Unit u = find(p, unitId);
        if (u == null || itemIdx < 0 || itemIdx >= u.items.size()) return "Invalid item.";
        p.items.add(u.items.remove(itemIdx));
        touch();
        return null;
    }

    public String combineInventory(PlayerState p, int i, int j) {
        if (i == j || i < 0 || j < 0 || i >= p.items.size() || j >= p.items.size()) return "Invalid items.";
        Item a = p.items.get(i), b = p.items.get(j);
        if (!a.isComp() || !b.isComp()) return "Only basic components combine.";
        Item c = Item.combine(a, b);
        p.items.remove(Math.max(i, j));
        p.items.remove(Math.min(i, j));
        p.items.add(c);
        say("\u00a7dCrafted " + c.name() + "!");
        touch();
        return null;
    }

    public String ready() {
        if (phase != Phase.PLANNING) return "Not in planning phase.";
        humanReady = true;
        return null;
    }

    // ================= traits (for UI) =================
    public static Map<Trait, Integer> traitCounts(List<Unit> board, boolean traitBonus) {
        Map<Trait, Set<Integer>> m = new EnumMap<>(Trait.class);
        for (Unit u : board) {
            if (u.champ.creep) continue;
            m.computeIfAbsent(u.champ.origin, k -> new HashSet<>()).add(u.champ.idx);
            m.computeIfAbsent(u.champ.role, k -> new HashSet<>()).add(u.champ.idx);
        }
        Map<Trait, Integer> r = new EnumMap<>(Trait.class);
        for (var e : m.entrySet()) r.put(e.getKey(), e.getValue().size() + (traitBonus ? 1 : 0));
        return r;
    }
}
