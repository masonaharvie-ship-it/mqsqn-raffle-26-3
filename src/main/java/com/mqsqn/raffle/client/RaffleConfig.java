package com.mqsqn.raffle.client;

import com.mqsqn.raffle.MqsqnRaffle;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Properties;
import java.util.regex.Pattern;

/** All settings live here and are stored in config/mqsqn-raffle.properties (the bridge reads the same file). */
public final class RaffleConfig {
    public static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mqsqn-raffle.properties");
    private static final Pattern KEYWORD = Pattern.compile("[A-Za-z0-9._!?-]{1,24}");
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._]{1,24}");

    public static String keyword = "enter";
    public static String prize = "Mystery Prize";
    public static String tiktokUsername = "";
    public static String tiktokApiKey = "";
    public static int durationSeconds = 300;
    public static boolean showHud = true;
    public static boolean sounds = true;
    public static boolean autoPick = true;
    public static RaffleManager.Mode mode = RaffleManager.Mode.RANDOM;
    public static int hudX = 8;
    public static int hudY = 8;
    public static float hudScale = 1.0f;
    public static int bridgePort = 8765;
    public static String bridgeToken = "";

    public static int theme = 0;
    public static int opacity = 90;
    public static boolean animations = true;

    public static final String[] BACKDROPS = {"Dots", "Aurora", "Grid", "Plain"};
    public static int backdrop = 0;
    public static boolean blur = true;
    public static boolean confetti = true;

    public static boolean smoothFont = true;
    public static int stageX = 50;
    public static int stageY = 50;
    public static int winnerSeconds = 8;
    public static int accentHue = -1;
    public static int accent2Hue = -1;

    public static int winnerCount = 1;
    public static int animSeconds = 7;
    public static boolean duplicates = false;
    public static boolean repeatDraw = false;
    public static String selectedMode = "Raffle";

    public static final GameOptions games = new GameOptions();

    private RaffleConfig() {}

    public static boolean validKeyword(String s) { return s != null && KEYWORD.matcher(s).matches(); }
    public static boolean validUsername(String s) { return s != null && USERNAME.matcher(s).matches(); }

    /** Strips whitespace and a leading @. Returns "" if the result is not a legal TikTok handle. */
    public static String normalizeUsername(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.startsWith("@")) s = s.substring(1);
        return validUsername(s) ? s : "";
    }

    /** Accepts 90, 90s, 5m, 1h, 1m30s, 1:30, 1:02:03. Plain numbers are seconds. Returns -1 if invalid. */
    public static int parseDuration(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().toLowerCase();
        if (s.isEmpty()) return -1;
        long total;
        try {
            if (s.contains(":")) {
                String[] p = s.split(":");
                if (p.length < 2 || p.length > 3) return -1;
                total = 0;
                for (String part : p) total = total * 60 + Long.parseLong(part.trim());
            } else if (s.matches("\\d+")) {
                total = Long.parseLong(s);
            } else {
                java.util.regex.Matcher m = Pattern.compile("^(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?$").matcher(s);
                if (!m.matches()) return -1;
                total = (m.group(1) == null ? 0 : Long.parseLong(m.group(1))) * 3600
                      + (m.group(2) == null ? 0 : Long.parseLong(m.group(2))) * 60
                      + (m.group(3) == null ? 0 : Long.parseLong(m.group(3)));
            }
        } catch (NumberFormatException e) {
            return -1;
        }
        if (total < 5 || total > 86400) return -1;
        return (int) total;
    }

    public static String formatDuration(long totalSeconds) {
        long h = totalSeconds / 3600, m = (totalSeconds % 3600) / 60, s = totalSeconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    public static void load() {
        Properties p = new Properties();
        if (Files.exists(FILE)) {
            try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException | IllegalArgumentException e) {
                MqsqnRaffle.LOGGER.error("Could not read raffle settings at {}", FILE, e);
            }
        }
        String kw = p.getProperty("keyword", keyword);
        keyword = validKeyword(kw) ? kw : "enter";
        prize = p.getProperty("prize", prize);
        tiktokUsername = normalizeUsername(p.getProperty("tiktok.username", ""));
        tiktokApiKey = p.getProperty("tiktok.apikey", "").trim();
        int d = parseDuration(p.getProperty("duration.seconds", String.valueOf(durationSeconds)));
        durationSeconds = d < 0 ? 300 : d;
        showHud = Boolean.parseBoolean(p.getProperty("hud.visible", "true"));
        sounds = Boolean.parseBoolean(p.getProperty("sounds", "true"));
        autoPick = Boolean.parseBoolean(p.getProperty("auto.pick", "true"));
        mode = RaffleManager.Mode.fromName(p.getProperty("raffle.mode", "RANDOM"));
        hudX = parseInt(p.getProperty("hud.x"), hudX);
        hudY = parseInt(p.getProperty("hud.y"), hudY);
        try {
            hudScale = Math.max(0.5f, Math.min(3.0f, Float.parseFloat(p.getProperty("hud.scale", "1.0"))));
        } catch (NumberFormatException e) {
            hudScale = 1.0f;
        }
        theme = Math.floorMod(parseInt(p.getProperty("ui.theme"), 0), Ui.THEMES.length);
        opacity = Math.max(0, Math.min(100, parseInt(p.getProperty("ui.opacity"), 90)));
        animations = Boolean.parseBoolean(p.getProperty("ui.animations", "true"));
        backdrop = Math.floorMod(parseInt(p.getProperty("ui.backdrop"), 0), BACKDROPS.length);
        blur = Boolean.parseBoolean(p.getProperty("ui.blur", "true"));
        confetti = Boolean.parseBoolean(p.getProperty("ui.confetti", "true"));
        smoothFont = Boolean.parseBoolean(p.getProperty("ui.smoothfont", "true"));
        stageX = Math.max(0, Math.min(100, parseInt(p.getProperty("stage.x"), 50)));
        stageY = Math.max(0, Math.min(100, parseInt(p.getProperty("stage.y"), 50)));
        winnerSeconds = Math.max(3, Math.min(30, parseInt(p.getProperty("winner.seconds"), 8)));
        accentHue = Math.max(-1, Math.min(360, parseInt(p.getProperty("ui.hue"), -1)));
        accent2Hue = Math.max(-1, Math.min(360, parseInt(p.getProperty("ui.hue2"), -1)));
        winnerCount = Math.max(1, Math.min(10, parseInt(p.getProperty("draw.winners"), 1)));
        animSeconds = Math.max(3, Math.min(15, parseInt(p.getProperty("draw.animation"), 7)));
        duplicates = Boolean.parseBoolean(p.getProperty("draw.duplicates", "false"));
        repeatDraw = Boolean.parseBoolean(p.getProperty("draw.repeat", "false"));
        selectedMode = p.getProperty("modes.selected", "Raffle");
        games.load(p);
        Ui.apply();
        bridgePort = Math.max(1024, Math.min(65535, parseInt(p.getProperty("bridge.port"), 8765)));
        String t = p.getProperty("bridge.token", "");
        bridgeToken = t.matches("[a-fA-F0-9]{32}") ? t : randomToken();
        save();
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("keyword", keyword);
        p.setProperty("prize", prize);
        p.setProperty("tiktok.username", tiktokUsername);
        p.setProperty("tiktok.apikey", tiktokApiKey);
        p.setProperty("duration.seconds", String.valueOf(durationSeconds));
        p.setProperty("hud.visible", String.valueOf(showHud));
        p.setProperty("sounds", String.valueOf(sounds));
        p.setProperty("auto.pick", String.valueOf(autoPick));
        p.setProperty("raffle.mode", mode.name());
        p.setProperty("hud.x", String.valueOf(hudX));
        p.setProperty("hud.y", String.valueOf(hudY));
        p.setProperty("hud.scale", String.valueOf(hudScale));
        p.setProperty("ui.theme", String.valueOf(theme));
        p.setProperty("ui.opacity", String.valueOf(opacity));
        p.setProperty("ui.animations", String.valueOf(animations));
        p.setProperty("ui.backdrop", String.valueOf(backdrop));
        p.setProperty("ui.blur", String.valueOf(blur));
        p.setProperty("ui.confetti", String.valueOf(confetti));
        p.setProperty("ui.smoothfont", String.valueOf(smoothFont));
        p.setProperty("stage.x", String.valueOf(stageX));
        p.setProperty("stage.y", String.valueOf(stageY));
        p.setProperty("winner.seconds", String.valueOf(winnerSeconds));
        p.setProperty("ui.hue", String.valueOf(accentHue));
        p.setProperty("ui.hue2", String.valueOf(accent2Hue));
        p.setProperty("bridge.port", String.valueOf(bridgePort));
        p.setProperty("bridge.token", bridgeToken);
        p.setProperty("draw.winners", String.valueOf(winnerCount));
        p.setProperty("draw.animation", String.valueOf(animSeconds));
        p.setProperty("draw.duplicates", String.valueOf(duplicates));
        p.setProperty("draw.repeat", String.valueOf(repeatDraw));
        p.setProperty("modes.selected", selectedMode);
        games.store(p);
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                p.store(w, "MQSQN Raffle settings");
            }
        } catch (IOException e) {
            MqsqnRaffle.LOGGER.error("Could not save raffle settings at {}", FILE, e);
        }
    }

    private static int parseInt(String s, int fallback) {
        try { return s == null ? fallback : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private static String randomToken() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
