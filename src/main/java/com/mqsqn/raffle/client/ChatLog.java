package com.mqsqn.raffle.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Every TikTok chat message of this game session. Only touched from the client thread. */
final class ChatLog {
    record Line(String time, String user, String text) {}

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    static final List<Line> LINES = new ArrayList<>();
    static int total;

    private ChatLog() {}

    static void add(String user, String text) {
        if (user == null || text == null) return;
        LINES.add(new Line(LocalTime.now().format(CLOCK), user, text.replaceAll("\\p{Cntrl}", " ")));
        if (LINES.size() > 1000) LINES.remove(0);
        total++;
    }

    static void clear() {
        LINES.clear();
        total = 0;
    }
}
