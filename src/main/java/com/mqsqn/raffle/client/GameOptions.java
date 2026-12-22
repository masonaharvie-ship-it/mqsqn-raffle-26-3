package com.mqsqn.raffle.client;

import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

/** Per-game and shared game settings, stored in the same properties file as everything else. */
public final class GameOptions {
    public static final int[] TIMES = {15, 20, 30, 45, 60, 90, 120};
    public static final int[] ROUNDS = {1, 2, 3, 5};
    public static final int[] COOLDOWNS = {0, 1, 2, 3, 5};

    public static final class Settings {
        public int time, rounds, cooldown, option;
    }

    private final Map<GameType, Settings> map = new EnumMap<>(GameType.class);
    public GameType selected = GameType.TRIVIA;
    public boolean entrantsOnly = false;
    public boolean repeatWinners = false;
    public String customQuestion = "";
    public String customAnswer = "";

    public GameOptions() {
        for (GameType t : GameType.values()) map.put(t, defaults(t));
    }

    private static Settings defaults(GameType t) {
        Settings s = new Settings();
        s.time = t.kind == GameType.Kind.NUMBER || t.kind == GameType.Kind.CLUES ? 45 : 30;
        s.rounds = 1;
        s.cooldown = t.kind == GameType.Kind.NUMBER ? 2 : 0;
        s.option = switch (t.kind) {
            case CLUES, MISSING, SCRAMBLE, NUMBER -> 1;
            default -> 0;
        };
        return s;
    }

    public Settings get(GameType t) { return map.get(t); }

    /** The value after {@code current}, wrapping around. */
    public static int next(int[] values, int current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) return values[(i + 1) % values.length];
        }
        return values[0];
    }

    public void load(Properties p) {
        for (GameType t : GameType.values()) {
            Settings s = defaults(t);
            String k = "game." + t.id() + ".";
            s.time = clamp(num(p, k + "time", s.time), 10, 300);
            s.rounds = clamp(num(p, k + "rounds", s.rounds), 1, 10);
            s.cooldown = clamp(num(p, k + "cooldown", s.cooldown), 0, 30);
            s.option = clamp(num(p, k + "option", s.option), 0, t.optionChoices().length - 1);
            map.put(t, s);
        }
        try {
            selected = GameType.valueOf(p.getProperty("game.selected", "TRIVIA"));
        } catch (IllegalArgumentException e) {
            selected = GameType.TRIVIA;
        }
        entrantsOnly = Boolean.parseBoolean(p.getProperty("game.entrants_only", "false"));
        repeatWinners = Boolean.parseBoolean(p.getProperty("game.repeat_winners", "false"));
        customQuestion = p.getProperty("game.custom.question", "");
        customAnswer = p.getProperty("game.custom.answer", "");
    }

    public void store(Properties p) {
        for (GameType t : GameType.values()) {
            Settings s = get(t);
            String k = "game." + t.id() + ".";
            p.setProperty(k + "time", String.valueOf(s.time));
            p.setProperty(k + "rounds", String.valueOf(s.rounds));
            p.setProperty(k + "cooldown", String.valueOf(s.cooldown));
            p.setProperty(k + "option", String.valueOf(s.option));
        }
        p.setProperty("game.selected", selected.name());
        p.setProperty("game.entrants_only", String.valueOf(entrantsOnly));
        p.setProperty("game.repeat_winners", String.valueOf(repeatWinners));
        p.setProperty("game.custom.question", customQuestion);
        p.setProperty("game.custom.answer", customAnswer);
    }

    private static int num(Properties p, String key, int fallback) {
        try {
            return Integer.parseInt(p.getProperty(key, String.valueOf(fallback)).trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
