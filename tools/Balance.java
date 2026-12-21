package com.mobtactics.core;

import java.util.*;

public class Balance {
    static List<Unit> team(Random r, int cost, int star, int n) {
        List<Champ> cs = Champ.ofCost(cost);
        List<Unit> l = new ArrayList<>();
        Set<Integer> cells = new HashSet<>();
        for (int i = 0; i < n; i++) {
            Unit u = new Unit(cs.get(r.nextInt(cs.size())), star);
            int cell; do { cell = r.nextInt(Unit.BOARD_CELLS); } while (!cells.add(cell));
            u.slot = Unit.BOARD0 + cell;
            l.add(u);
        }
        return l;
    }

    static double wr(int c1, int s1, int n1, int c2, int s2, int n2) {
        Random r = new Random(5);
        int w = 0, N = 400;
        for (int i = 0; i < N; i++) {
            Battle b = new Battle(team(r, c1, s1, n1), new Battle.Buff(), team(r, c2, s2, n2), new Battle.Buff(), 1.0, r);
            b.run();
            if (b.winner == 0) w++;
        }
        return w / (double) N;
    }

    public static void main(String[] a) {
        System.out.println("equal count (6 v 6), win-rate of first listed:");
        for (int c = 2; c <= 5; c++) System.out.printf(" cost1 2* vs cost%d 1*: %.2f%n", c, wr(1, 2, 6, c, 1, 6));
        for (int c = 2; c <= 5; c++) System.out.printf(" cost1 3* vs cost%d 2*: %.2f%n", c, wr(1, 3, 3, c, 2, 3));
        System.out.printf(" cost5 1* vs cost1 1*: %.2f%n", wr(5, 1, 6, 1, 1, 6));
        System.out.printf(" cost3 2* vs cost3 1*: %.2f%n", wr(3, 2, 4, 3, 1, 4));
        System.out.printf(" 3x cost1 2* (same gold as ~9 cost1) vs 3x cost3 1*: %.2f%n", wr(1, 2, 3, 3, 1, 3));
    }
}
