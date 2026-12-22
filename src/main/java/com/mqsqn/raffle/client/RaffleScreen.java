package com.mqsqn.raffle.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.ArrayList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Main menu: one panel, settings on the left, entrants and winner on the right. */
public final class RaffleScreen extends Screen {
    private static final int PW = 400;
    private static final int PH = 248;
    private static final int LIST_ROWS = 14;
    private static final int LIST_W = 156;

    private static final int GIVEAWAY = 0, MODES = 1, VISUALS = 2, CHAT = 3;

    private EditBox prizeBox, keywordBox, userBox, durBox;
    private long openedAt, switchedAt;
    private int tab, slideDir = 1;
    private EditBox searchBox;
    private String search = "";
    private int chatBack, chatRows;
    private FlatButton startBtn, drawBtn, hudBtn, editHudBtn, modeBtn;
    private FlatButton skipBtn, testBtn, stopBtn;
    private int category = -1;
    private static final int[] DURATIONS = {30, 60, 120, 300, 600, 900};
    private static final int[] WINNER_COUNTS = {1, 2, 3, 5, 10};
    private static final int[] ANIMATIONS = {3, 5, 7, 10, 15};
    private SmoothBox questionBox, answerBox;
    private int left, top, scroll;
    private final List<FlatButton> tabButtons = new ArrayList<>();
    private boolean keywordBad, durBad;
    private String notice = "";
    private long noticeUntil;

    public RaffleScreen() {
        super(Component.literal("MQSQN Raffle"));
    }

    @Override
    protected void init() {
        left = (width - PW) / 2;
        top = (height - PH) / 2 + 9;
        int x0 = left + 14;
        int fw = 200;
        if (openedAt == 0) openedAt = System.currentTimeMillis();
        Ui.apply();

        String[] tabs = {"GIVEAWAY", "MODES", "VISUALS", "LIVE CHAT"};
        tabButtons.clear();
        for (int i = 0; i < tabs.length; i++) {
            final int n = i;
            FlatButton tabButton = addRenderableWidget(new FlatButton(tabs[i], left + 34 + i * 84, top - 19, 80, 16, f -> switchTab(n)));
            tabButton.selected = tab == i;
            tabButtons.add(tabButton);
        }
        if (tab == MODES) {
            initModes();
            return;
        }
        if (tab == VISUALS) {
            initVisuals();
            return;
        }
        if (tab == CHAT) {
            searchBox = box(left + 14, top + 28, 190, 18, 5, 40, "Search name or message", search);
            searchBox.setResponder(v -> { search = v; chatBack = 0; });
            addRenderableWidget(new FlatButton("Clear chat", left + 316, top + 28, 70, 18, f -> { ChatLog.clear(); chatBack = 0; }));
            return;
        }

        prizeBox = box(x0, top + 27, fw, 27, 15, 60, "What are you giving away?", RaffleConfig.prize);
        prizeBox.setResponder(v -> RaffleConfig.prize = v.trim());

        keywordBox = box(x0, top + 57, fw, 27, 15, 24, "enter", RaffleConfig.keyword);
        keywordBox.setResponder(v -> {
            keywordBad = !RaffleConfig.validKeyword(v.trim());
            if (!keywordBad) RaffleConfig.keyword = v.trim();
            keywordBox.setTextColor(keywordBad ? Ui.RED : Ui.WHITE);
        });

        userBox = box(x0, top + 87, fw, 27, 15, 30, "@yourtiktok", RaffleConfig.tiktokUsername.isEmpty() ? "" : "@" + RaffleConfig.tiktokUsername);
        userBox.setResponder(v -> {
            String n = RaffleConfig.normalizeUsername(v);
            if (v.isBlank() || !n.isEmpty()) RaffleConfig.tiktokUsername = n;
            userBox.setTextColor(!v.isBlank() && n.isEmpty() ? Ui.RED : Ui.WHITE);
        });

        durBox = box(x0, top + 117, 86, 18, 5, 12, "5m", compactDuration(RaffleConfig.durationSeconds));
        durBox.setResponder(v -> {
            int s = RaffleConfig.parseDuration(v);
            durBad = s < 0;
            if (!durBad) RaffleConfig.durationSeconds = s;
            durBox.setTextColor(durBad ? Ui.RED : Ui.WHITE);
        });
        addRenderableWidget(new FlatButton("1m", x0 + 88, top + 117, 36, 18, b -> durBox.setValue("1m")));
        addRenderableWidget(new FlatButton("5m", x0 + 126, top + 117, 36, 18, b -> durBox.setValue("5m")));
        addRenderableWidget(new FlatButton("10m", x0 + 164, top + 117, 36, 18, b -> durBox.setValue("10m")));

        modeBtn = addRenderableWidget(new FlatButton("MODE", x0, top + 161, fw, 18, b -> {
            category = 0;
            switchTab(MODES);
        }));

        startBtn = addRenderableWidget(new FlatButton("START GIVEAWAY", x0, top + 182, 99, 20, b -> onStart()));
        drawBtn = addRenderableWidget(new FlatButton("DRAW WINNER", x0 + 101, top + 182, 99, 20, b -> onDraw()));
        hudBtn = addRenderableWidget(new FlatButton("HUD", x0, top + 204, 99, 18, b -> {
            RaffleConfig.showHud = !RaffleConfig.showHud;
            refresh();
        }));
        editHudBtn = addRenderableWidget(new FlatButton("MOVE / SCALE HUD", x0 + 101, top + 204, 99, 18, b -> {
            RaffleConfig.save();
            minecraft.gui.setScreen(new HudEditScreen(this));
        }));
        startBtn.selected = true;
        addRenderableWidget(new FlatButton("TEST", x0, top + 224, fw, 20, f -> onTest()));
        refresh();
    }

