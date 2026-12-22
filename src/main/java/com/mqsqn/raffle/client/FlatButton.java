package com.mqsqn.raffle.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Flat rounded button that fades to the accent color on hover. */
final class FlatButton extends AbstractWidget {
    private final java.util.function.Consumer<FlatButton> action;
    private float hover;
    boolean selected;
    private long last = System.currentTimeMillis();

    FlatButton(String label, int x, int y, int w, int h, java.util.function.Consumer<FlatButton> action) {
        super(x, y, w, h, Component.literal(label));
        this.action = action;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Font font = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        float step = (now - last) / 140f;
        last = now;
        hover = active && isHovered() ? Math.min(1f, hover + step) : Math.max(0f, hover - step);
        int fill = Ui.mix(Ui.PANEL_LIGHT, Ui.nested(Ui.ACCENT), selected ? 0.55f + hover * 0.25f : hover * 0.6f);
        Ui.rounded(g, getX(), getY(), getWidth(), getHeight(), fill);
        // the border keeps buttons readable when backgrounds are transparent
        Ui.border(g, getX(), getY(), getWidth(), getHeight(),
                selected ? Ui.ACCENT : Ui.mix(0x22FFFFFF, Ui.ACCENT, hover));
        Ui.centered(g, font, Ui.fit(font, getMessage().getString(), getWidth() - 4), getX() + getWidth() / 2,
                getY() + (getHeight() - 8) / 2, active ? Ui.WHITE : Ui.FAINT);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        action.accept(this);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
