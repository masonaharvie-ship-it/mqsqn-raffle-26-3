package com.mqsqn.raffle.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Tiny drawing helpers. Colors are ARGB; alpha must be set or text/fills are invisible in 1.21.6+. */
final class Ui {
    static int BG = 0xF0141420;
    static int PANEL = 0xFF1E1E2E;
    static int PANEL_LIGHT = 0xFF2A2A3E;
    static int ACCENT = 0xFFFE2C55;
    static int CYAN = 0xFF25F4EE;
    static final int WHITE = 0xFFFFFFFF;
    static final int GRAY = 0xFFA0A0B8;
    static final int GREEN = 0xFF5CE08A;
    static final int YELLOW = 0xFFFFD34D;
    static final int RED = 0xFFFF6B6B;
    static final int FAINT = 0x88A0A0B8;

    private Ui() {}

    static final String[] THEMES = {"Violet", "Midnight", "Ocean", "Emerald", "Crimson", "Gold", "Halloween",
            "Christmas", "Winter", "Summer", "Spring", "Autumn", "Valentine", "Cyberpunk"};
    private static final int[][] COLORS = { // accent, second accent, background, panel, light panel
            {0x8B5CF6, 0xC084FC, 0x100E1C, 0x1A1729, 0x262139}, {0x6D28D9, 0x4C1D95, 0x08060F, 0x110D1F, 0x1B1530},
            {0x3B82F6, 0x22D3EE, 0x0A111E, 0x121C2E, 0x1B2940}, {0x10B981, 0x6EE7B7, 0x08130F, 0x0F201A, 0x182E26},
            {0xDC2626, 0xFB7185, 0x140809, 0x220F12, 0x321A1D}, {0xD4A017, 0xFDE68A, 0x12100A, 0x1F1B11, 0x2E2819},
            {0xF97316, 0x9333EA, 0x100A12, 0x1D1220, 0x2B1B2D}, {0xDC2626, 0x22C55E, 0x0A120D, 0x122017, 0x1C2F22},
            {0x7DD3FC, 0xE0F2FE, 0x0C131C, 0x152131, 0x203044}, {0xF59E0B, 0x06B6D4, 0x0C1418, 0x142229, 0x1F323B},
            {0xF472B6, 0x86EFAC, 0x131116, 0x201C25, 0x2E2835}, {0xEA580C, 0xCA8A04, 0x140E09, 0x221810, 0x322419},
            {0xEC4899, 0xF43F5E, 0x160A11, 0x25111D, 0x361B2B}, {0xFF2BD6, 0x00F0FF, 0x07070F, 0x10101F, 0x1A1A30}};

