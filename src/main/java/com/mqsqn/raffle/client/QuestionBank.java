package com.mqsqn.raffle.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Loads '|' separated question files. A file in the override folder replaces the bundled one. */
final class QuestionBank {
    /** config/mqsqn-raffle/games, set at startup. */
    static Path overrideDir;

    private QuestionBank() {}

    static List<String[]> load(String name, int minFields) {
        if (overrideDir != null) {
            Path file = overrideDir.resolve(name + ".txt");
            if (Files.isRegularFile(file)) {
                try {
                    List<String[]> custom = parse(Files.readAllLines(file, StandardCharsets.UTF_8), minFields);
                    if (!custom.isEmpty()) return custom;
                } catch (IOException ignored) {
                    // unreadable or not UTF-8: fall back to the bundled questions
                }
            }
        }
        try (InputStream in = QuestionBank.class.getResourceAsStream("/assets/mqsqn-raffle/games/" + name + ".txt")) {
            if (in == null) return List.of();
            return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList(), minFields);
        } catch (IOException e) {
            return List.of();
        }
    }

    static List<String[]> parse(List<String> lines, int minFields) {
        List<String[]> out = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.replace("\uFEFF", "").trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\\|");
            boolean ok = f.length >= minFields;
            for (int i = 0; ok && i < f.length; i++) {
                f[i] = f[i].trim();
                ok = !f[i].isEmpty();
            }
            if (ok) out.add(f);
        }
        return out;
    }
}
