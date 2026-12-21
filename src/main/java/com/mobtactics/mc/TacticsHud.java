package com.mobtactics.mc;

import com.mobtactics.core.Game;
import com.mobtactics.core.Snap;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Always-on overlay while a match is running: round info, traits, standings and the event log. */
final class TacticsHud {
    private static boolean failed;

    private TacticsHud() {}

    private record Line(String text, int color) {}

    static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        if (failed) return;
        try {
            Snap s = Manager.snap;
            if (s == null) return;
            Minecraft mc = Minecraft.getInstance();
            Font font = mc.font;
            int sw = mc.getWindow().getGuiScaledWidth();

            // ---- top centre: round / economy ----
            List<Line> top = new ArrayList<>();
            String phase = switch (s.phase) {
                case PLANNING -> "Planning " + s.timerSec + "s";
                case COMBAT -> "Combat vs " + s.opponent;
                case RESULT -> "Round over";
                case CAROUSEL -> "Carousel";
                case AUGMENT -> "Choose an augment";
                case OVER -> s.placement == 1 ? "VICTORY!" : "Eliminated - #" + s.placement;
            };
            top.add(new Line("Round " + s.round + " (" + s.roundType.name().toLowerCase() + ")  \u00b7  " + phase, 0xFFFFD866));
            top.add(new Line("Gold " + s.gold + "  \u00b7  Lv " + s.level + (s.xpNeed > 0 ? " (" + s.xp + "/" + s.xpNeed + ")" : " (max)")
                    + "  \u00b7  HP " + s.hp + "  \u00b7  Board " + s.boardCount + "/" + s.boardLimit, 0xFFE8E8E8));
            if (s.streak != 0) top.add(new Line((s.streak > 0 ? "Win streak " : "Loss streak ") + Math.abs(s.streak), s.streak > 0 ? 0xFF7CE38B : 0xFFFF8080));
            if (System.currentTimeMillis() < Manager.toastUntil) top.add(new Line(Manager.toast, 0xFFFF6B6B));
            if (s.phase == Game.Phase.PLANNING || s.phase == Game.Phase.AUGMENT || s.phase == Game.Phase.CAROUSEL)
                top.add(new Line("Press G to open the board", 0xFF8A8F98));
            box(g, font, top, -1, sw / 2, 4, true);

            // ---- left: traits ----
            List<Line> tr = new ArrayList<>();
            for (Snap.TraitView t : s.traits) {
                String bp = bp(t);
                int col = t.level() >= 0 ? (t.origin() ? 0xFF7CE38B : 0xFF7CC8FF) : 0xFF8A8F98;
                tr.add(new Line(t.label() + " " + t.count() + "  " + bp, col));
            }
            if (!tr.isEmpty()) box(g, font, tr, -1, 4, 40, false);

            // ---- right: standings ----
            List<Line> st = new ArrayList<>();
            int rank = 1;
            for (Snap.PlayerView p : s.players) {
                String nm = p.name().replace(" (bot)", "");
                String txt = (p.alive() ? rank + ". " : "x  ") + nm + "  " + p.hp();
                st.add(new Line(txt, p.me() ? 0xFFFFD866 : p.alive() ? 0xFFE8E8E8 : 0xFF666666));
                if (p.alive()) rank++;
            }
            int maxW = 0;
            for (Line l : st) maxW = Math.max(maxW, font.width(l.text()));
            box(g, font, st, -1, sw - maxW - 12, 4, false);

            // ---- bottom-left: recent events ----
            List<Line> lg = new ArrayList<>();
            for (String l : s.log) lg.add(new Line(l.replaceAll("\u00a7.", ""), 0xFFC8C8C8));
            if (!lg.isEmpty()) box(g, font, lg, 0x70000000, 4, mc.getWindow().getGuiScaledHeight() - lg.size() * 10 - 40, false);
        } catch (Throwable t) {
            failed = true;
            MobTactics.LOG.error("HUD failed, disabled until restart", t);
        }
    }

    private static String bp(Snap.TraitView t) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < t.breaks().length; i++) {
            if (i > 0) sb.append('/');
            sb.append(t.breaks()[i]);
        }
        return sb.append(')').toString();
    }

    /** Draws lines in a translucent box. x is the left edge, or the centre when centered. */
    private static void box(GuiGraphicsExtractor g, Font font, List<Line> lines, int bg, int x, int y, boolean centered) {
        if (lines.isEmpty()) return;
        int w = 0;
        for (Line l : lines) w = Math.max(w, font.width(l.text()));
        int bw = w + 8, bh = lines.size() * 10 + 4;
        int bx = centered ? x - bw / 2 : x - 4;
        g.fill(bx, y - 2, bx + bw, y - 2 + bh, bg == -1 ? 0x90000000 : bg);
        int ty = y;
        for (Line l : lines) {
            int tx = centered ? x - font.width(l.text()) / 2 : x;
            g.text(font, l.text(), tx, ty, l.color(), true);
            ty += 10;
        }
    }
}
