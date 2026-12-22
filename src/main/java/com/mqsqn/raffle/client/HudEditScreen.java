package com.mqsqn.raffle.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag the HUD to move it, scroll (or use +/-) to scale it. ESC or Done saves. */
public final class HudEditScreen extends Screen {
    private final Screen parent;
    private boolean dragging;
    private double grabX, grabY;

    public HudEditScreen(Screen parent) {
        super(Component.literal("Edit HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int y = height - 28;
        int cx = width / 2;
        addRenderableWidget(new FlatButton("-", cx - 100, y, 20, 20, f -> scale(-0.1f)));
        addRenderableWidget(new FlatButton("+", cx - 16, y, 20, 20, f -> scale(0.1f)));
        addRenderableWidget(new FlatButton("Reset", cx + 8, y, 44, 20, f -> {
            RaffleConfig.hudX = 8;
            RaffleConfig.hudY = 8;
            RaffleConfig.hudScale = 1.0f;
        }));
        addRenderableWidget(new FlatButton("Done", cx + 56, y, 44, 20, f -> onClose()));
    }

    private void scale(float delta) {
        RaffleConfig.hudScale = Math.max(0.5f, Math.min(3.0f, Math.round((RaffleConfig.hudScale + delta) * 20f) / 20f));
        clampPosition();
    }

    private RaffleHud.Data data() {
        return RaffleManager.INSTANCE.hudActive() ? RaffleHud.live() : RaffleHud.demo();
    }

    private int[] hudSize() {
        return GameHud.hasPanel() ? GameHud.size(font) : RaffleHud.size(font, data());
    }

    private int hudW() { return (int) (hudSize()[0] * RaffleConfig.hudScale); }
    private int hudH() { return (int) (hudSize()[1] * RaffleConfig.hudScale); }

    private void clampPosition() {
        RaffleConfig.hudX = RaffleHud.clamp(RaffleConfig.hudX, width - hudW());
        RaffleConfig.hudY = RaffleHud.clamp(RaffleConfig.hudY, height - hudH());
    }

    @Override
    public void onClose() {
        RaffleConfig.save();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, Ui.fade(0x70000000));
        clampPosition();
        if (GameHud.hasPanel()) GameHud.panel(g, font, RaffleConfig.hudX, RaffleConfig.hudY, RaffleConfig.hudScale);
        else RaffleHud.render(g, font, data(), RaffleConfig.hudX, RaffleConfig.hudY, RaffleConfig.hudScale);
        Ui.outline(g, RaffleConfig.hudX - 1, RaffleConfig.hudY - 1, hudW() + 2, hudH() + 2, dragging ? Ui.CYAN : Ui.GRAY);

        Ui.centered(g, font, "Drag the box to move it  -  scroll or +/- to scale  -  ESC to save", width / 2, 10, Ui.WHITE);
        String pct = Math.round(RaffleConfig.hudScale * 100) + "%";
        Ui.centered(g, font, pct, width / 2 - 45, height - 22, Ui.WHITE);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && mx >= RaffleConfig.hudX && mx <= RaffleConfig.hudX + hudW()
                && my >= RaffleConfig.hudY && my <= RaffleConfig.hudY + hudH()) {
            dragging = true;
            grabX = mx - RaffleConfig.hudX;
            grabY = my - RaffleConfig.hudY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            RaffleConfig.hudX = (int) (event.x() - grabX);
            RaffleConfig.hudY = (int) (event.y() - grabY);
            clampPosition();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scale((float) Math.signum(scrollY) * 0.1f);
        return true;
    }
}
