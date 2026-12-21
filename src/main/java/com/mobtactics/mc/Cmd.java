package com.mobtactics.mc;

import net.minecraft.client.Minecraft;

import java.util.Locale;

/** "/tactics" (or "/mt") chat command, handled on the client. */
final class Cmd {
    static volatile boolean pendingOpen;

    private Cmd() {}

    /** @return true if the input should still be sent to the server, false if handled here. */
    static boolean allowSend(String command) {
        String c = command.trim();
        String lower = c.toLowerCase(Locale.ROOT);
        String rest;
        if (lower.equals("tactics") || lower.equals("mt")) rest = "";
        else if (lower.startsWith("tactics ")) rest = c.substring(8).trim();
        else if (lower.startsWith("mt ")) rest = c.substring(3).trim();
        else return true;
        try {
            run(rest.toLowerCase(Locale.ROOT));
        } catch (Throwable t) {
            Ui.msg("\u00a7cCommand failed: " + t);
        }
        return false;
    }

    private static void run(String sub) {
        Minecraft mc = Minecraft.getInstance();
        switch (sub) {
            case "start", "play", "new" -> Manager.start(mc);
            case "stop", "quit", "end" -> { if (Manager.active()) Manager.stop(); else Ui.msg("No match is running."); }
            case "menu", "open", "board", "" -> {
                if (Manager.active()) pendingOpen = true;
                else { help(); }
            }
            default -> help();
        }
    }

    private static void help() {
        Ui.msg("Mob Tactics - auto chess with Minecraft mobs");
        Ui.msg(" \u00a7e/tactics start \u00a77- build the arena and begin a match (singleplayer)");
        Ui.msg(" \u00a7e/tactics menu \u00a77(or key \u00a7eG\u00a77) - open the board");
        Ui.msg(" \u00a7e/tactics stop \u00a77- end the match and remove the arena");
    }
}
