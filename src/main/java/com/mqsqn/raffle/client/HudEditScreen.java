package com.mqsqn.raffle.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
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
        addRenderableWidget(Button.builder(Component.literal("-"), b -> scale(-0.1f)).bounds(cx - 100, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> scale(0.1f)).bounds(cx - 16, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            RaffleConfig.hudX = 8;
            RaffleConfig.hudY = 8;
            RaffleConfig.hudScale = 1.0f;
        }).bounds(cx + 8, y, 44, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx + 56, y, 44, 20).build());
    }

    private void scale(float delta) {
        RaffleConfig.hudScale = Math.max(0.5f, Math.min(3.0f, Math.round((RaffleConfig.hudScale + delta) * 20f) / 20f));
        clampPosition();
    }

    private RaffleHud.Data data() {
        return RaffleManager.INSTANCE.hudActive() ? RaffleHud.live() : RaffleHud.demo();
    }

    private int hudW() { return (int) (RaffleHud.size(font, data())[0] * RaffleConfig.hudScale); }
    private int hudH() { return (int) (RaffleHud.size(font, data())[1] * RaffleConfig.hudScale); }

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
        g.fill(0, 0, width, height, 0x70000000);
        clampPosition();
        RaffleHud.render(g, font, data(), RaffleConfig.hudX, RaffleConfig.hudY, RaffleConfig.hudScale);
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
        if (event.button() == 0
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
