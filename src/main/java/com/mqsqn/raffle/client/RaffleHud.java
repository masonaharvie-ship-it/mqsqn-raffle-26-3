package com.mqsqn.raffle.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws the giveaway overlay. Position and scale come from RaffleConfig (edit them in HudEditScreen). */
public final class RaffleHud {
    /**
     * @param entering true while entries are open (draws "Type <keyword> to ENTER"), otherwise {@code info} is drawn
     * @param big      the large line: timer, eliminated name, spinning name or winner name
     * @param sub      small faint line under the big one (the person's @), may be empty
     * @param wheel    draw the spinning wheel on the right side of the panel
     */
    public record Data(String prize, String keyword, boolean entering, String tag, String right,
                       String info, String label, String big, int bigColor, String sub, boolean wheel) {}

    private static final int PAD = 6;
    private static final int ACCENT_W = 3;
    private static final float SUB_SCALE = 0.75f;
    private static final int WHEEL_R = 30;
    private static final int[] PALETTE = {0xFFFF4D6D, 0xFF4CC9F0, 0xFFFFC857, 0xFF8B6CFF, 0xFF4ADE9A, 0xFFFF8F5A};

    private RaffleHud() {}

    public static Data live() {
        RaffleManager m = RaffleManager.INSTANCE;
        String tag = m.mode().tag;
        switch (m.state()) {
            case RUNNING: {
                long secs = (m.remainingMs() + 999) / 1000;
                String latest = String.join(", ", m.visibleEntrants().stream().limit(3).map(RaffleManager.Entrant::display).toList());
                return new Data(m.prize(), m.keyword(), true, tag, m.entrantCount() + " entered", "",
                        "TIME LEFT", RaffleConfig.formatDuration(secs), Ui.WHITE, latest, false);
            }
            case ELIMINATING: {
                RaffleManager.Entrant e = m.lastEliminated();
                return new Data(m.prize(), "", false, tag, m.remainingCount() + " left", "Last one standing wins...",
                        "ELIMINATED", e == null ? "Get ready..." : e.display(), e == null ? Ui.GRAY : Ui.RED,
                        e == null || e.sameName() ? "" : e.handle(), false);
            }
            case SPINNING: {
                RaffleManager.Entrant c = m.spinCurrent();
                return new Data(m.prize(), "", false, tag, m.entrantCount() + " entered", "Drawing a winner...",
                        "DRAWING", c == null ? "..." : c.display(), Ui.WHITE,
                        c == null || c.sameName() ? "" : c.handle(), m.mode() == RaffleManager.Mode.WHEEL);
            }
            default: {
                RaffleManager.Entrant w = m.winner();
                if (w == null) {
                    return new Data(m.prize(), "", false, tag, m.entrantCount() + " entered", "Giveaway ended",
                            "WINNER", "No winner", Ui.GRAY, "", false);
                }
                return new Data(m.prize(), "", false, tag, m.entrantCount() + " entered", "We have a winner!",
                        "WINNER", w.display(), Ui.ACCENT, w.sameName() ? "" : w.handle(), m.wheelActive());
            }
        }
    }

    /** Sample data shown in the HUD editor when no giveaway is running. */
    public static Data demo() {
        return new Data(RaffleConfig.prize, RaffleConfig.keyword, true, RaffleConfig.mode.tag, "12 entered", "",
                "TIME LEFT", RaffleConfig.formatDuration(RaffleConfig.durationSeconds), Ui.WHITE, "", false);
    }

    private static String prizeLine(Font font, Data d) {
        return Ui.fit(font, "Prize: " + d.prize(), 220);
    }

    private static String bigText(Font font, Data d) { return Ui.fit(font, d.big(), 110); }

    private static String subText(Font font, Data d) { return d.sub().isEmpty() ? "" : Ui.fit(font, d.sub(), 180); }

    private static int headerWidth(Font font, Data d) {
        int left = Ui.width(font, "GIVEAWAY") + (d.tag().isEmpty() ? 0 : Ui.width(font, "  -  " + d.tag()));
        return left + 12 + Ui.width(font, d.right());
    }

