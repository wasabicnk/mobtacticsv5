package com.mobtactics.core;

import java.util.*;

public class Fuzz {
    static void check(Game g, String where) {
        // pool conservation
        int[] owned = new int[Champ.ALL.size()];
        for (PlayerState p : g.players) {
            if (p.gold < 0) throw new RuntimeException("negative gold " + where);
            if (p.alive && p.boardCount() > Math.max(p.level, 1) + 0) {
                // a level can't drop, but bots/carousel may place beyond? only human move() enforces; bots arrange() uses level
                throw new RuntimeException("board over limit " + p.boardCount() + ">" + p.level + " " + where);
            }
            Set<Integer> ids = new HashSet<>();
            for (Unit u : p.allUnits()) {
                if (!ids.add(u.id)) throw new RuntimeException("dup unit id " + where);
                if (p.at(u.slot) != u) throw new RuntimeException("slot mismatch " + where);
                if (u.items.size() > 3) throw new RuntimeException("too many items " + where);
                owned[u.champ.idx] += u.poolCopies();
            }
        }
        for (Champ c : Champ.ALL) {
            int total = g.pool[c.idx] + owned[c.idx];
            // units held on the carousel are removed from the pool only when taken, so equality must hold
            if (total != Champ.POOL_SIZE[c.cost]) throw new RuntimeException("pool mismatch " + c.name + " " + total + " vs " + Champ.POOL_SIZE[c.cost] + " " + where);
        }
    }

    public static void main(String[] args) {
        int games = Integer.parseInt(args[0]);
        Random r = new Random(7);
        for (int gi = 0; gi < games; gi++) {
            Game g = new Game(500 + gi, "Fuzz");
            long guard = 0;
            while (g.phase != Game.Phase.OVER) {
                if (++guard > 2_000_000) throw new RuntimeException("stuck");
                PlayerState me = g.me();
                int n = r.nextInt(4);
                for (int k = 0; k < n && me.alive; k++) {
                    switch (r.nextInt(12)) {
                        case 0 -> g.buy(me, r.nextInt(7) - 1);
                        case 1 -> g.reroll(me);
                        case 2 -> g.buyXp(me);
                        case 3 -> g.toggleLock(me);
                        case 4 -> { List<Unit> us = me.allUnits(); if (!us.isEmpty()) g.sell(me, us.get(r.nextInt(us.size())).id); }
                        case 5, 6, 7 -> {
                            List<Unit> us = me.allUnits();
                            if (!us.isEmpty()) g.move(me, us.get(r.nextInt(us.size())).id, r.nextBoolean() ? r.nextInt(11) - 1 : Unit.BOARD0 + r.nextInt(30) - 1);
                        }
                        case 8 -> { List<Unit> us = me.allUnits(); if (!us.isEmpty() && !me.items.isEmpty()) g.equip(me, r.nextInt(me.items.size() + 1), us.get(r.nextInt(us.size())).id); }
                        case 9 -> { List<Unit> us = me.allUnits(); if (!us.isEmpty()) g.unequip(me, us.get(r.nextInt(us.size())).id, r.nextInt(4)); }
                        case 10 -> g.combineInventory(me, r.nextInt(5), r.nextInt(5));
                        default -> { if (r.nextInt(30) == 0) g.ready(); }
                    }
                }
                if (g.phase == Game.Phase.AUGMENT && r.nextInt(20) == 0) g.pickAugment(r.nextInt(4));
                if (g.phase == Game.Phase.CAROUSEL && g.carouselTurn() == 0 && r.nextInt(10) == 0) g.pickCarousel(r.nextInt(9));
                g.tick();
                if (guard % 97 == 0) check(g, "game " + gi + " round " + g.round + " phase " + g.phase);
            }
            check(g, "end of game " + gi);
        }
        System.out.println("fuzz OK: " + games + " games");
    }
}
