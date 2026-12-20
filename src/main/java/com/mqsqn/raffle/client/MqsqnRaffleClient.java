package com.mqsqn.raffle.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mqsqn.raffle.MqsqnRaffle;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public final class MqsqnRaffleClient implements ClientModInitializer {
    private static KeyMapping openKey;
    private static long lastTickSound;

    @Override
    public void onInitializeClient() {
        RaffleConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MqsqnRaffle.MOD_ID, "main"));
        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mqsqn-raffle.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));

        LocalEntryServer.start();
        TikTokConnector.start();

        RaffleManager.INSTANCE.winnerListener = winner -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.hud.getChat().addMessage(Component.literal("[Raffle] Winner: " + winner.display() + " (" + winner.handle() + ")  -  " + RaffleManager.INSTANCE.prize()));
            if (RaffleConfig.sounds) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0f));
            }
        };
        RaffleManager.INSTANCE.eliminationListener = out -> {
            if (RaffleConfig.sounds) {
                float pitch = 0.7f + 0.9f * RaffleManager.INSTANCE.eliminationProgress();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch));
            }
        };

        RaffleManager.INSTANCE.tickListener = () -> {
            long now = System.currentTimeMillis();
            if (!RaffleConfig.sounds || now - lastTickSound < 70) return;
            lastTickSound = now;
            float pitch = 0.8f + 0.8f * RaffleManager.INSTANCE.spinProgress();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch));
        };

        ClientTickEvents.END_CLIENT_TICK.register(MqsqnRaffleClient::tick);

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MqsqnRaffle.MOD_ID, "raffle_hud"),
                RaffleHud::renderHudElement);
    }

    private static void tick(Minecraft mc) {
        while (openKey.consumeClick()) {
            if (mc.gui.screen() == null) mc.gui.setScreen(new RaffleScreen());
        }

        LocalEntryServer.EntryMessage msg;
        while ((msg = LocalEntryServer.INCOMING.poll()) != null) {
            RaffleManager.INSTANCE.offer(msg.username(), msg.nickname(), msg.comment());
        }

        RaffleManager.INSTANCE.tick();
    }
}
