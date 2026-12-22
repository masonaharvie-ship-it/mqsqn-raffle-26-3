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

public final class MqsqnRaffleClient implements ClientModInitializer {
    private static KeyMapping openKey;
    private static long lastTickSound;

    @Override
    public void onInitializeClient() {
        RaffleConfig.load();
        QuestionBank.overrideDir = RaffleConfig.FILE.resolveSibling("mqsqn-raffle").resolve("games");

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MqsqnRaffle.MOD_ID, "main"));
        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mqsqn-raffle.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_Z, category));

        LocalEntryServer.start();
        TikTokConnector.start();

        RaffleManager.INSTANCE.winnerListener = winner -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.hud.getChat().addClientSystemMessage(Component.literal((RaffleManager.INSTANCE.isTest() ? "[TEST] " : "") + "[Raffle] Winner: " + winner.display() + " (" + winner.handle() + ")  -  " + RaffleManager.INSTANCE.prize()));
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

        GameManager.INSTANCE.announcer = text -> Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.literal(text));
        GameManager.INSTANCE.winSound = () -> {
            if (RaffleConfig.sounds) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0f));
            }
        };

        ClientTickEvents.END_CLIENT_TICK.register(MqsqnRaffleClient::tick);

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MqsqnRaffle.MOD_ID, "raffle_hud"),
                RaffleHud::renderHudElement);
    }

    private static boolean stageWas;

    private static void tick(Minecraft mc) {
        while (openKey.consumeClick()) {
            if (mc.gui.screen() == null) mc.gui.setScreen(new RaffleScreen());
        }

        LocalEntryServer.EntryMessage msg;
        while ((msg = LocalEntryServer.INCOMING.poll()) != null) {
            ChatLog.add(msg.username(), msg.comment());
            RaffleManager.INSTANCE.offer(msg.username(), msg.nickname(), msg.comment());
            GameManager.INSTANCE.offer(msg.username(), msg.nickname(), msg.comment(), System.currentTimeMillis());
        }

        RaffleManager.INSTANCE.tick();
        GameManager.INSTANCE.tick(System.currentTimeMillis());

        boolean stage = RaffleStage.active();
        if (stage && !stageWas && mc.gui.screen() instanceof RaffleScreen) mc.gui.setScreen(null);
        stageWas = stage;
    }
}
