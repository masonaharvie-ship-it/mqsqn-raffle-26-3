package com.mqsqn.raffle.client;

import java.util.ArrayList;
import java.util.List;

/** Every giveaway mode in one list, plus the single place that starts and stops them. */
final class Modes {
    static final String[] CATEGORIES = {"Draws", "Quiz", "Guess", "Speed"};

    /** Exactly one of draw and game is set. */
    record Info(String name, String description, int category, RaffleManager.Mode draw, GameType game) {}

    static final List<Info> ALL = new ArrayList<>();

    static {
        draw("Raffle", "Type the entry word, one random winner.", RaffleManager.Mode.RANDOM);
        draw("Wheel", "Entrants spin on a wheel.", RaffleManager.Mode.WHEEL);
        draw("Slot Machine", "Three reels stop on the winner.", RaffleManager.Mode.SLOTS);
        draw("Last One Standing", "Knocked out until one is left.", RaffleManager.Mode.LAST_STANDING);
        draw("Random Winner", "Draw now from current entrants.", RaffleManager.Mode.DRAW);
        game(1, GameType.TRIVIA, GameType.MC_TRIVIA, GameType.RIDDLE, GameType.QUICK_PICK, GameType.CUSTOM);
        game(2, GameType.GUESS_BLOCK, GameType.GUESS_MOB, GameType.GUESS_ITEM, GameType.NUMBER, GameType.BLITZ);
        game(3, GameType.SCRAMBLE, GameType.MISSING, GameType.REVERSE, GameType.MATH, GameType.TYPE_RACE);
    }

    private Modes() {}

    private static void draw(String name, String description, RaffleManager.Mode mode) {
        ALL.add(new Info(name, description, 0, mode, null));
    }

    private static void game(int category, GameType... games) {
        for (GameType g : games) ALL.add(new Info(g.label, g.description, category, null, g));
    }

    static Info selected() {
        return ALL.stream().filter(i -> i.name().equals(RaffleConfig.selectedMode)).findFirst().orElse(ALL.get(0));
    }

    static void select(Info info) {
        RaffleConfig.selectedMode = info.name();
        if (info.game() != null) RaffleConfig.games.selected = info.game();
        else if (info.draw() != RaffleManager.Mode.DRAW) RaffleConfig.mode = info.draw();
        RaffleConfig.save();
    }

    /** The mode in progress, or null. */
    static Info running() {
        boolean draw = RaffleManager.INSTANCE.busy();
        boolean game = GameManager.INSTANCE.busy();
        if (!draw && !game) return null;
        return ALL.stream().filter(i -> draw ? i.draw() == RaffleManager.INSTANCE.mode() : i.game() == GameManager.INSTANCE.type())
                .findFirst().orElse(null);
    }

    /** Returns null on success, otherwise why the mode could not start. */
    static String start(Info info, boolean test) {
        RaffleManager raffle = RaffleManager.INSTANCE;
        GameManager games = GameManager.INSTANCE;
        Info busy = running();
        if (busy != null) return "Stop " + busy.name() + " first.";
        if (RaffleConfig.prize.isBlank()) return "Type a prize on the Giveaway tab.";
        if (info.draw() != null) {
            if (info.draw() == RaffleManager.Mode.DRAW) {
                if (!raffle.drawNow(RaffleConfig.prize)) return "Nobody to draw. Run a Raffle first.";
            } else {
                if (!RaffleConfig.validKeyword(RaffleConfig.keyword)) return "Entry word: letters and numbers only.";
                if (test) raffle.startTest(RaffleConfig.prize, RaffleConfig.keyword, info.draw());
                else raffle.start(RaffleConfig.durationSeconds * 1000L, RaffleConfig.prize, RaffleConfig.keyword, info.draw());
            }
            games.stop();
        } else {
            if (!test && RaffleConfig.games.entrantsOnly && raffle.entrantCount() == 0) return "No entrants yet. Set players to everyone.";
            String problem = games.start(info.game(), RaffleConfig.games, RaffleConfig.prize,
                    raffle::isEntrant, test, System.currentTimeMillis());
            if (problem != null) return problem;
        }
        RaffleConfig.showHud = true;
        RaffleConfig.save();
        return null;
    }

    /** Ends whatever is running or showing. Entrants are kept. */
    static void stop() {
        RaffleManager.INSTANCE.halt();
        GameManager.INSTANCE.stop();
    }

    /** Stop, then forget entrants and past winners. */
    static void reset() {
        stop();
        RaffleManager.INSTANCE.cancel();
        GameManager.INSTANCE.resetWinners();
    }
}