    private void initModes() {
        Modes.Info sel = Modes.selected();
        if (category < 0) category = sel.category();
        for (int i = 0; i < Modes.CATEGORIES.length; i++) {
            final int n = i;
            addRenderableWidget(new FlatButton(Modes.CATEGORIES[i], left + 14 + i * 50, top + 28, 46, 15, f -> {
                category = n;
                rebuildWidgets();
            })).selected = category == i;
        }
        int row = 0;
        for (Modes.Info info : Modes.ALL) {
            if (info.category() == category) addRenderableWidget(new ModeCard(info, left + 14, top + 46 + row++ * 34));
        }

        GameOptions o = RaffleConfig.games;
        int x = left + 218;
        questionBox = answerBox = null;
        row = 0;
        if (sel.draw() != null) {
            if (sel.draw() != RaffleManager.Mode.DRAW) {
                setting(row++, "Duration: " + compactDuration(RaffleConfig.durationSeconds),
                        () -> RaffleConfig.durationSeconds = GameOptions.next(DURATIONS, RaffleConfig.durationSeconds));
            }
            setting(row++, "Winners: " + RaffleConfig.winnerCount,
                    () -> RaffleConfig.winnerCount = GameOptions.next(WINNER_COUNTS, RaffleConfig.winnerCount));
            setting(row++, "Animation: " + RaffleConfig.animSeconds + "s",
                    () -> RaffleConfig.animSeconds = GameOptions.next(ANIMATIONS, RaffleConfig.animSeconds));
            if (sel.draw() != RaffleManager.Mode.DRAW && sel.draw() != RaffleManager.Mode.LAST_STANDING) {
                setting(row++, "Duplicate entries: " + (RaffleConfig.duplicates ? "up to " + RaffleManager.MAX_TICKETS : "off"),
                        () -> RaffleConfig.duplicates = !RaffleConfig.duplicates);
            }
            setting(row++, "Can win more than once: " + onOff(RaffleConfig.repeatDraw),
                    () -> RaffleConfig.repeatDraw = !RaffleConfig.repeatDraw);
            if (sel.draw() != RaffleManager.Mode.DRAW) {
                SmoothBox word = box(x, top + 148, 168, 26, 14, 24, "enter", RaffleConfig.keyword);
                word.setResponder(v -> { if (RaffleConfig.validKeyword(v.trim())) RaffleConfig.keyword = v.trim(); });
                questionBox = word;
            }
        } else {
            GameType t = sel.game();
            o.selected = t;
            GameOptions.Settings set = o.get(t);
            boolean custom = t.kind == GameType.Kind.CUSTOM;
            setting(row++, "Time: " + set.time + "s", () -> set.time = GameOptions.next(GameOptions.TIMES, set.time));
            if (!custom) setting(row++, "Rounds to win: " + set.rounds, () -> set.rounds = GameOptions.next(GameOptions.ROUNDS, set.rounds));
            setting(row++, "Guess cooldown: " + (set.cooldown == 0 ? "off" : set.cooldown + "s"),
                    () -> set.cooldown = GameOptions.next(GameOptions.COOLDOWNS, set.cooldown));
            if (t.optionLabel() != null) {
                setting(row++, t.optionLabel() + ": " + t.optionChoices()[set.option],
                        () -> set.option = (set.option + 1) % t.optionChoices().length);
            }
            setting(row++, o.entrantsOnly ? "Players: entrants only" : "Players: everyone", () -> o.entrantsOnly = !o.entrantsOnly);
            setting(row++, "Can win more than once: " + onOff(o.repeatWinners), () -> o.repeatWinners = !o.repeatWinners);
            if (custom) {
                questionBox = box(x, top + 130, 168, 26, 14, 90, "Type your question", o.customQuestion);
                questionBox.setResponder(v -> o.customQuestion = v);
                answerBox = box(x, top + 158, 168, 26, 14, 60, "answer; other answer", o.customAnswer);
                answerBox.masked = true; // the menu may be on stream
                answerBox.setResponder(v -> o.customAnswer = v);
            }
        }

        startBtn = addRenderableWidget(new FlatButton("START", x, top + 188, 168, 20, f -> {
            String problem = Modes.start(Modes.selected(), false);
            if (problem != null) notice(problem);
            else minecraft.gui.setScreen(null);
        }));
        startBtn.selected = true;
        stopBtn = addRenderableWidget(new FlatButton("Stop", x, top + 210, 83, 17, f -> { Modes.stop(); notice("Stopped."); }));
        addRenderableWidget(new FlatButton("Reset", x + 85, top + 210, 83, 17, f -> {
            Modes.reset();
            notice("Entrants and winners cleared.");
        }));
        boolean instant = sel.draw() == RaffleManager.Mode.DRAW;
        skipBtn = addRenderableWidget(new FlatButton("Skip / reveal", x, top + 229, 83, 16,
                f -> GameManager.INSTANCE.skip(System.currentTimeMillis())));
        testBtn = addRenderableWidget(new FlatButton("Test", x + 85, top + 229, 83, 16, f -> {
            String problem = Modes.start(Modes.selected(), true);
            if (problem != null) notice(problem);
            else minecraft.gui.setScreen(null);
        }));
        testBtn.visible = !instant;
        skipBtn.visible = sel.game() != null;
        refresh();
    }

