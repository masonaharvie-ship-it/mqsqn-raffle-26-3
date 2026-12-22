package com.mqsqn.raffle.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Holds the state of the current giveaway. Only touched from the client thread. */
public final class RaffleManager {
    public enum State { IDLE, RUNNING, ELIMINATING, SPINNING, ENDED }

    public enum Mode {
        RANDOM("RAFFLE", "RAFFLE"),
        LAST_STANDING("LAST STANDING", "LAST STANDING"),
        WHEEL("SPIN THE WHEEL", "WHEEL"),
        SLOTS("SLOT MACHINE", "SLOTS"),
        DRAW("RANDOM WINNER", "RANDOM WINNER");

        public final String label;
        public final String tag;

        Mode(String label, String tag) {
            this.label = label;
            this.tag = tag;
        }

        public static Mode fromName(String s) {
            if (s == null) return RANDOM;
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));
            } catch (IllegalArgumentException e) {
                return RANDOM;
            }
        }
    }

    /** user = TikTok @ (without the @), display = nickname shown big. */
    public record Entrant(String user, String display) {
        public String handle() { return "@" + user; }
        public boolean sameName() { return display.equalsIgnoreCase(user); }
    }

    public static final RaffleManager INSTANCE = new RaffleManager();
    public static final long WINNER_HUD_MS = 20_000;

    private final Map<String, Entrant> entrants = new LinkedHashMap<>();
    private final List<Entrant> remaining = new ArrayList<>();
    private final Set<String> pastWinners = new HashSet<>();
    private State state = State.IDLE;
    private Mode mode = Mode.RANDOM;
    private long endAtMs;
    private long endedAtMs;
    private long nextEliminationAt;
    private int eliminationTotal;
    private String prize = "";
    private String keyword = "";
    private Entrant winner;
    private Entrant lastEliminated;

    // spin-the-wheel state
    public static final long NEXT_DRAW_MS = 3000;
    public static final int MAX_TICKETS = 5;
    private static final long TICKET_GAP_MS = 3000;
    private long spinMs = 7000;
    private long nextDrawAt;
    private final List<Entrant> winners = new ArrayList<>();
    private final Map<String, Integer> tickets = new LinkedHashMap<>();
    private final Map<String, Long> lastTicket = new LinkedHashMap<>();
    private final List<Entrant> wheel = new ArrayList<>();
    private Entrant wheelWinner;
    private double wheelFinalRot;
    private long spinStartMs;
    private long spinEndMs;
    private int lastPointerIdx = -1;
    public Runnable tickListener = () -> {};

    public Consumer<Entrant> winnerListener = w -> {};
    public Consumer<Entrant> eliminationListener = e -> {};

    private static final String[] FAKES = {"Alex", "Bella", "Carter", "Daisy", "Eli", "Freya", "Gabe", "Harper",
            "Isla", "Jax", "Kira", "Leo", "Mia", "Noah", "Olive", "Parker", "Quinn", "Ruby", "Sam", "Theo"};
    private boolean test;
    private int faked;
    private long nextFakeAt;

    private RaffleManager() {}

    public boolean isTest() { return test; }
    public long endedAtMs() { return endedAtMs; }
    public List<Entrant> allEntrants() { return new ArrayList<>(entrants.values()); }
    public boolean stillIn(Entrant e) { return remaining.contains(e); }

    /** A 10 second practice giveaway with 20 pretend viewers. */
    public void startTest(String prizeText, String keywordText, Mode modeChoice) {
        start(10_000, prizeText, keywordText, modeChoice);
        test = true;
        faked = 0;
        nextFakeAt = System.currentTimeMillis();
    }

    /** Fractional index of the name in the middle of the slot reel. */
    public double reelPosition() {
        if (wheel.isEmpty()) return 0;
        double tau = Math.PI * 2;
        return (((-wheelRotation() % tau) + tau) % tau) / (tau / wheel.size());
    }

    /** Position of one of the three slot reels. Reels stop left to right, all on the winner. */
    public double reelPosition(int reel) {
        if (wheel.isEmpty()) return 0;
        double u = state == State.SPINNING ? Math.min(1.0, spinProgress() / (0.7 + 0.15 * reel)) : 1.0;
        double rot = wheelFinalRot * (1.0 - Math.pow(1.0 - u, 3));
        double tau = Math.PI * 2;
        return (((-rot % tau) + tau) % tau) / (tau / wheel.size());
    }

    public List<Entrant> winners() { return new ArrayList<>(winners); }

    /** True from the start of a draw mode until its last winner has been picked. */
    public boolean busy() {
        return state == State.RUNNING || state == State.ELIMINATING || state == State.SPINNING || nextDrawAt > 0;
    }

    /** Draws from the people already entered, without opening entries. False if nobody is eligible. */
    public boolean drawNow(String prizeText) {
        if (busy() || entrants.isEmpty()) return false;
        Mode oldMode = mode;
        State oldState = state;
        mode = Mode.DRAW;
        state = State.ENDED;
        prize = prizeText;
        test = false;
        winners.clear();
        winner = null;
        endedAtMs = System.currentTimeMillis();
        if (draw()) return true;
        mode = oldMode;
        state = oldState;
        return false;
    }

    /** Stops the mode but keeps the entrant list. */
    public void halt() {
        nextDrawAt = 0;
        remaining.clear();
        wheel.clear();
        winners.clear();
        winner = null;
        lastEliminated = null;
        state = State.IDLE;
    }

    public Entrant reelName(int index) { return wheel.get(Math.floorMod(index, wheel.size())); }

    public State state() { return state; }
    public Mode mode() { return mode; }
    public String prize() { return prize; }
    public String keyword() { return keyword; }
    public Entrant winner() { return winner; }
    public Entrant lastEliminated() { return lastEliminated; }
    public int entrantCount() { return entrants.size(); }
    public boolean isEntrant(String lowerCaseUser) { return entrants.containsKey(lowerCaseUser); }
    public int remainingCount() { return remaining.size(); }

    public long remainingMs() {
        return state == State.RUNNING ? Math.max(0, endAtMs - System.currentTimeMillis()) : 0;
    }

    /** 0..1, how far the elimination has progressed (used to raise the sound pitch). */
    public float eliminationProgress() {
        if (eliminationTotal <= 1) return 1f;
        return Math.max(0f, Math.min(1f, 1f - (remaining.size() - 1f) / (eliminationTotal - 1f)));
    }

    public boolean hudActive() {
        if (busy()) return true;
        return state == State.ENDED && System.currentTimeMillis() - endedAtMs < RaffleConfig.winnerSeconds * 1000L;
    }

    public boolean wheelActive() {
        return mode == Mode.WHEEL && !wheel.isEmpty()
                && (state == State.SPINNING || (state == State.ENDED && winner != null));
    }

    public int wheelSize() { return wheel.size(); }

    /** Clockwise rotation of the wheel in radians, at this moment. */
    public double wheelRotation() {
        if (state != State.SPINNING) return wheelFinalRot;
        double u = Math.max(0.0, Math.min(1.0, (System.currentTimeMillis() - spinStartMs) / (double) spinMs));
        double ease = 1.0 - Math.pow(1.0 - u, 3);
        return wheelFinalRot * ease;
    }

    public float spinProgress() {
        double u = (System.currentTimeMillis() - spinStartMs) / (double) spinMs;
        return (float) Math.max(0.0, Math.min(1.0, u));
    }

    private int pointerIndex(double rot) {
        int n = wheel.size();
        double tau = Math.PI * 2;
        double phi = ((-rot % tau) + tau) % tau;
        return Math.max(0, Math.min(n - 1, (int) (phi / (tau / n))));
    }

    /** The entrant currently under the pointer. */
    public Entrant spinCurrent() {
        if (wheel.isEmpty()) return null;
        return wheel.get(pointerIndex(wheelRotation()));
    }

    private boolean showingRemaining() {
        return mode == Mode.LAST_STANDING
                && (state == State.ELIMINATING || (state == State.ENDED && winner != null));
    }

    public String listLabel() { return showingRemaining() ? "REMAINING" : "ENTRANTS"; }

    public List<Entrant> visibleEntrants() {
        List<Entrant> list = showingRemaining() ? new ArrayList<>(remaining) : new ArrayList<>(entrants.values());
        Collections.reverse(list);
        return list;
    }

    public void start(long durationMs, String prizeText, String keywordText, Mode modeChoice) {
        entrants.clear();
        tickets.clear();
        lastTicket.clear();
        winners.clear();
        nextDrawAt = 0;
        remaining.clear();
        wheel.clear();
        pastWinners.clear();
        winner = null;
        lastEliminated = null;
        prize = prizeText;
        keyword = keywordText;
        mode = modeChoice;
        test = false;
        endAtMs = System.currentTimeMillis() + durationMs;
        state = State.RUNNING;
    }

    /** Called once per client tick. */
    public void tick() {
        long now = System.currentTimeMillis();
        if (test && state == State.RUNNING && faked < FAKES.length && now >= nextFakeAt) {
            String n = FAKES[faked++];
            entrants.put(n.toLowerCase(Locale.ROOT), new Entrant(n.toLowerCase(Locale.ROOT) + "_test", n));
            nextFakeAt = now + 300;
        }
        if (state == State.RUNNING && now >= endAtMs) {
            end(RaffleConfig.autoPick);
        } else if (state == State.ENDED && nextDrawAt > 0 && now >= nextDrawAt) {
            nextDrawAt = 0;
            draw();
        } else if (state == State.ELIMINATING && now >= nextEliminationAt) {
            eliminateOne(now);
        } else if (state == State.SPINNING) {
            int idx = pointerIndex(wheelRotation());
            if (idx != lastPointerIdx) {
                lastPointerIdx = idx;
                tickListener.run();
            }
            if (now >= spinEndMs) declareWinner(wheelWinner);
        }
    }

    /** Closes the entry window. Last Standing always starts its elimination; Random draws only if asked. */
    public void end(boolean autoDraw) {
        if (state != State.RUNNING) return;
        state = State.ENDED;
        endedAtMs = System.currentTimeMillis();
        if (mode == Mode.LAST_STANDING || autoDraw) reroll();
    }

    /** Starts a fresh set of draws from the current entrants. */
    public boolean reroll() {
        if (state != State.ENDED || nextDrawAt > 0) return false;
        winners.clear();
        return draw();
    }

    private boolean draw() {
        List<Entrant> pool = new ArrayList<>();
        for (Map.Entry<String, Entrant> e : entrants.entrySet()) {
            if (!RaffleConfig.repeatDraw && pastWinners.contains(e.getKey())) continue;
            // extra entries mean nothing in an elimination
            int count = mode == Mode.LAST_STANDING ? 1 : tickets.getOrDefault(e.getKey(), 1);
            for (int i = 0; i < count; i++) pool.add(e.getValue());
        }
        if (pool.isEmpty()) return false;
        spinMs = RaffleConfig.animSeconds * 1000L;

        if (mode == Mode.LAST_STANDING && pool.size() == 1) {
            wheel.clear();
            declareWinner(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
            return true;
        }
        if (mode != Mode.LAST_STANDING) {
            Collections.shuffle(pool);
            wheel.clear();
            wheel.addAll(pool);
            int n = wheel.size();
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            int k = rnd.nextInt(n);
            double slice = Math.PI * 2 / n;
            double phi = (k + 0.15 + 0.7 * rnd.nextDouble()) * slice;
            wheelFinalRot = Math.PI * 2 * (5 + rnd.nextInt(3)) - phi;
            wheelWinner = wheel.get(k);
            winner = null;
            lastEliminated = null;
            lastPointerIdx = -1;
            spinStartMs = System.currentTimeMillis();
            spinEndMs = spinStartMs + spinMs;
            state = State.SPINNING;
            return true;
        }
        remaining.clear();
        remaining.addAll(pool);
        eliminationTotal = pool.size();
        lastEliminated = null;
        winner = null;
        state = State.ELIMINATING;
        nextEliminationAt = System.currentTimeMillis() + 900;
        return true;
    }

    private void eliminateOne(long now) {
        Entrant out = remaining.remove(ThreadLocalRandom.current().nextInt(remaining.size()));
        lastEliminated = out;
        eliminationListener.accept(out);
        if (remaining.size() <= 1) {
            declareWinner(remaining.get(0));
        } else {
            int n = remaining.size();
            // race through the big crowd, then slow down for the finalists
            long delay = n <= 3 ? 1800
                    : n <= 5 ? 900
                    : n <= 10 ? 350
                    : Math.max(50, Math.min(150, 5000L / eliminationTotal));
            nextEliminationAt = now + delay * RaffleConfig.animSeconds / 7;
        }
    }

    private void declareWinner(Entrant e) {
        winner = e;
        pastWinners.add(e.user().toLowerCase(Locale.ROOT));
        if (mode == Mode.LAST_STANDING) {
            remaining.clear();
            remaining.add(e);
        }
        state = State.ENDED;
        endedAtMs = System.currentTimeMillis();
        winners.add(e);
        boolean someoneLeft = RaffleConfig.repeatDraw || !pastWinners.containsAll(entrants.keySet());
        nextDrawAt = winners.size() < RaffleConfig.winnerCount && someoneLeft ? endedAtMs + NEXT_DRAW_MS : 0;
        winnerListener.accept(e);
    }

    public void cancel() {
        nextDrawAt = 0;
        winners.clear();
        tickets.clear();
        lastTicket.clear();
        entrants.clear();
        remaining.clear();
        wheel.clear();
        pastWinners.clear();
        winner = null;
        lastEliminated = null;
        state = State.IDLE;
    }

    /** Returns true if this chat message counted as a new entry. */
    public boolean offer(String username, String nickname, String comment) {
        if (test || state != State.RUNNING || username == null || comment == null) return false;
        String user = clean(username);
        if (user.isEmpty() || user.length() > 40 || !matches(comment)) return false;
        String key = user.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (entrants.containsKey(key)) {
            // the gap also stops the same message counting twice if both chat sources are on
            int have = tickets.getOrDefault(key, 1);
            if (!RaffleConfig.duplicates || have >= MAX_TICKETS || now - lastTicket.getOrDefault(key, 0L) < TICKET_GAP_MS) return false;
            tickets.put(key, have + 1);
            lastTicket.put(key, now);
            return true;
        }
        lastTicket.put(key, now);
        String display = clean(nickname == null ? "" : nickname);
        if (display.isEmpty()) display = user;
        if (display.length() > 32) display = display.substring(0, 32);
        entrants.put(key, new Entrant(user, display));
        return true;
    }

    private static String clean(String s) {
        return s.replaceAll("\\p{Cntrl}", "").trim();
    }

    private boolean matches(String comment) {
        String kw = keyword.toLowerCase(Locale.ROOT);
        String c = comment.trim().toLowerCase(Locale.ROOT);
        if (c.equals(kw)) return true;
        for (String token : c.split("\\s+")) {
            if (token.equals(kw)) return true;
        }
        return false;
    }
}
