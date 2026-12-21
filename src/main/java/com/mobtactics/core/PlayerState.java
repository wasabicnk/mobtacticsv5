package com.mobtactics.core;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class PlayerState {
    public final int index;
    public final String name;
    public final boolean bot;

    public int gold = 3, level = 1, xp = 0, hp = 100;
    public int streak = 0;                 // >0 win streak, <0 loss streak
    public boolean alive = true;
    public int placement = 0;
    public boolean locked = false;

    public Champ[] shop = new Champ[5];
    public final Unit[] bench = new Unit[Unit.BENCH_SIZE];
    public final Unit[] board = new Unit[Unit.BOARD_CELLS];
    public final List<Item> items = new ArrayList<>();
    public final Set<Augment> augments = EnumSet.noneOf(Augment.class);

    public PlayerState(int index, String name, boolean bot) {
        this.index = index; this.name = name; this.bot = bot;
    }

    public boolean has(Augment a) { return augments.contains(a); }

    public int boardCount() {
        int n = 0;
        for (Unit u : board) if (u != null) n++;
        return n;
    }

    public List<Unit> allUnits() {
        List<Unit> l = new ArrayList<>();
        for (Unit u : bench) if (u != null) l.add(u);
        for (Unit u : board) if (u != null) l.add(u);
        return l;
    }

    public List<Unit> boardUnits() {
        List<Unit> l = new ArrayList<>();
        for (Unit u : board) if (u != null) l.add(u);
        return l;
    }

    public int freeBench() {
        for (int i = 0; i < bench.length; i++) if (bench[i] == null) return i;
        return -1;
    }

    public void place(Unit u, int slot) {
        u.slot = slot;
        if (slot >= Unit.BOARD0) board[slot - Unit.BOARD0] = u; else bench[slot] = u;
    }

    public void remove(Unit u) {
        if (u.onBoard()) { if (board[u.boardIdx()] == u) board[u.boardIdx()] = null; }
        else if (bench[u.slot] == u) bench[u.slot] = null;
    }

    public Unit at(int slot) {
        return slot >= Unit.BOARD0 ? board[slot - Unit.BOARD0] : bench[slot];
    }

    public int xpNeeded() {
        int[] need = {0, 2, 4, 8, 14, 24, 40, 56, 76};
        return level >= 9 ? 0 : need[level];
    }

    public int interestCap() { return has(Augment.BANKER) ? 8 : 5; }
    public int rerollCost() { return has(Augment.CHEAP_ROLLS) ? 1 : 2; }
}
