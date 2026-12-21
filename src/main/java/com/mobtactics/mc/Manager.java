package com.mobtactics.mc;

import com.mobtactics.core.Game;
import com.mobtactics.core.Snap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.function.Function;

/** Owns the running match. The game itself runs on the integrated server thread; the UI reads {@link #snap}. */
final class Manager {
    private Manager() {}

    static volatile Game game;
    static volatile Snap snap;
    static volatile String toast = "";
    static volatile long toastUntil;
    static volatile boolean wantOpen;           // set by the server thread when a decision is needed

    private static MinecraftServer server;
    private static Arena arena;
    private static Game.Phase lastPhase;
    private static int overTicks;

    static boolean active() { return game != null; }

    // ---------- called on the client thread ----------
    static void start(Minecraft mc) {
        if (active()) { Ui.msg("A match is already running. Use /tactics stop first."); return; }
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.level == null || mc.player == null) {
            Ui.msg("\u00a7cMob Tactics only works in a singleplayer world.");
            return;
        }
        ResourceKey<Level> dim = mc.level.dimension();
        BlockPos pos = mc.player.blockPosition();
        String name = mc.player.getName().getString();
        server = srv;
        srv.execute(() -> {
            try {
                ServerLevel sl = srv.getLevel(dim);
                if (sl == null) { Ui.msg("\u00a7cCould not find the world."); return; }
                Arena.cleanupTagged(sl);
                Arena a = new Arena(sl, pos);
                a.build();
                arena = a;
                Game g = new Game(System.nanoTime(), name);
                game = g;
                snap = Snap.of(g);
                lastPhase = null;
                overTicks = 0;
                wantOpen = true;
                Ui.msg("\u00a7aMatch started! Press \u00a7eG \u00a7ato open the board. The arena is to the east of you.");
            } catch (Throwable t) {
                MobTactics.LOG.error("Failed to start match", t);
                Ui.msg("\u00a7cFailed to start: " + t);
                game = null;
            }
        });
    }

    static void stop() {
        MinecraftServer srv = server;
        if (srv == null) { abandon(); return; }
        srv.execute(Manager::stopNow);
    }

    /** The world is gone (left the world / server stopped): drop state without touching blocks. */
    static void abandon() {
        game = null; snap = null; arena = null; server = null;
    }

    // ---------- server thread ----------
    private static void stopNow() {
        try { if (arena != null) arena.teardown(); } catch (Throwable t) { MobTactics.LOG.warn("teardown failed", t); }
        arena = null; game = null; snap = null;
        Ui.msg("Match ended. The arena was removed.");
    }

    static void onServerTick(MinecraftServer srv) {
        Game g = game;
        if (g == null) return;
        try {
            g.tick();
            if (arena != null) arena.sync(g);
            snap = Snap.of(g);
            if (g.phase != lastPhase) {
                if (g.phase == Game.Phase.AUGMENT || (g.phase == Game.Phase.CAROUSEL)) wantOpen = true;
                lastPhase = g.phase;
            }
            if (g.phase == Game.Phase.OVER && ++overTicks > 20 * 90) stopNow();
        } catch (Throwable t) {
            MobTactics.LOG.error("Game tick failed", t);
            Ui.msg("\u00a7cInternal error, match stopped: " + t);
            stopNow();
        }
    }

    /** Runs a game action on the server thread; a returned error string is shown to the player. */
    static void act(Function<Game, String> f) {
        MinecraftServer srv = server;
        if (srv == null) return;
        srv.execute(() -> {
            Game g = game;
            if (g == null) return;
            String err;
            try { err = f.apply(g); } catch (Throwable t) { err = t.toString(); MobTactics.LOG.warn("action failed", t); }
            if (err != null) { toast = err; toastUntil = System.currentTimeMillis() + 3000; }
            snap = Snap.of(g);
        });
    }
}
