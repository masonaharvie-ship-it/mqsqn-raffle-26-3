package com.mqsqn.raffle.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** The big centre-of-screen show that plays once the countdown is over. */
final class RaffleStage {
    private static long startedAt;
    private static boolean showing;

    private RaffleStage() {}

    static boolean active() {
        RaffleManager m = RaffleManager.INSTANCE;
        RaffleManager.State st = m.state();
        boolean on = st == RaffleManager.State.SPINNING || st == RaffleManager.State.ELIMINATING
                || (st == RaffleManager.State.ENDED && m.winner() != null
                && System.currentTimeMillis() - m.endedAtMs() < RaffleConfig.winnerSeconds * 1000L);
        if (on && !showing) startedAt = System.currentTimeMillis();
        showing = on;
        return on;
    }

    static void render(GuiGraphicsExtractor g, Font font) {
        RaffleManager m = RaffleManager.INSTANCE;
        float in = RaffleConfig.animations ? Math.min(1f, (System.currentTimeMillis() - startedAt) / 450f) : 1f;
        float pop = 1f + 2.7f * (float) Math.pow(in - 1, 3) + 1.7f * (float) Math.pow(in - 1, 2); // small overshoot

        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.fade(Ui.alpha(0, (int) (130 * in))));
        g.pose().pushMatrix();
        float size = Math.min(RaffleConfig.hudScale, Math.min(g.guiWidth() / 264f, g.guiHeight() / 204f));
        float px = 132 * size + Math.max(0, g.guiWidth() - 264 * size) * RaffleConfig.stageX / 100f;
        float py = 102 * size + Math.max(0, g.guiHeight() - 204 * size) * RaffleConfig.stageY / 100f;
        g.pose().translate(px, py);
        g.pose().scale(pop * size, pop * size);
        Ui.rounded(g, -130, -100, 260, 200, Ui.BG);
        Ui.border(g, -130, -100, 260, 200, Ui.alpha(Ui.ACCENT, 180));
        Ui.flow(g, -126, -100, 252, 2);
        Ui.centered(g, font, (m.isTest() ? "TEST  -  " : "") + Ui.fit(font, m.prize(), 180), 0, -90, Ui.GRAY);

        if (m.state() == RaffleManager.State.SPINNING) {
            if (m.mode() == RaffleManager.Mode.SLOTS) reel(g, font, m);
            else if (m.mode() == RaffleManager.Mode.WHEEL) {
                RaffleHud.drawWheel(g, 0, -2, 62, m.wheelSize(), m.wheelRotation());
                RaffleHud.wheelNames(g, font, 0, -2, 62, m.wheelRotation());
                RaffleManager.Entrant c = m.spinCurrent();
                if (c != null) Ui.big(g, font, Ui.fit(font, c.display(), 150), 0, 70, 1.6f, Ui.WHITE);
            } else shuffle(g, font, m);
        } else if (m.state() == RaffleManager.State.ELIMINATING) {
            lastStanding(g, font, m);
        } else if (m.winner() != null) {
            winner(g, font, m);
        }
        g.pose().popMatrix();
    }

    private static void shuffle(GuiGraphicsExtractor g, Font font, RaffleManager m) {
        RaffleManager.Entrant c = m.spinCurrent();
        if (c == null) return;
        Ui.centered(g, font, "Picking from " + m.entrantCount(), 0, -50, Ui.CYAN);
        Ui.rounded(g, -115, -24, 230, 48, Ui.PANEL_LIGHT);
        Ui.big(g, font, Ui.fit(font, c.display(), 100), 0, -9, 2.2f, Ui.WHITE);
        g.fill(-100, 40, -100 + (int) (200 * m.spinProgress()), 43, Ui.ACCENT);
    }

    private static void reel(GuiGraphicsExtractor g, Font font, RaffleManager m) {
        Ui.big(g, font, "SLOT MACHINE", 0, -68, 1.5f, Ui.ACCENT);
        for (int k = 0; k < 3; k++) {
            int cx = (k - 1) * 82;
            double pos = m.reelPosition(k);
            int base = (int) Math.floor(pos);
            Ui.rounded(g, cx - 39, -44, 78, 96, Ui.PANEL_LIGHT);
            for (int i = -1; i <= 2; i++) {
                int y = (int) ((i - (pos - base - 0.5)) * 30);
                if (y < -38 || y > 40) continue;
                int a = Math.max(60, 255 - Math.abs(y) * 5);
                Ui.centered(g, font, Ui.fit(font, m.reelName(base + i).display(), 72), cx, y, Ui.alpha(Ui.WHITE, a));
            }
            Ui.border(g, cx - 39, -10, 78, 28, Ui.ACCENT);
        }
    }

    private static void lastStanding(GuiGraphicsExtractor g, Font font, RaffleManager m) {
        List<RaffleManager.Entrant> all = m.allEntrants();
        // with a big crowd only the people still in are listed
        if (all.size() > 24) all.removeIf(e -> !m.stillIn(e));
        Ui.centered(g, font, m.remainingCount() + " LEFT", 0, -76, Ui.CYAN);
        g.fill(-100, -66, 100, -64, Ui.PANEL_LIGHT);
        g.fill(-100, -66, -100 + (int) (200 * m.eliminationProgress()), -64, Ui.RED);
        for (int i = 0; i < Math.min(24, all.size()); i++) {
            RaffleManager.Entrant e = all.get(i);
            boolean alive = m.stillIn(e);
            int x = -122 + (i % 3) * 82, y = -62 + (i / 3) * 19;
            Ui.rounded(g, x, y, 80, 17, alive ? Ui.PANEL_LIGHT : Ui.nested(0x60501820));
            Ui.centered(g, font, Ui.fit(font, e.display(), 74), x + 40, y + 5, alive ? Ui.WHITE : 0x80FF6B6B);
        }
    }

    private static void winner(GuiGraphicsExtractor g, Font font, RaffleManager m) {
        double t = (System.currentTimeMillis() - m.endedAtMs()) / 1000.0;
        RaffleManager.Entrant w = m.winner();
        float grow = RaffleConfig.animations ? (float) Math.min(1.0, t / 0.4) : 1f;
        float pulse = RaffleConfig.animations ? (float) Math.sin(t * 4) * 0.08f : 0f;
        Ui.big(g, font, "WINNER", 0, -50, 2f, Ui.ACCENT);
        String name = Ui.fit(font, w.display(), 75);
        Ui.big(g, font, name, 0, -12, 3f * grow + pulse, Ui.WHITE);
        Ui.centered(g, font, w.handle(), 0, 30, Ui.GRAY);
        List<RaffleManager.Entrant> won = m.winners();
        if (won.size() > 1) {
            String names = "All winners: " + String.join(", ", won.stream().map(RaffleManager.Entrant::display).toList());
            int y = 46;
            for (String line : Ui.wrap(font, names, 244, 4)) {
                Ui.centered(g, font, line, 0, y, Ui.CYAN);
                y += 11;
            }
        }
        if (RaffleConfig.confetti) Ui.confetti(g, t);
    }
}