    private void setting(int row, String label, Runnable change) {
        addRenderableWidget(new FlatButton(label, left + 218, top + 68 + row * 15, 168, 14, f -> {
            change.run();
            RaffleConfig.save();
            rebuildWidgets();
        }));
    }

    private final class ModeCard extends AbstractWidget {
        private final Modes.Info info;

        ModeCard(Modes.Info info, int x, int y) {
            super(x, y, 196, 31, Component.literal(info.name()));
            this.info = info;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            boolean chosen = info == Modes.selected(), live = info == Modes.running();
            Ui.rounded(g, getX(), getY(), getWidth(), getHeight(),
                    chosen ? Ui.mix(Ui.PANEL_LIGHT, Ui.nested(Ui.ACCENT), 0.45f) : Ui.PANEL_LIGHT);
            Ui.border(g, getX(), getY(), getWidth(), getHeight(),
                    live ? Ui.GREEN : chosen || isHovered() ? Ui.ACCENT : 0x22FFFFFF);
            Ui.text(g, font, Ui.fit(font, info.name(), live ? 140 : 182), getX() + 7, getY() + 6, Ui.WHITE);
            if (live) Ui.text(g, font, "Running", getX() + 189 - Ui.width(font, "Running"), getY() + 6, Ui.GREEN);
            g.pose().pushMatrix();
            g.pose().translate((float) (getX() + 7), (float) (getY() + 19));
            g.pose().scale(0.75f, 0.75f);
            Ui.text(g, font, Ui.fit(font, info.description(), 242), 0, 0, Ui.GRAY);
            g.pose().popMatrix();
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            Modes.select(info);
            rebuildWidgets();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    private void paintModes(GuiGraphicsExtractor g) {
        Modes.Info sel = Modes.selected();
        int x = left + 218;
        Ui.text(g, font, Ui.fit(font, sel.name(), 168), x, top + 30, Ui.ACCENT);
        int y = top + 42;
        for (String line : Ui.wrap(font, sel.game() != null ? sel.description()
                : sel.description() + " " + RaffleManager.INSTANCE.entrantCount() + " entered.", 168, 2)) {
            Ui.text(g, font, line, x, y, Ui.GRAY);
            y += 10;
        }
        if (questionBox != null && sel.draw() != null) card(g, x, top + 148, 168, 26, 2, "ENTRY WORD", questionBox);
        if (answerBox != null) {
            card(g, x, top + 130, 168, 26, 1, "QUESTION", questionBox);
            card(g, x, top + 158, 168, 26, 2, "CORRECT ANSWER", answerBox);
        }
        paintStatus(g, left + 14, top + 222);
    }

    private void initVisuals() {
        for (int i = 0; i < Ui.THEMES.length; i++) {
            final int n = i;
            addRenderableWidget(new FlatButton(Ui.THEMES[i], left + 14 + (i % 7) * 53, top + 39 + (i / 7) * 17, 51, 15, f -> {
                RaffleConfig.theme = n;
                RaffleConfig.accentHue = RaffleConfig.accent2Hue = -1;
                Ui.apply();
                rebuildWidgets();
            })).selected = RaffleConfig.theme == i;
        }
        slider(0, "Opacity", 0, 100, RaffleConfig.opacity, v -> RaffleConfig.opacity = v, v -> v + "%");
        slider(1, "HUD size", 50, 300, Math.round(RaffleConfig.hudScale * 100), v -> RaffleConfig.hudScale = v / 100f, v -> v + "%");
        slider(2, "Popup left / right", 0, 100, RaffleConfig.stageX, v -> RaffleConfig.stageX = v, v -> v + "%");
        slider(3, "Popup up / down", 0, 100, RaffleConfig.stageY, v -> RaffleConfig.stageY = v, v -> v + "%");
        slider(4, "Winner on screen", 3, 30, RaffleConfig.winnerSeconds, v -> RaffleConfig.winnerSeconds = v, v -> v + "s");
        slider(5, "Accent color", -1, 360, RaffleConfig.accentHue, v -> RaffleConfig.accentHue = v, v -> v < 0 ? "theme" : v + "");
        slider(6, "Second color", -1, 360, RaffleConfig.accent2Hue, v -> RaffleConfig.accent2Hue = v, v -> v < 0 ? "theme" : v + "");
        option(0, "Font: " + (RaffleConfig.smoothFont ? "Smooth" : "Minecraft"), () -> RaffleConfig.smoothFont = !RaffleConfig.smoothFont);
        option(1, "Motion: " + onOff(RaffleConfig.animations), () -> RaffleConfig.animations = !RaffleConfig.animations);
        option(2, "Background: " + RaffleConfig.BACKDROPS[RaffleConfig.backdrop], () -> RaffleConfig.backdrop = (RaffleConfig.backdrop + 1) % RaffleConfig.BACKDROPS.length);
        option(3, "Motion blur: " + onOff(RaffleConfig.blur), () -> RaffleConfig.blur = !RaffleConfig.blur);
        option(4, "Confetti: " + onOff(RaffleConfig.confetti), () -> RaffleConfig.confetti = !RaffleConfig.confetti);
        option(5, "Sounds: " + onOff(RaffleConfig.sounds), () -> RaffleConfig.sounds = !RaffleConfig.sounds);
        addRenderableWidget(new FlatButton("Drag corner HUD", left + 204, top + 76 + 6 * 19, 182, 17, f -> {
            RaffleConfig.save();
            minecraft.gui.setScreen(new HudEditScreen(this));
        }));
    }

    private void option(int row, String label, Runnable change) {
        addRenderableWidget(new FlatButton(label, left + 204, top + 76 + row * 19, 182, 17, f -> {
            change.run();
            rebuildWidgets();
        }));
    }

    private void slider(int row, String label, int min, int max, int value,
                        java.util.function.IntConsumer set, java.util.function.IntFunction<String> show) {
        addRenderableWidget(new Slider(left + 14, top + 76 + row * 19, label, min, max, value, set, show));
    }

    private final class Slider extends AbstractWidget {
        private final String label;
        private final int min, max;
        private final java.util.function.IntConsumer set;
        private final java.util.function.IntFunction<String> show;
        private int value;

        Slider(int x, int y, String label, int min, int max, int value,
               java.util.function.IntConsumer set, java.util.function.IntFunction<String> show) {
            super(x, y, 182, 17, Component.literal(label));
            this.label = label;
            this.min = min;
            this.max = max;
            this.value = value;
            this.set = set;
            this.show = show;
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            Ui.rounded(g, getX(), getY(), getWidth(), getHeight(), Ui.PANEL_LIGHT);
            int fill = (int) ((getWidth() - 8) * (value - min) / (float) (max - min));
            Ui.rounded(g, getX() + 4, getY() + 13, getWidth() - 8, 2, 0x40FFFFFF);
            Ui.rounded(g, getX() + 4, getY() + 13, fill, 2, Ui.ACCENT);
            Ui.rounded(g, getX() + 1 + fill, getY() + 11, 6, 6, Ui.WHITE);
            Ui.text(g, font, label, getX() + 6, getY() + 2, Ui.WHITE);
            String shown = show.apply(value);
            Ui.text(g, font, shown, getX() + getWidth() - 6 - Ui.width(font, shown), getY() + 2, Ui.GRAY);
        }

        private void pick(double mouseX) {
            double k = Math.max(0, Math.min(1, (mouseX - getX() - 4) / (getWidth() - 8)));
            value = min + (int) Math.round(k * (max - min));
            set.accept(value);
            Ui.apply();
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) { pick(event.x()); }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) { pick(event.x()); }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    private void paintChat(GuiGraphicsExtractor g) {
        int x = left + 14, y = top + 52, w = PW - 28, h = 188;
        Ui.text(g, font, ChatLog.total + " messages", left + 214, top + 33, Ui.GRAY);
        Ui.rounded(g, x, y, w, h, Ui.PANEL);
        String q = search.trim().toLowerCase(java.util.Locale.ROOT);
        // long messages wrap onto extra rows so nothing is cut off
        List<String[]> rows = new ArrayList<>();
        for (ChatLog.Line line : ChatLog.LINES) {
            if (!q.isEmpty() && !(line.user() + " " + line.text()).toLowerCase(java.util.Locale.ROOT).contains(q)) continue;
            String name = Ui.fit(font, "@" + line.user(), 100);
            int room = w - 62 - Ui.width(font, name);
            String rest = line.text();
            boolean first = true;
            do {
                int end = rest.length();
                while (end > 1 && Ui.width(font, rest.substring(0, end)) > room) end--;
                rows.add(new String[]{first ? line.time() : "", first ? name : "", rest.substring(0, end), String.valueOf(62 + Ui.width(font, name))});
                rest = rest.substring(end);
                first = false;
            } while (!rest.isEmpty());
        }
        int visible = 16;
        if (chatBack > 0) chatBack += Math.max(0, rows.size() - chatRows); // stay put while reading back
        chatRows = rows.size();
        chatBack = Math.max(0, Math.min(chatBack, rows.size() - visible));
        int from = Math.max(0, rows.size() - visible - chatBack);
        for (int i = 0; i < visible && from + i < rows.size(); i++) {
            String[] row = rows.get(from + i);
            int ry = y + 5 + i * 11;
            Ui.text(g, font, row[0], x + 6, ry, Ui.FAINT);
            Ui.text(g, font, row[1], x + 50, ry, Ui.CYAN);
            Ui.text(g, font, row[2], x + Integer.parseInt(row[3]) - 6, ry, Ui.WHITE);
        }
        if (rows.isEmpty()) {
            Ui.centered(g, font, q.isEmpty() ? "Waiting for TikTok chat..." : "No matches", left + PW / 2, y + h / 2 - 4, Ui.GRAY);
        }
    }

    private static String onOff(boolean b) { return b ? "on" : "off"; }

    private void cycle(String label, int dx, int dy, int w, Runnable change) {
        addRenderableWidget(new FlatButton(label, left + dx, top + dy, w, dy < 22 ? 16 : 20, f -> {
            change.run();
            Ui.apply();
            rebuildWidgets();
        }));
    }

    private void switchTab(int next) {
        if (next == tab) return;
        slideDir = next > tab ? 1 : -1;
        tab = next;
        switchedAt = System.currentTimeMillis();
        rebuildWidgets();
    }

    private void onTest() {
        if (RaffleManager.INSTANCE.busy()) { notice("Cancel the current giveaway first."); return; }
        if (GameManager.INSTANCE.busy()) { notice("Stop the chat game first."); return; }
        GameManager.INSTANCE.stop();
        RaffleConfig.showHud = true;
        RaffleConfig.save();
        RaffleManager.INSTANCE.startTest(RaffleConfig.prize, RaffleConfig.keyword, RaffleConfig.mode);
        minecraft.gui.setScreen(null);
    }

    /** A text box inside a card at x, y. Text starts after the icon and {@code textDy} down. */
    private SmoothBox box(int x, int y, int w, int h, int textDy, int maxLen, String hint, String value) {
        int inset = tab == CHAT ? 8 : 28;
        SmoothBox b = new SmoothBox(font, x + inset, y, w - inset - 6, h, textDy, hint);
        b.setMaxLength(maxLen);
        b.setValue(value);
        return addRenderableWidget(b);
    }

    private static String compactDuration(int s) {
        if (s % 3600 == 0) return (s / 3600) + "h";
        if (s % 60 == 0) return (s / 60) + "m";
        return s + "s";
    }

    private void notice(String msg) {
        notice = msg;
        noticeUntil = System.currentTimeMillis() + 4000;
    }

    private void onStart() {
        RaffleManager m = RaffleManager.INSTANCE;
        if (m.busy()) {
            m.cancel();
            notice("Giveaway cancelled.");
            return;
        }
        if (GameManager.INSTANCE.busy()) { notice("Stop the chat game first."); return; }
        if (keywordBad || !RaffleConfig.validKeyword(RaffleConfig.keyword)) { notice("Entry word: letters/numbers only, up to 24."); return; }
        if (durBad) { notice("Duration: use 5m, 90s or 1:30."); return; }
        if (RaffleConfig.prize.isBlank()) { notice("Type a prize first."); return; }
        RaffleConfig.save();
        GameManager.INSTANCE.stop();
        m.start(RaffleConfig.durationSeconds * 1000L, RaffleConfig.prize, RaffleConfig.keyword, RaffleConfig.mode);
        scroll = 0;
        notice("Giveaway started.");
    }

    private void onDraw() {
        RaffleManager m = RaffleManager.INSTANCE;
        if (GameManager.INSTANCE.busy()) { notice("Stop the chat game first."); return; }
        GameManager.INSTANCE.stop();
        if (m.state() == RaffleManager.State.RUNNING) {
            m.end(true);
        } else if (m.state() == RaffleManager.State.ENDED && !m.reroll()) {
            notice("No more entrants to draw.");
        }
        scroll = 0;
    }

    private void refresh() {
        if (tab == MODES && stopBtn != null) {
            Modes.Info live = Modes.running();
            GameManager.Phase phase = GameManager.INSTANCE.phase();
            startBtn.setMessage(Component.literal(live == null ? "START" : live == Modes.selected() ? "RUNNING" : "START (stop current first)"));
            startBtn.active = live != Modes.selected();
            stopBtn.active = live != null || GameManager.INSTANCE.visible(System.currentTimeMillis(), RaffleConfig.winnerSeconds)
                    || RaffleManager.INSTANCE.hudActive();
            skipBtn.active = phase == GameManager.Phase.COUNTDOWN || phase == GameManager.Phase.OPEN;
            testBtn.active = live == null;
        }
        if (tab != GIVEAWAY) return;
        RaffleManager m = RaffleManager.INSTANCE;
        RaffleManager.State st = m.state();
        RaffleManager.Mode cm = RaffleConfig.mode;
        startBtn.setMessage(Component.literal(m.busy() ? "CANCEL" : "START GIVEAWAY"));
        drawBtn.active = st == RaffleManager.State.RUNNING || (st == RaffleManager.State.ENDED && !m.busy());
        String drawLabel;
        if (st == RaffleManager.State.RUNNING) {
            drawLabel = cm == RaffleManager.Mode.LAST_STANDING ? "END & ELIMINATE"
                    : (cm == RaffleManager.Mode.WHEEL || cm == RaffleManager.Mode.SLOTS) ? "END & SPIN" : "END & DRAW";
        } else if (st == RaffleManager.State.ENDED && m.winner() != null) {
            drawLabel = (cm == RaffleManager.Mode.WHEEL || cm == RaffleManager.Mode.SLOTS) ? "SPIN AGAIN" : "REROLL";
        } else {
            drawLabel = cm == RaffleManager.Mode.LAST_STANDING ? "ELIMINATE"
                    : (cm == RaffleManager.Mode.WHEEL || cm == RaffleManager.Mode.SLOTS) ? "SPIN" : "DRAW WINNER";
        }
        drawBtn.setMessage(Component.literal(drawLabel));
        modeBtn.setMessage(Component.literal("MODE: " + RaffleConfig.mode.label));
        modeBtn.active = !m.busy();
        hudBtn.setMessage(Component.literal(RaffleConfig.showHud ? "HUD: ON" : "HUD: OFF"));
    }

    @Override
    public void tick() {
        refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        RaffleConfig.save();
    }

    // The default background would draw over our panel, so everything is painted in render() instead.
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        paintBackdrop(g);
        float in = RaffleConfig.animations ? Math.min(1f, (System.currentTimeMillis() - openedAt) / 350f) : 1f;
        float ease = 1f - (1f - in) * (1f - in) * (1f - in);
        g.pose().pushMatrix();
        g.pose().translate(0f, (1f - ease) * 40f);
        Ui.rounded(g, left, top, PW, PH, Ui.BG);
        Ui.border(g, left, top, PW, PH, Ui.alpha(Ui.ACCENT, 140));
        Ui.flow(g, left, top + 22, PW, 2);
        g.text(font, Ui.icon(0), left + 11, top + 7, Ui.ACCENT, false);
        Ui.text(g, font, "MQSQN", left + 23, top + 8, Ui.WHITE);
        Ui.text(g, font, "RAFFLE", left + 27 + Ui.width(font, "MQSQN"), top + 8, Ui.ACCENT);

        RaffleManager m = RaffleManager.INSTANCE;
        String state = switch (m.state()) {
            case IDLE -> "READY";
            case RUNNING -> "LIVE " + RaffleConfig.formatDuration((m.remainingMs() + 999) / 1000);
            case ELIMINATING -> "ELIMINATING";
            case SPINNING -> "SPINNING";
            case ENDED -> "ENDED";
        };
        Modes.Info live = Modes.running();
        if (GameManager.INSTANCE.busy() && live != null) state = Ui.fit(font, live.name(), 150);
        Ui.text(g, font, state, left + PW - 8 - Ui.width(font, state), top + 8, m.state() == RaffleManager.State.ENDED ? Ui.GRAY : Ui.GREEN);

        // page slide when switching tabs, with trailing streaks as motion blur
        float t = RaffleConfig.animations ? Math.min(1f, (System.currentTimeMillis() - switchedAt) / 260f) : 1f;
        float off = (1f - t) * (1f - t) * (1f - t) * 90f * slideDir;
        if (RaffleConfig.blur && t < 1f) {
            for (int i = 1; i <= 4; i++) {
                int sx = (int) (off * (1f + i * 0.25f));
                Ui.rounded(g, left + 14 + Math.max(0, sx), top + 30, PW - 28 - Math.abs(sx), PH - 38, Ui.fade(Ui.alpha(Ui.ACCENT, (int) ((1f - t) * 30))));
            }
        }
        g.pose().pushMatrix();
        g.pose().translate(off, 0f);
        if (tab == GIVEAWAY) {
            int x0 = left + 14;
            card(g, x0, top + 27, 200, 27, 1, "PRIZE", prizeBox);
            card(g, x0, top + 57, 200, 27, 2, "ENTRY WORD  (viewers type this)", keywordBox);
            card(g, x0, top + 87, 200, 27, 3, "TIKTOK ACCOUNT", userBox);
            card(g, x0, top + 117, 86, 18, 4, "", durBox);
            paintStatus(g, x0, top + 139);
            paintRight(g);
        } else if (tab == MODES) {
            paintModes(g);
        } else if (tab == VISUALS) {
            Ui.text(g, font, "THEME", left + 14, top + 28, Ui.GRAY);
        } else {
            paintChat(g);
            field(g, left + 14, top + 28, 190, searchBox);
        }
        tabButtons.forEach(b -> b.visible = false); // the top tabs must not slide with the page
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.pose().popMatrix();
        tabButtons.forEach(b -> {
            b.visible = true;
            b.extractRenderState(g, mouseX, mouseY, delta);
        });
        g.pose().popMatrix();
    }

