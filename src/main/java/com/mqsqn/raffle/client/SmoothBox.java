package com.mqsqn.raffle.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Vanilla EditBox for typing, selection, copy and paste, but drawn entirely by us so the text stays
 * in the menu font while focused. The cursor and mouse clicks are measured with that same font.
 */
final class SmoothBox extends EditBox {
    private final Font font;
    private final String hint;
    private final int textDy;
    private int anchor, offset;
    private int color = Ui.WHITE;
    boolean masked;

    SmoothBox(Font font, int x, int y, int w, int h, int textDy, String hint) {
        super(font, x, y, w, h, Component.literal(hint));
        this.font = font;
        this.hint = hint;
        this.textDy = textDy;
        setBordered(false);
    }

    @Override
    public void setTextColor(int argb) {
        color = argb;
    }

    @Override
    public void setHighlightPos(int pos) {
        super.setHighlightPos(pos);
        anchor = Math.max(0, Math.min(pos, getValue().length()));
    }

    private String shown() {
        return masked && !isFocused() ? "*".repeat(getValue().length()) : getValue();
    }

    private int widthOf(String s, int from, int to) {
        return Ui.width(font, s.substring(from, to));
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        String v = shown();
        int cursor = Math.min(getCursorPosition(), v.length());
        int x = getX(), y = getY() + textDy, w = getWidth() - 2;

        // scroll sideways so the cursor stays visible
        if (!isFocused()) offset = 0;
        offset = Math.min(offset, cursor);
        while (offset < cursor && widthOf(v, offset, cursor) > w) offset++;
        int end = v.length();
        while (end > offset && widthOf(v, offset, end) > w) end--;

        if (v.isEmpty()) {
            Ui.text(g, font, Ui.fit(font, hint, w), x, y, Ui.FAINT);
        } else {
            if (isFocused() && anchor != cursor) {
                int a = Math.max(offset, Math.min(anchor, cursor));
                int b = Math.min(end, Math.max(anchor, cursor));
                if (b > a) {
                    g.fill(x + widthOf(v, offset, a), y - 1, x + widthOf(v, offset, b), y + 9, Ui.alpha(Ui.ACCENT, 140));
                }
            }
            Ui.text(g, font, v.substring(offset, end), x, y, color);
        }
        if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
            int cx = x + widthOf(v, offset, Math.min(cursor, end));
            g.fill(cx, y - 1, cx + 1, y + 9, Ui.WHITE);
        }
    }

    private int indexAt(double mouseX) {
        String v = shown();
        int from = Math.min(offset, v.length());
        double target = mouseX - getX();
        int i = from;
        while (i < v.length() && (widthOf(v, from, i) + widthOf(v, from, i + 1)) / 2.0 < target) i++;
        return i;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (doubleClick) {
            setCursorPosition(getValue().length());
            setHighlightPos(0);
        } else {
            moveCursorTo(indexAt(event.x()), false);
        }
    }

    @Override
    public void onDrag(MouseButtonEvent event, double dx, double dy) {
        moveCursorTo(indexAt(event.x()), true);
    }
}
