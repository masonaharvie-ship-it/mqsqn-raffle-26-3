package com.mqsqn.raffle.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Tiny drawing helpers. Colors are ARGB; alpha must be set or text/fills are invisible in 1.21.6+. */
final class Ui {
    static final int BG = 0xF0141420;
    static final int PANEL = 0xFF1E1E2E;
    static final int PANEL_LIGHT = 0xFF2A2A3E;
    static final int ACCENT = 0xFFFE2C55;
    static final int CYAN = 0xFF25F4EE;
    static final int WHITE = 0xFFFFFFFF;
    static final int GRAY = 0xFFA0A0B8;
    static final int GREEN = 0xFF5CE08A;
    static final int YELLOW = 0xFFFFD34D;
    static final int RED = 0xFFFF6B6B;
    static final int FAINT = 0x88A0A0B8;

    private Ui() {}

    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
    }

    static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
        g.text(font, s, x, y, color, true);
    }

    static void centered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
        g.text(font, s, cx - font.width(s) / 2, y, color, true);
    }

    static String fit(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, maxWidth - font.width("...")) + "...";
    }
}