    private void card(GuiGraphicsExtractor g, int x, int y, int w, int h, int icon, String label, EditBox box) {
        Ui.rounded(g, x, y, w, h, Ui.PANEL_LIGHT);
        Ui.border(g, x, y, w, h, box.isFocused() ? Ui.ACCENT : 0x22FFFFFF);
        g.text(font, Ui.icon(icon), x + 8, y + (h - 8) / 2, Ui.ACCENT, false);
        if (!label.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate((float) (x + 28), (float) (y + 5));
            g.pose().scale(0.75f, 0.75f);
            Ui.text(g, font, label, 0, 0, Ui.GRAY);
            g.pose().popMatrix();
        }
    }

    private void field(GuiGraphicsExtractor g, int x, int y, int w, EditBox box) {
        if (box == null) return;
        Ui.rounded(g, x, y, w, 18, Ui.PANEL_LIGHT);
        Ui.border(g, x, y, w, 18, box.isFocused() ? Ui.ACCENT : 0x22FFFFFF);
    }

    /** Soft color wash with slowly rising, twinkling dots. */
    private void paintBackdrop(GuiGraphicsExtractor g) {
        // the dim behind the menu fades faster than the panel so the world stays visible
        g.fillGradient(0, 0, width, height, Ui.nested(0xB0050508), Ui.nested(Ui.alpha(Ui.ACCENT, 90)));
        if (!RaffleConfig.animations || RaffleConfig.backdrop == 3) return;
        if (RaffleConfig.backdrop == 1) { // aurora: slow drifting bands of color
            double a = System.currentTimeMillis() / 1500.0;
            for (int x = 0; x < width; x += 4) {
                int h = (int) (height * (0.3 + 0.12 * Math.sin(x / 70.0 + a) + 0.08 * Math.sin(x / 31.0 - a * 1.7)));
                g.fillGradient(x, 0, x + 4, h, Ui.fade(Ui.alpha(Ui.mix(Ui.ACCENT, Ui.CYAN, (float) (0.5 + 0.5 * Math.sin(x / 90.0 - a))), 110)), 0);
            }
            return;
        }
        if (RaffleConfig.backdrop == 2) { // scrolling grid
            int shift = (int) (System.currentTimeMillis() / 60 % 24);
            for (int x = shift; x < width; x += 24) g.fill(x, 0, x + 1, height, Ui.fade(Ui.alpha(Ui.ACCENT, 45)));
            for (int y = shift; y < height; y += 24) g.fill(0, y, width, y + 1, Ui.fade(Ui.alpha(Ui.ACCENT, 45)));
            return;
        }
        double t = System.currentTimeMillis() / 1000.0;
        for (int i = 0; i < 70; i++) {
            double speed = 6 + (i * 7 % 17);
            int y = height - (int) ((t * speed + i * 53) % (height + 10));
            int x = (int) ((i * 97 % Math.max(1, width)) + Math.sin(t * 0.6 + i) * 14);
            int size = 1 + i % 3;
            int a = (int) (70 + 60 * Math.sin(t * 2 + i));
            g.fill(x, y, x + size, y + size, Ui.fade(Ui.alpha(i % 2 == 0 ? Ui.ACCENT : Ui.CYAN, a)));
        }
    }