    private static final FontDescription SMOOTH =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("mqsqn-raffle", "ui"));

    /** Applies the chosen theme, custom hues and opacity. */
    static void apply() {
        int[] c = COLORS[Math.floorMod(RaffleConfig.theme, COLORS.length)];
        int alpha = RaffleConfig.opacity * 255 / 100;
        ACCENT = RaffleConfig.accentHue < 0 ? 0xFF000000 | c[0] : hue(RaffleConfig.accentHue);
        CYAN = RaffleConfig.accent2Hue < 0 ? 0xFF000000 | c[1] : hue(RaffleConfig.accent2Hue);
        BG = alpha(c[2], alpha);
        PANEL = nested(0xFF000000 | c[3]);
        PANEL_LIGHT = nested(0xFF000000 | c[4]);
    }

    /** Scales a background color's alpha by the opacity setting. Never use on text, icons or borders. */
    static int fade(int color) {
        return alpha(color, (color >>> 24) * RaffleConfig.opacity / 100);
    }

    /**
     * For surfaces drawn on top of the main panel. Stacked translucent layers add up, so these fade
     * faster than the panel: still solid at 100%, gone at 0%, and see-through in between.
     */
    static int nested(int color) {
        float o = RaffleConfig.opacity / 100f;
        return alpha(color, Math.round((color >>> 24) * o * o * o));
    }

    static List<String> wrap(Font font, String s, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : s.trim().split("\\s+")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (width(font, next) <= maxWidth || line.isEmpty()) {
                line = next;
            } else {
                lines.add(line);
                line = word;
            }
        }
        if (!line.isEmpty()) lines.add(line);
        if (lines.size() > maxLines) {
            lines = new ArrayList<>(lines.subList(0, maxLines));
            lines.set(maxLines - 1, lines.get(maxLines - 1) + "...");
        }
        lines.replaceAll(l -> fit(font, l, maxWidth));
        return lines;
    }

    /** Burst from the current origin, {@code t} seconds after it started. */
    static void confetti(GuiGraphicsExtractor g, double t) {
        int[] colors = {ACCENT, CYAN, YELLOW, GREEN, WHITE};
        for (int i = 0; i < 90; i++) {
            double angle = i * 2.399, v = 60 + (i * 37 % 110);
            int x = (int) (Math.cos(angle) * v * t);
            int y = (int) (Math.sin(angle) * v * t + 45 * t * t);
            if (Math.abs(x) > g.guiWidth() / 2 || y > g.guiHeight() / 2) continue;
            g.fill(x, y, x + 2 + i % 2, y + 3, colors[i % colors.length]);
        }
    }

    static int hue(int degrees) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB(degrees / 360f, 0.68f, 0.96f);
    }

    static Component styled(String s) {
        MutableComponent c = Component.literal(s);
        return RaffleConfig.smoothFont ? c.withStyle(Style.EMPTY.withFont(SMOOTH)) : c;
    }

    static Component icon(int index) {
        return Component.literal(String.valueOf((char) (0xE000 + index))).withStyle(Style.EMPTY.withFont(SMOOTH));
    }

    static int width(Font font, String s) { return font.width(styled(s)); }

    static int alpha(int color, int a) {
        return (color & 0xFFFFFF) | (Math.max(0, Math.min(255, a)) << 24);
    }

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int x = (a >>> shift) & 255, y = (b >>> shift) & 255;
            out |= (int) (x + (y - x) * t) << shift;
        }
        return out;
    }

    /** Smooth rounded rectangle, drawn at 4x resolution so the corners are not blocky. */
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        shape(g, x, y, w, h, color, true);
    }

    /** Hairline rounded border. */
    static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        shape(g, x, y, w, h, color, false);
    }

    private static void shape(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, boolean filled) {
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(0.25f, 0.25f);
        int W = w * 4, H = h * 4, R = Math.min(28, Math.min(W, H) / 2), before = R;
        for (int i = 0; i < R; i++) {
            double d = R - i - 0.5;
            int in = (int) Math.round(R - Math.sqrt(R * R - d * d));
            for (int row : new int[]{i, H - 1 - i}) {
                if (filled || i < 2) {
                    g.fill(in, row, W - in, row + 1, color);
                } else {
                    int edge = Math.max(in + 2, before);
                    g.fill(in, row, edge, row + 1, color);
                    g.fill(W - edge, row, W - in, row + 1, color);
                }
            }
            before = in;
        }
        if (filled) {
            g.fill(0, R, W, H - R, color);
        } else {
            g.fill(0, R, 2, H - R, color);
            g.fill(W - 2, R, W, H - R, color);
        }
        g.pose().popMatrix();
    }

    /** A thin line that flows between the two theme colors. */
    static void flow(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        double t = RaffleConfig.animations ? System.currentTimeMillis() / 700.0 : 0;
        for (int i = 0; i < w; i += 4) {
            float k = (float) (0.5 + 0.5 * Math.sin(i / 45.0 - t));
            g.fill(x + i, y, x + Math.min(w, i + 4), y + h, mix(ACCENT, CYAN, k));
        }
    }

    static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        g.text(font, styled(s), x, y, color, false);
    }

    static void centered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
        g.text(font, styled(s), cx - width(font, s) / 2, y, color, false);
    }

    static void big(GuiGraphicsExtractor g, Font font, String s, int cx, int y, float scale, int color) {
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) y);
        g.pose().scale(scale, scale);
        g.text(font, styled(s), -width(font, s) / 2, 0, color, false);
        g.pose().popMatrix();
    }

    static String fit(Font font, String s, int maxWidth) {
        if (width(font, s) <= maxWidth) return s;
        int end = s.length();
        while (end > 0 && width(font, s.substring(0, end) + "...") > maxWidth) end--;
        return s.substring(0, end) + "...";
    }
}