    private static int wheelExtra(Data d) { return d.wheel() ? WHEEL_R * 2 + PAD : 0; }

    /** Unscaled width and height in GUI pixels. */
    public static int[] size(Font font, Data d) {
        int instr = d.entering()
                ? Ui.width(font, "Type ") + Ui.width(font, d.keyword()) + Ui.width(font, " to ENTER")
                : Ui.width(font, d.info());
        int big = Ui.width(font, bigText(font, d)) * 2;
        int sub = (int) Math.ceil(Ui.width(font, subText(font, d)) * SUB_SCALE);
        int content = Math.max(Math.max(150, big), Math.max(Math.max(headerWidth(font, d), Ui.width(font, prizeLine(font, d))),
                Math.max(instr, sub)));
        int w = content + PAD * 2 + ACCENT_W + wheelExtra(d);
        int h = PAD + 12 + 12 + 14 + 10 + 18 + (d.sub().isEmpty() ? 0 : 10) + PAD;
        return new int[]{w, h};
    }

    private static int sliceColor(int idx, int n) {
        int c = idx % PALETTE.length;
        if (idx == n - 1 && n > 1 && c == 0) return 0xFF4D9DFF; // avoid matching the first slice
        return PALETTE[c];
    }

    private static int darken(int c) {
        int r = ((c >> 16) & 255) * 82 / 100, g = ((c >> 8) & 255) * 82 / 100, b = (c & 255) * 82 / 100;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Color of one wheel pixel: hub, slice, divider or rim. */
    private static int colorAt(int dx, int dy, int r, int n, double rot) {
        double px = dx + 0.5, py = dy + 0.5;
        double d = Math.sqrt(px * px + py * py);
        if (d > r - 1.5) return 0xFF101018;                 // dark outer edge
        if (d > r - 4) return 0xFFF4F4FA;                   // white rim
        if (d < r * 0.14) return 0xFFF4F4FA;                // hub center
        if (d < r * 0.24) return 0xFF101018;                // hub ring
        double tau = Math.PI * 2, slice = tau / n;
        double a = Math.atan2(px, -py);                     // clockwise from the top
        double phi = (((a - rot) % tau) + tau) % tau;
        int idx = Math.min(n - 1, (int) (phi / slice));
        double into = phi - idx * slice;
        if (n > 1 && n <= 40 && Math.min(into, slice - into) * d < 0.9) return 0xFF101018;
        int c = sliceColor(idx, n);
        return d < r * 0.62 ? darken(c) : c;                // two-tone slices
    }

    /** Names along the slices of the big wheel. */
    static void wheelNames(GuiGraphicsExtractor g, Font font, int cx, int cy, int radius, double rot) {
        RaffleManager m = RaffleManager.INSTANCE;
        int n = m.wheelSize();
        if (n == 0 || n > 24) return; // too thin to read; the name under the pointer is shown below
        float scale = n > 12 ? 0.55f : 0.75f;
        for (int i = 0; i < n; i++) {
            g.pose().pushMatrix();
            g.pose().translate((float) cx, (float) cy);
            g.pose().rotate((float) (rot + (i + 0.5) * Math.PI * 2 / n - Math.PI / 2));
            g.pose().translate(radius * 0.3f, 0f);
            g.pose().scale(scale, scale);
            Ui.text(g, font, Ui.fit(font, m.reelName(i).display(), (int) (radius * 0.58f / scale)), 0, -4, 0xFF101018);
            g.pose().popMatrix();
        }
    }

    static void drawWheel(GuiGraphicsExtractor g, int cx, int cy, int radius, int n, double rot) {
        // drawn at double resolution and scaled down, so the edges look much smoother
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) cy);
        g.pose().scale(0.5f, 0.5f);
        int r = radius * 2;
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.sqrt(Math.max(0.0, (double) r * r - (dy + 0.5) * (dy + 0.5)));
            if (half == 0) continue;
            int start = -half;
            int color = colorAt(-half, dy, r, n, rot);
            for (int dx = -half + 1; dx < half; dx++) {
                int c = colorAt(dx, dy, r, n, rot);
                if (c != color) {
                    g.fill(start, dy, dx, dy + 1, color);
                    start = dx;
                    color = c;
                }
            }
            g.fill(start, dy, half, dy + 1, color);
        }
        for (int i = 0; i < 12; i++) { // pointer with a dark border
            g.fill(-(12 - i), -r - 7 + i, 12 - i, -r - 6 + i, 0xFF101018);
        }
        for (int i = 0; i < 8; i++) {
            g.fill(-(8 - i), -r - 5 + i, 8 - i, -r - 4 + i, Ui.WHITE);
        }
        g.pose().popMatrix();
    }

    public static void render(GuiGraphicsExtractor g, Font font, Data d, int x, int y, float scale) {
        int[] size = size(font, d);
        int w = size[0], h = size[1];
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(scale, scale);

        Ui.rounded(g, 0, 0, w, h, Ui.BG);
        Ui.flow(g, 3, 0, w - 6, 2);

        int tx = ACCENT_W + PAD;
        int ty = PAD;
        Ui.text(g, font, "GIVEAWAY", tx, ty, Ui.ACCENT);
        if (!d.tag().isEmpty()) {
            Ui.text(g, font, "  -  " + d.tag(), tx + Ui.width(font, "GIVEAWAY"), ty, Ui.GRAY);
        }
        Ui.text(g, font, d.right(), w - PAD - wheelExtra(d) - Ui.width(font, d.right()), ty, Ui.GRAY);

        ty += 12;
        Ui.text(g, font, prizeLine(font, d), tx, ty, Ui.YELLOW);

        ty += 12;
        if (d.entering()) {
            int cx = tx;
            Ui.text(g, font, "Type ", cx, ty, Ui.WHITE);
            cx += Ui.width(font, "Type ");
            Ui.text(g, font, d.keyword(), cx, ty, Ui.CYAN);
            cx += Ui.width(font, d.keyword());
            Ui.text(g, font, " to ENTER", cx, ty, Ui.WHITE);
        } else {
            Ui.text(g, font, d.info(), tx, ty, Ui.WHITE);
        }

        ty += 14;
        Ui.text(g, font, d.label(), tx, ty, Ui.GRAY);

        ty += 10;
        g.pose().pushMatrix();
        g.pose().translate((float) tx, (float) ty);
        g.pose().scale(2f, 2f);
        Ui.text(g, font, bigText(font, d), 0, 0, d.bigColor());
        g.pose().popMatrix();

        String sub = subText(font, d);
        if (!sub.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate((float) tx, (float) (ty + 19));
            g.pose().scale(SUB_SCALE, SUB_SCALE);
            Ui.text(g, font, sub, 0, 0, Ui.FAINT);
            g.pose().popMatrix();
        }

        if (d.wheel()) {
            RaffleManager m = RaffleManager.INSTANCE;
            int n = m.wheelSize();
            if (n > 0) drawWheel(g, w - PAD - WHEEL_R, h / 2, WHEEL_R, n, m.wheelRotation());
        }

        g.pose().popMatrix();
    }

    public static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, Math.max(0, max)));
    }

    /** Registered with Fabric's HUD API in MqsqnRaffleClient. */
    public static void renderHudElement(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        boolean game = GameManager.INSTANCE.visible(System.currentTimeMillis(), RaffleConfig.winnerSeconds);
        if (!RaffleConfig.showHud || (!game && !RaffleManager.INSTANCE.hudActive())) return;
        if (mc.gui.screen() instanceof HudEditScreen) return;
        Font font = mc.font;
        if (game) {
            GameHud.renderOverlay(g, font);
            return;
        }
        if (RaffleStage.active()) {
            RaffleStage.render(g, font);
            return;
        }
        Data d = live();
        int[] size = size(font, d);
        float s = RaffleConfig.hudScale;
        int x = clamp(RaffleConfig.hudX, g.guiWidth() - (int) (size[0] * s));
        int y = clamp(RaffleConfig.hudY, g.guiHeight() - (int) (size[1] * s));
        render(g, font, d, x, y, s);
    }
}