    private void paintStatus(GuiGraphicsExtractor g, int x, int y) {
        String text;
        int color;
        long since = System.currentTimeMillis() - LocalEntryServer.lastHeartbeat;
        boolean bridgeOk = LocalEntryServer.lastHeartbeat != 0 && since <= 8000
                && LocalEntryServer.bridgeStatus.toUpperCase().startsWith("CONNECTED");
        if (TikTokConnector.connected) {
            text = TikTokConnector.status;
            color = Ui.GREEN;
        } else if (bridgeOk) {
            text = LocalEntryServer.bridgeStatus;
            color = Ui.GREEN;
        } else {
            text = TikTokConnector.status;
            color = text.startsWith("ERROR") ? Ui.RED : Ui.YELLOW;
        }
        Ui.text(g, font, Ui.fit(font, "TikTok: " + text, 200), x, y, color);

        if (System.currentTimeMillis() < noticeUntil) {
            Ui.text(g, font, Ui.fit(font, notice, 200), x, y + 11, Ui.CYAN);
        } else if (tab != GIVEAWAY) {
            return;
        } else if (durBad) {
            Ui.text(g, font, "Duration: try 5m, 90s or 1:30", x, y + 11, Ui.RED);
        } else {
            Ui.text(g, font, "Runs for " + RaffleConfig.formatDuration(RaffleConfig.durationSeconds), x, y + 11, Ui.GRAY);
        }
    }

