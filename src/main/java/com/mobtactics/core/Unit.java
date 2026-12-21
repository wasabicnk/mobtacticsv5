package com.mobtactics.core;

import java.util.ArrayList;
import java.util.List;

/** A champion owned by a player (bench or board). */
public final class Unit {
    private static int next = 1;

    public static final int BENCH_SIZE = 9;
    public static final int COLS = 7, HOME_ROWS = 4;
    public static final int BOARD_CELLS = COLS * HOME_ROWS;
    public static final int BOARD0 = 100;     // slot >= BOARD0 means on board (idx = slot - BOARD0)

    public final int id;
    public final Champ champ;
    public int star = 1;
    public final List<Item> items = new ArrayList<>();
    public int slot;

    public Unit(Champ champ, int star) {
        this.id = next++;
        this.champ = champ;
        this.star = star;
    }

    public boolean onBoard() { return slot >= BOARD0; }
    public int boardIdx() { return slot - BOARD0; }
    public int col() { return boardIdx() % COLS; }
    public int row() { return boardIdx() / COLS; }   // 0 = back, 3 = front (touching the middle)

    /** Gold refunded when selling. */
    public int sellValue() {
        int base = champ.cost;
        if (star == 2) return base == 1 ? 3 : base * 3 - 1;
        if (star == 3) return base * 9 - 1;
        return base;
    }

    /** Copies of this champion that go back to the pool when sold. */
    public int poolCopies() { return star == 1 ? 1 : star == 2 ? 3 : 9; }

    public String label() { return champ.name + " " + "\u2605".repeat(star); }
}
