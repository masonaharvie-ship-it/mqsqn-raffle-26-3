package com.mqsqn.raffle.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Game overlay. While a round is open it sits where the giveaway HUD sits (MOVE / SCALE HUD);
 * results use the big popup (Popup left/right and up/down).
 */
final class GameHud {
    private static final int W = 240;
    private static final int PAD = 8;

    /** One line of the panel. */
    private record Row(String text, int color, float scale, int gap) {}

    private GameHud() {}

    static boolean hasPanel() {
        GameManager.Phase p = GameManager.INSTANCE.phase();
        return p == GameManager.Phase.COUNTDOWN || p == GameManager.Phase.OPEN;
    }

    static void renderOverlay(GuiGraphicsExtractor g, Font font) {
        if (hasPanel()) {
            int[] size = size(font);
            float s = RaffleConfig.hudScale;
            s = Math.min(s, Math.min(g.guiWidth() / (float) size[0], g.guiHeight() / (float) size[1]));
            int x = RaffleHud.clamp(RaffleConfig.hudX, g.guiWidth() - (int) (size[0] * s));
            int y = RaffleHud.clamp(RaffleConfig.hudY, g.guiHeight() - (int) (size[1] * s));
            panel(g, font, x, y, s);
        } else {
            result(g, font);
        }
    }

    private static List<Row> rows(Font font, long now) {
        GameManager m = GameManager.INSTANCE;
        List<Row> rows = new ArrayList<>();
        int inner = W - PAD * 2;
        if (m.roundsToWin() > 1) {
            rows.add(new Row("Round " + m.round() + "  -  first to " + m.roundsToWin(), Ui.GRAY, 1f, 3));
        }
        if (m.phase() == GameManager.Phase.COUNTDOWN) {
            rows.add(new Row("Get ready!", Ui.WHITE, 1f, 4));
            rows.add(new Row(String.valueOf((m.remainingMs(now) + 999) / 1000), Ui.ACCENT, 3f, 4));
            rows.add(new Row(Ui.fit(font, m.type().description, inner), Ui.GRAY, 1f, 0));
        } else {
            for (String line : Ui.wrap(font, m.prompt(), (int) (inner / 1.3f), 5)) rows.add(new Row(line, Ui.WHITE, 1.3f, 2));
            String big = m.display(now);
            if (!big.isEmpty()) {
                float scale = Math.min(2.2f, inner / (float) Math.max(1, Ui.width(font, big)));
                rows.add(new Row(big, Ui.CYAN, scale, 4));
            }
            for (int i = 0; i < m.choices().size(); i++) {
                rows.add(new Row(Ui.fit(font, (i + 1) + ".  " + m.choices().get(i), inner), Ui.WHITE, 1f, 2));
            }
            for (String clue : m.clues(now)) {
                for (String line : Ui.wrap(font, "- " + clue, inner, 2)) rows.add(new Row(line, Ui.CYAN, 1f, 2));
            }
            if (m.type().kind == GameType.Kind.NUMBER) {
                rows.add(new Row("Between " + m.low() + " and " + m.high(), Ui.CYAN, 1.5f, 4));
            }
            if (m.type().kind == GameType.Kind.BLITZ) {
                rows.add(new Row("Found " + m.foundCount() + " of " + m.categorySize(), Ui.CYAN, 1f, 3));
                int place = 1;
                for (GameManager.Score s : m.blitzLeaders(3)) {
                    rows.add(new Row(Ui.fit(font, place++ + ". " + s.who.display() + "  " + s.points, inner), Ui.WHITE, 1f, 2));
                }
            }
            if (!m.feedback().isEmpty()) rows.add(new Row(Ui.fit(font, m.feedback(), inner), Ui.GRAY, 1f, 3));
            String hint = m.hint(now);
            if (!hint.isEmpty()) rows.add(new Row(hint, Ui.GREEN, 1f, 3));
            rows.add(new Row(m.type().kind == GameType.Kind.CHOICE ? "Type 1-4 in chat - one guess!"
                    : "Type your answer in chat!", Ui.GREEN, 1f, 3));
            for (String guess : m.recent()) rows.add(new Row(Ui.fit(font, guess, inner), Ui.GRAY, 1f, 1));
            if (m.entrantsOnly()) {
                rows.add(new Row("Entrants only: " + RaffleManager.INSTANCE.entrantCount(), Ui.GRAY, 1f, 3));
            }
        }
        rows.add(new Row(Ui.fit(font, (m.isTest() ? "TEST  -  " : "") + "Prize: " + m.prize(), inner), Ui.GRAY, 1f, 0));
        return rows;
    }

    static int[] size(Font font) {
        int h = PAD + 18;
        for (Row r : rows(font, System.currentTimeMillis())) h += (int) Math.ceil(8 * r.scale()) + r.gap() + 2;
        return new int[]{W, h + PAD - 2};
    }

