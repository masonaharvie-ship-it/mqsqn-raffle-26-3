package com.mqsqn.raffle.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mqsqn.raffle.MqsqnRaffle;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Loopback-only listener (127.0.0.1) that the TikTok bridge script connects to.
 * Protocol: one JSON object per line, each carrying the shared bridge token.
 *   {"token":"..","type":"heartbeat","status":"CONNECTED @name"}
 *   {"token":"..","type":"comment","username":"someone","nickname":"Some One","comment":"enter"}
 */
public final class LocalEntryServer {
    public record EntryMessage(String username, String nickname, String comment) {}

    public static final ConcurrentLinkedQueue<EntryMessage> INCOMING = new ConcurrentLinkedQueue<>();
    public static volatile long lastHeartbeat = 0;
    public static volatile String bridgeStatus = "";
    public static volatile String listenerStatus = "STARTING";

    private static Thread serverThread;

    private LocalEntryServer() {}

    public static synchronized void start() {
        if (serverThread != null) return;
        final int port = RaffleConfig.bridgePort;
        serverThread = new Thread(() -> listen(port), "mqsqn-raffle-bridge");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private static void listen(int port) {
        try (ServerSocket server = new ServerSocket(port, 20, InetAddress.getByName("127.0.0.1"))) {
            listenerStatus = "LISTENING";
            MqsqnRaffle.LOGGER.info("TikTok bridge listener bound to loopback port {}", port);
            while (!Thread.currentThread().isInterrupted()) {
                Socket socket = server.accept();
                Thread t = new Thread(() -> handle(socket), "mqsqn-raffle-bridge-client");
                t.setDaemon(true);
                t.start();
            }
        } catch (IOException e) {
            listenerStatus = "PORT UNAVAILABLE";
            MqsqnRaffle.LOGGER.error("Could not start TikTok bridge listener on port {}", port, e);
        }
    }

    private static void handle(Socket socket) {
        try (socket; BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            socket.setSoTimeout(30_000);
            String line;
            while ((line = in.readLine()) != null) {
                if (line.length() > 8192) continue;
                try {
                    process(line);
                } catch (RuntimeException e) {
                    MqsqnRaffle.LOGGER.warn("Ignoring bad bridge message: {}", e.getMessage());
                }
            }
        } catch (IOException e) {
            // connection closed or timed out; the bridge reconnects on its own
        }
    }

    private static void process(String line) {
        JsonObject obj = JsonParser.parseString(line).getAsJsonObject();
        String token = str(obj, "token");
        if (!MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), RaffleConfig.bridgeToken.getBytes(StandardCharsets.UTF_8))) {
            return;
        }
        String type = str(obj, "type");
        if (type.equals("heartbeat")) {
            lastHeartbeat = System.currentTimeMillis();
            String status = str(obj, "status");
            bridgeStatus = status.length() > 90 ? status.substring(0, 90) : status;
        } else if (type.equals("comment")) {
            lastHeartbeat = System.currentTimeMillis();
            String user = str(obj, "username");
            String nickname = str(obj, "nickname");
            String comment = str(obj, "comment");
            if (!user.isBlank() && INCOMING.size() < 5000) {
                INCOMING.add(new EntryMessage(user, nickname, comment));
            }
        }
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
