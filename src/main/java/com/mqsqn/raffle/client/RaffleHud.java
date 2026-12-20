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
    private static final int[] PALETTE = {0xFFFE2C55, 0xFF25F4EE, 0xFFFFD34D, 0xFF7C5CFF, 0xFF5CE08A, 0xFFFF8A3D};

    private RaffleHud() {}

    public static Data live() {
        RaffleManager m = RaffleManager.INSTANCE;
        String tag = m.mode().tag;
        switch (m.state()) {
            case RUNNING: {
                long secs = (m.remainingMs() + 999) / 1000;
                return new Data(m.prize(), m.keyword(), true, tag, m.entrantCount() + " entered", "",
                        "TIME LEFT", RaffleConfig.formatDuration(secs), Ui.WHITE, "", false);
            }
            case ELIMINATING: {
                RaffleManager.Entrant e = m.lastEliminated();
                return new Data(m.prize(), "", false, tag, m.remainingCount() + " left", "Last one standing wins...",
                        "ELIMINATED", e == null ? "Get ready..." : e.display(), e == null ? Ui.GRAY : Ui.RED,
                        e == null || e.sameName() ? "" : e.handle(), false);
            }
            case SPINNING: {
                RaffleManager.Entrant c = m.spinCurrent();
                return new Data(m.prize(), "", false, tag, m.wheelSize() + " on the wheel", "Spinning the wheel...",
                        "SPINNING", c == null ? "..." : c.display(), Ui.WHITE,
                        c == null || c.sameName() ? "" : c.handle(), true);
            }
            default: {
                RaffleManager.Entrant w = m.winner();
                if (w == null) {
                    return new Data(m.prize(), "", false, tag, m.entrantCount() + " entered", "Giveaway ended",
                            "WINNER", "No winner", Ui.GRAY, "", false);
                }
                return new Data(m.prize(), "", false, tag, m.entrantCount() + " entered", "We have a winner!",
                        "WINNER", w.display(), Ui.YELLOW, w.sameName() ? "" : w.handle(), m.wheelActive());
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
        int left = font.width("GIVEAWAY") + (d.tag().isEmpty() ? 0 : font.width("  -  " + d.tag()));
        return left + 12 + font.width(d.right());
    }

    private static int wheelExtra(Data d) { return d.wheel() ? WHEEL_R * 2 + PAD : 0; }

    /** Unscaled width and height in GUI pixels. */
    public static int[] size(Font font, Data d) {
        int instr = d.entering()
                ? font.width("Type ") + font.width(d.keyword()) + font.width(" to ENTER")
                : font.width(d.info());
        int big = font.width(bigText(font, d)) * 2;
        int sub = (int) Math.ceil(font.width(subText(font, d)) * SUB_SCALE);
        int content = Math.max(Math.max(150, big), Math.max(Math.max(headerWidth(font, d), font.width(prizeLine(font, d))),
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

    private static int colorAt(int dx, int dy, int n, double rot) {
        double tau = Math.PI * 2;
        double a = Math.atan2(dx + 0.5, -(dy + 0.5)); // clockwise from the top
        double phi = (((a - rot) % tau) + tau) % tau;
        int idx = Math.min(n - 1, (int) (phi / (tau / n)));
        return sliceColor(idx, n);
    }

    private static void drawWheel(GuiGraphicsExtractor g, int cx, int cy, int r, int n, double rot) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            int start = -half;
            int color = colorAt(-half, dy, n, rot);
            for (int dx = -half + 1; dx <= half; dx++) {
                int c = colorAt(dx, dy, n, rot);
                if (c != color) {
                    g.fill(cx + start, cy + dy, cx + dx, cy + dy + 1, color);
                    start = dx;
                    color = c;
                }
            }
            g.fill(cx + start, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
        Ui.rounded(g, cx - 4, cy - 4, 8, 8, 0xFF101018);
        for (int i = 0; i < 5; i++) { // pointer, pointing down at the top edge
            g.fill(cx - (4 - i), cy - r - 3 + i, cx + (4 - i) + 1, cy - r - 2 + i, Ui.WHITE);
        }
    }

    public static void render(GuiGraphicsExtractor g, Font font, Data d, int x, int y, float scale) {
        int[] size = size(font, d);
        int w = size[0], h = size[1];
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(scale, scale);

        Ui.rounded(g, 0, 0, w, h, 0xC0101018);
        g.fill(0, 1, ACCENT_W, h - 1, Ui.ACCENT);

        int tx = ACCENT_W + PAD;
        int ty = PAD;
        Ui.text(g, font, "GIVEAWAY", tx, ty, Ui.ACCENT);
        if (!d.tag().isEmpty()) {
            Ui.text(g, font, "  -  " + d.tag(), tx + font.width("GIVEAWAY"), ty, Ui.GRAY);
        }
        Ui.text(g, font, d.right(), w - PAD - wheelExtra(d) - font.width(d.right()), ty, Ui.GRAY);

        ty += 12;
        Ui.text(g, font, prizeLine(font, d), tx, ty, Ui.YELLOW);

        ty += 12;
        if (d.entering()) {
            int cx = tx;
            Ui.text(g, font, "Type ", cx, ty, Ui.WHITE);
            cx += font.width("Type ");
            Ui.text(g, font, d.keyword(), cx, ty, Ui.CYAN);
            cx += font.width(d.keyword());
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
        if (!RaffleConfig.showHud || !RaffleManager.INSTANCE.hudActive()) return;
        if (mc.gui.screen() instanceof HudEditScreen) return;
        Font font = mc.font;
        Data d = live();
        int[] size = size(font, d);
        float s = RaffleConfig.hudScale;
        int x = clamp(RaffleConfig.hudX, g.guiWidth() - (int) (size[0] * s));
        int y = clamp(RaffleConfig.hudY, g.guiHeight() - (int) (size[1] * s));
        render(g, font, d, x, y, s);
    }
}
