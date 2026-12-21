package com.mobtactics.core;

import java.util.*;

/** Simple but sensible computer player: economy, buying toward traits, positioning and itemizing. */
final class BotAI {
    private BotAI() {}

    private static int targetLevel(int round) {
        if (round < 3) return 1;
        if (round < 5) return 3;
        if (round < 8) return 5;
        if (round < 12) return 6;
        if (round < 16) return 7;
        if (round < 22) return 8;
        return 9;
    }

    static void act(Game g, PlayerState p) {
        // keep the bench from clogging up
        while (p.freeBench() < 0) {
            Unit worst = null;
            for (Unit u : p.bench) if (u != null && (worst == null || value(u) < value(worst))) worst = u;
            if (worst == null) break;
            g.sell(p, worst.id);
        }
        boolean allIn = p.hp < 40 || g.round >= 22;
        int floor = allIn ? 0 : g.round < 5 ? 0 : p.hp >= 60 ? 50 : 30;

        while (p.level < targetLevel(g.round) && p.gold >= 4 && p.level < 9) g.buyXp(p);

        int rolls = 0;
        while (true) {
            buyPass(g, p, floor);
            if (p.gold - floor >= p.rerollCost() + 2 && rolls < 8 && (p.boardCount() < p.level || allIn || p.gold - floor > 10)) {
                if (g.reroll(p) != null) break;
                rolls++;
            } else break;
        }
        // extra levels with surplus gold
        while (p.level < 9 && p.gold - floor >= 4 && g.round >= 6 && rolls < 12) { g.buyXp(p); rolls++; }

        g.merge(p);
        craftItems(g, p);
        arrange(p);
        equipItems(p);
    }

    private static void buyPass(Game g, PlayerState p, int floor) {
        boolean again = true;
        int guard = 0;
        while (again && guard++ < 10) {
            again = false;
            int best = -1;
            double bestScore = 0;
            for (int i = 0; i < p.shop.length; i++) {
                Champ c = p.shop[i];
                if (c == null || p.gold < c.cost) continue;
                double s = score(p, c);
                boolean urgent = s >= 40 || p.boardCount() < p.level || (c.cost >= 3 && p.level >= 6);
                if (!urgent && p.gold - c.cost < floor) continue;
                if (s > bestScore) { bestScore = s; best = i; }
            }
            if (best >= 0 && bestScore > 5) {
                if (g.buy(p, best) == null) again = true;
            }
        }
    }

    private static double score(PlayerState p, Champ c) {
        int owned = 0;
        Set<Integer> have = new HashSet<>();
        for (Unit u : p.allUnits()) {
            if (u.champ == c) owned += u.star >= 2 ? 0 : 1;   // already-upgraded copies do not pull us further
            have.add(u.champ.idx);
        }
        double s = c.cost * 5 + owned * 22;
        for (int idx : have) {
            Champ o = Champ.ALL.get(idx);
            if (o.origin == c.origin) s += 5;
            if (o.role == c.role) s += 5;
        }
        if (c.cost >= p.level - 2) s += 6;
        if (c.cost > Math.max(2, p.level - 1) + 1) s -= 12;      // too expensive for the board we can afford
        if (owned == 0 && p.boardCount() >= p.level && c.cost <= 2) s -= 8;
        return s;
    }

    private static double value(Unit u) {
        return u.champ.cost * Math.pow(2.6, u.star - 1) * 10 + u.items.size() * 4;
    }

    private static void arrange(PlayerState p) {
        List<Unit> all = p.allUnits();
        // pick the best `level` units, preferring ones that share traits
        List<Unit> chosen = new ArrayList<>();
        List<Unit> pool = new ArrayList<>(all);
        while (chosen.size() < p.level && !pool.isEmpty()) {
            Unit best = null;
            double bestV = -1;
            for (Unit u : pool) {
                double v = value(u);
                for (Unit c : chosen) {
                    if (c.champ.origin == u.champ.origin) v += 6;
                    if (c.champ.role == u.champ.role) v += 6;
                    if (c.champ == u.champ) v -= 8;
                }
                if (v > bestV) { bestV = v; best = u; }
            }
            chosen.add(best);
            pool.remove(best);
        }
        for (Unit u : all) p.remove(u);
        // bench first, then the board
        int bi = 0;
        for (Unit u : pool) p.place(u, bi++);
        // preferred rows: 3 = front
        int[] used = new int[Unit.HOME_ROWS];
        chosen.sort(Comparator.comparingInt((Unit u) -> prefRow(u)).reversed().thenComparingInt(u -> u.id));
        for (Unit u : chosen) {
            int pr = prefRow(u);
            int row = -1;
            for (int d = 0; d < Unit.HOME_ROWS && row < 0; d++) {
                for (int cand : new int[]{pr - d, pr + d}) {
                    if (cand >= 0 && cand < Unit.HOME_ROWS && used[cand] < Unit.COLS) { row = cand; break; }
                }
            }
            if (row < 0) { p.place(u, Math.min(bi++, Unit.BENCH_SIZE - 1)); continue; }
            int[] order = {3, 2, 4, 1, 5, 0, 6};
            int col = order[used[row]++];
            p.place(u, Unit.BOARD0 + row * Unit.COLS + col);
        }
    }

    private static int prefRow(Unit u) {
        return switch (u.champ.role) {
            case GUARDIAN -> 3;
            case WARRIOR -> 3;
            case ASSASSIN -> 2;
            case MAGE -> 1;
            default -> 0;
        };
    }

    private static void craftItems(Game g, PlayerState p) {
        boolean again = true;
        while (again) {
            again = false;
            List<Integer> comps = new ArrayList<>();
            for (int i = 0; i < p.items.size(); i++) if (p.items.get(i).isComp()) comps.add(i);
            if (comps.size() >= 2) { g.combineInventory(p, comps.get(0), comps.get(1)); again = true; }
        }
    }

    private static double fit(Unit u, Item it) {
        double hp = it.hp() / 100.0, ad = it.adPct() / 10.0, as = it.asPct() / 10.0, ap = it.ap() / 10.0,
               mana = it.mana() / 10.0, armor = it.armor() / 10.0, mr = it.mr() / 10.0, crit = it.crit() / 10.0;
        return switch (u.champ.role) {
            case MAGE -> ap * 1.5 + mana + hp * 0.3 + mr * 0.3;
            case ARCHER, ASSASSIN -> ad * 1.5 + as * 1.3 + crit + hp * 0.2;
            case WARRIOR -> ad * 0.8 + armor + hp * 0.8 + as * 0.6 + mr * 0.4;
            default -> armor * 1.2 + mr * 1.2 + hp;
        };
    }

    private static void equipItems(PlayerState p) {
        List<Unit> board = p.boardUnits();
        board.sort(Comparator.comparingDouble((Unit u) -> -value(u)));
        for (int guard = 0; guard < 30 && !p.items.isEmpty(); guard++) {
            Item it = p.items.get(0);
            Unit best = null;
            double bv = -1e9;
            for (Unit u : board) {
                if (u.items.size() >= 3) continue;
                double v = fit(u, it) + value(u) * 0.01 - u.items.size() * 0.3;
                if (v > bv) { bv = v; best = u; }
            }
            if (best == null) break;
            best.items.add(p.items.remove(0));
        }
    }
}
