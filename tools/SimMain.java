package com.mobtactics.core;

import java.util.*;

public class SimMain {
    public static void main(String[] args) {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 200;
        long totalRounds = 0, totalTicks = 0, battles = 0, timeouts = 0, maxRounds = 0;
        int[] place = new int[9];
        Map<String, Integer> champWins = new TreeMap<>();
        double avgCost = 0, lvl = 0; int winners = 0;
        for (int g = 0; g < games; g++) {
            Game game = new Game(1000 + g, "Tester");
            int lastRoundActed = -1;
            long guard = 0;
            while (game.phase != Game.Phase.OVER) {
                if (++guard > 3_000_000) throw new RuntimeException("stuck game " + g + " round " + game.round + " phase " + game.phase);
                switch (game.phase) {
                    case AUGMENT -> game.pickAugment(0);
                    case CAROUSEL -> {
                        if (game.carouselTurn() == 0)
                            for (int i = 0; i < game.carousel.size(); i++) if (game.carousel.get(i).takenBy < 0) { game.pickCarousel(i); break; }
                    }
                    case PLANNING -> {
                        if (lastRoundActed != game.round) { BotAI.act(game, game.me()); lastRoundActed = game.round; }
                        game.ready();
                    }
                    default -> { }
                }
                Battle before = game.battle;
                game.tick();
                if (before != null && before.over && game.phase == Game.Phase.RESULT && before.tick > 0) {
                    battles++; totalTicks += before.tick; if (before.tick >= Battle.MAX_TICKS) timeouts++;
                }
            }
            totalRounds += game.round;
            maxRounds = Math.max(maxRounds, game.round);
            place[game.humanPlacement]++;
            // top-1 players' champions
            for (PlayerState p : game.players) if (p.alive) {
                double c = 0; for (Unit u : p.boardUnits()) { c += u.champ.cost; champWins.merge(u.champ.name + " " + u.star + "*", 1, Integer::sum); }
                avgCost += c / Math.max(1, p.boardCount()); lvl += p.level; winners++;
            }
        }
        System.out.printf("games=%d avgRounds=%.1f maxRounds=%d battles=%d avgBattleSec=%.1f timeouts=%.1f%%%n",
                games, totalRounds / (double) games, maxRounds, battles, totalTicks / (double) Math.max(1, battles) / 20.0, 100.0 * timeouts / Math.max(1, battles));
        System.out.printf("winner board avg cost=%.2f avg level=%.1f%n", avgCost / winners, lvl / winners);
        System.out.println("human placement histogram (1..8): " + Arrays.toString(Arrays.copyOfRange(place, 1, 9)));
        List<Map.Entry<String, Integer>> e = new ArrayList<>(champWins.entrySet());
        e.sort((a, b) -> b.getValue() - a.getValue());
        System.out.println("most common final-board units: " + e.subList(0, Math.min(15, e.size())));
    }
}