    static void panel(GuiGraphicsExtractor g, Font font, int x, int y, float scale) {
        GameManager m = GameManager.INSTANCE;
        long now = System.currentTimeMillis();
        int[] size = size(font);
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(scale, scale);
        Ui.rounded(g, 0, 0, size[0], size[1], Ui.BG);
        Ui.border(g, 0, 0, size[0], size[1], Ui.alpha(Ui.ACCENT, 140));
        Ui.flow(g, 3, 0, size[0] - 6, 2);
        Ui.text(g, font, m.type().label.toUpperCase(java.util.Locale.ROOT), PAD, PAD, Ui.ACCENT);
        if (m.phase() == GameManager.Phase.OPEN) {
            long secs = (m.remainingMs(now) + 999) / 1000;
            String time = RaffleConfig.formatDuration(secs);
            Ui.text(g, font, time, W - PAD - Ui.width(font, time), PAD, secs <= 5 ? Ui.RED : Ui.WHITE);
        }
        g.fill(PAD, PAD + 12, W - PAD, PAD + 13, 0x40FFFFFF);
        g.fill(PAD, PAD + 12, PAD + (int) ((W - PAD * 2) * m.timeLeft(now)), PAD + 13, Ui.ACCENT);

        int ty = PAD + 18;
        for (Row r : rows(font, now)) {
            Ui.big(g, font, r.text(), W / 2, ty, r.scale(), r.color());
            ty += (int) Math.ceil(8 * r.scale()) + r.gap() + 2;
        }
        g.pose().popMatrix();
    }

    private static void result(GuiGraphicsExtractor g, Font font) {
        GameManager m = GameManager.INSTANCE;
        long now = System.currentTimeMillis();
        double t = (now - m.phaseStart()) / 1000.0;
        RaffleManager.Entrant w = m.winner();
        float grow = RaffleConfig.animations ? (float) Math.min(1.0, t / 0.3) : 1f;

        g.pose().pushMatrix();
        float size = Math.min(RaffleConfig.hudScale, Math.min(g.guiWidth() / 264f, g.guiHeight() / 204f));
        float px = 132 * size + Math.max(0, g.guiWidth() - 264 * size) * RaffleConfig.stageX / 100f;
        float py = 102 * size + Math.max(0, g.guiHeight() - 204 * size) * RaffleConfig.stageY / 100f;
        g.pose().translate(px, py);
        g.pose().scale(size, size);
        Ui.rounded(g, -130, -100, 260, 200, Ui.BG);
        Ui.border(g, -130, -100, 260, 200, Ui.ACCENT);
        Ui.flow(g, -126, -100, 252, 2);
        Ui.centered(g, font, (m.isTest() ? "TEST  -  " : "") + m.type().label, 0, -90, Ui.GRAY);

        String title = w == null ? "TIME'S UP" : m.matchWin() ? "WINNER" : "ROUND " + m.round();
        Ui.big(g, font, title, 0, -74, 2f, Ui.ACCENT);
        if (w != null) {
            String name = Ui.fit(font, w.display(), 90);
            float scale = Math.min(2.6f, 240f / Math.max(1, Ui.width(font, name))) * (0.6f + 0.4f * grow);
            Ui.big(g, font, name, 0, -46, scale, Ui.WHITE);
            Ui.centered(g, font, w.handle(), 0, -18, Ui.GRAY);
        } else {
            Ui.centered(g, font, "Nobody got it", 0, -36, Ui.WHITE);
        }
        int y = 0;
        if (!m.answer().isEmpty()) {
            Ui.centered(g, font, Ui.fit(font, "Answer: " + m.answer(), 244), 0, y, Ui.CYAN);
            y += 13;
        }
        if (!m.feedback().isEmpty()) {
            Ui.centered(g, font, Ui.fit(font, m.feedback(), 244), 0, y, Ui.GRAY);
            y += 13;
        }
        if (w != null && m.winMs() > 0 && m.type().kind != GameType.Kind.BLITZ) {
            Ui.centered(g, font, String.format(java.util.Locale.ROOT, "after %.1f seconds", m.winMs() / 1000.0), 0, y, Ui.GRAY);
            y += 13;
        }
        if (m.roundsToWin() > 1) {
            StringBuilder sb = new StringBuilder();
            for (GameManager.Score s : m.leaders(3)) sb.append(sb.length() == 0 ? "" : "   ").append(s.who.display()).append(' ').append(s.points);
            if (sb.length() > 0) Ui.centered(g, font, Ui.fit(font, sb.toString(), 244), 0, y + 2, Ui.WHITE);
        }
        if (m.matchWin()) Ui.centered(g, font, Ui.fit(font, "Prize: " + m.prize(), 244), 0, 84, Ui.WHITE);
        if (w != null && m.matchWin() && RaffleConfig.confetti) Ui.confetti(g, t);
        g.pose().popMatrix();
    }
}
