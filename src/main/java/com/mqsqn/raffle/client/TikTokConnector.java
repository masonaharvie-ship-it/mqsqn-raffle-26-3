package com.mqsqn.raffle.client;

import com.mqsqn.raffle.MqsqnRaffle;
import io.github.jwdeveloper.tiktok.TikTokLive;
import io.github.jwdeveloper.tiktok.live.LiveClient;

/**
 * Built-in TikTok LIVE chat connection. Watches the @ typed in the menu, connects to that
 * account's live chat, and feeds every comment into the same queue the old bridge used.
 */
public final class TikTokConnector {
    public static volatile String status = "NO TIKTOK @ SET - type it in the menu";
    public static volatile boolean connected = false;

    private static Thread thread;
    private static volatile LiveClient client;
    private static String active = "";

    private TikTokConnector() {}

    public static synchronized void start() {
        if (thread != null) return;
        thread = new Thread(TikTokConnector::loop, "mqsqn-raffle-tiktok");
        thread.setDaemon(true);
        thread.start();
    }

    private static void loop() {
        long nextAttempt = 0;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                String wanted = RaffleConfig.tiktokUsername;
                if (!wanted.equals(active)) {
                    disconnect();
                    active = wanted;
                    nextAttempt = 0;
                    connected = false;
                    status = wanted.isEmpty() ? "NO TIKTOK @ SET - type it in the menu" : "CONNECTING @" + wanted;
                }
                if (!wanted.isEmpty() && !connected && System.currentTimeMillis() >= nextAttempt) {
                    connect(wanted);
                    nextAttempt = System.currentTimeMillis() + 10_000;
                }
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                MqsqnRaffle.LOGGER.warn("TikTok connector loop error: {}", t.toString());
            }
        }
    }

    private static void connect(String user) {
        disconnect();
        status = "CONNECTING @" + user;
        try {
            final String apiKey = RaffleConfig.tiktokApiKey;
            client = TikTokLive.newClient(user)
                    .configure(settings -> {
                        if (!apiKey.isEmpty()) settings.setApiKey(apiKey);
                    })
                    .onConnected((live, event) -> {
                        connected = true;
                        status = "CONNECTED @" + user;
                        MqsqnRaffle.LOGGER.info("Connected to TikTok LIVE of @{}", user);
                    })
                    .onDisconnected((live, event) -> {
                        connected = false;
                        status = "DISCONNECTED @" + user;
                    })
                    .onError((live, event) -> MqsqnRaffle.LOGGER.warn("TikTok error: {}", event.getException().toString()))
                    .onComment((live, event) -> onComment(
                            event.getUser().getName(), event.getUser().getProfileName(), event.getText()))
                    .buildAndConnect();
        } catch (Throwable t) {
            connected = false;
            String name = t.getClass().getSimpleName();
            status = name.contains("Offline") ? "@" + user + " IS NOT LIVE" : "ERROR: " + name;
            MqsqnRaffle.LOGGER.info("TikTok connect to @{} failed: {}", user, t.toString());
        }
    }

    private static void disconnect() {
        LiveClient c = client;
        client = null;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Throwable ignored) {
                // already closed
            }
        }
    }

    private static void onComment(String user, String nickname, String text) {
        if (user == null || user.isBlank() || text == null) return;
        if (LocalEntryServer.INCOMING.size() < 5000) {
            LocalEntryServer.INCOMING.add(new LocalEntryServer.EntryMessage(user, nickname == null ? "" : nickname, text));
        }
    }
}