    private int listX() { return left + 230; }
    private int listY() { return top + 40; }

    private void paintRight(GuiGraphicsExtractor g) {
        RaffleManager m = RaffleManager.INSTANCE;
        int x = listX();
        int w = LIST_W;
        List<RaffleManager.Entrant> names = m.visibleEntrants();
        Ui.text(g, font, m.listLabel(), x, top + 28, Ui.GRAY);
        String count = String.valueOf(names.size());
        Ui.text(g, font, count, x + w - Ui.width(font, count), top + 28, Ui.WHITE);

        int ly = listY();
        Ui.rounded(g, x, ly, w, LIST_ROWS * 10 + 6, Ui.PANEL);
        if (names.isEmpty()) {
            String hint = m.state() == RaffleManager.State.RUNNING ? "Waiting for chat..." : "No entrants yet";
            Ui.text(g, font, hint, x + 6, ly + 5, Ui.GRAY);
        } else {
            int max = Math.max(0, names.size() - LIST_ROWS);
            scroll = Math.max(0, Math.min(scroll, max));
            for (int i = 0; i < LIST_ROWS && scroll + i < names.size(); i++) {
                RaffleManager.Entrant e = names.get(scroll + i);
                int ry = ly + 4 + i * 10;
                String name = Ui.fit(font, e.display(), w - 18);
                Ui.text(g, font, name, x + 6, ry, Ui.WHITE);
                int used = Ui.width(font, name) + 5;
                String at = e.handle();
                if (!e.sameName() && used + Ui.width(font, at) <= w - 12) {
                    Ui.text(g, font, at, x + 6 + used, ry, Ui.FAINT);
                }
            }
            if (max > 0) {
                int barH = LIST_ROWS * 10;
                int thumb = Math.max(8, barH * LIST_ROWS / names.size());
                int thumbY = ly + 3 + (barH - thumb) * scroll / max;
                g.fill(x + w - 5, thumbY, x + w - 3, thumbY + thumb, Ui.GRAY);
            }
        }

        int wy = ly + LIST_ROWS * 10 + 14;
        g.fill(x, wy - 4, x + w, wy - 3, Ui.PANEL_LIGHT);
        Ui.rounded(g, x, wy, w, 38, Ui.PANEL_LIGHT);
        boolean elim = m.state() == RaffleManager.State.ELIMINATING;
        boolean spin = m.state() == RaffleManager.State.SPINNING;
        RaffleManager.Entrant shown = elim ? m.lastEliminated() : spin ? m.spinCurrent() : m.winner();
        int accent = elim ? Ui.RED : spin ? Ui.WHITE : Ui.ACCENT;
        g.fill(x, wy + 1, x + 2, wy + 37, accent);
        Ui.text(g, font, elim ? "ELIMINATED" : spin ? "SPINNING" : "WINNER", x + 8, wy + 5, Ui.GRAY);
        if (shown != null) {
            Ui.text(g, font, Ui.fit(font, shown.display(), w - 16), x + 8, wy + 16, accent);
            if (!shown.sameName()) Ui.text(g, font, Ui.fit(font, shown.handle(), w - 16), x + 8, wy + 26, Ui.FAINT);
        } else {
            String empty = elim ? "Get ready..." : (m.state() == RaffleManager.State.ENDED ? "Nobody drawn" : "-");
            Ui.text(g, font, empty, x + 8, wy + 16, Ui.GRAY);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = listX(), y = listY();
        if (tab == CHAT) {
            chatBack = Math.max(0, chatBack + (int) Math.signum(scrollY) * 3);
            return true;
        }
        if (tab != GIVEAWAY) return false;
        if (mouseX >= x && mouseX <= x + LIST_W && mouseY >= y && mouseY <= y + LIST_ROWS * 10 + 6) {
            scroll -= (int) Math.signum(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
