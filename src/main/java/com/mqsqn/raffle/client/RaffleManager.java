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
        RANDOM("RANDOM DRAW", ""),
        LAST_STANDING("LAST STANDING", "LAST STANDING"),
        WHEEL("SPIN THE WHEEL", "WHEEL");

        public final String label;
        public final String tag;

        Mode(String label, String tag) {
            this.label = label;
            this.tag = tag;
        }

        public Mode next() { return values()[(ordinal() + 1) % values().length]; }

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
    public static final long SPIN_MS = 7000;
    private final List<Entrant> wheel = new ArrayList<>();
    private Entrant wheelWinner;
    private double wheelFinalRot;
    private long spinStartMs;
    private long spinEndMs;
    private int lastPointerIdx = -1;
    public Runnable tickListener = () -> {};

    public Consumer<Entrant> winnerListener = w -> {};
    public Consumer<Entrant> eliminationListener = e -> {};

    private RaffleManager() {}

    public State state() { return state; }
    public Mode mode() { return mode; }
    public String prize() { return prize; }
    public String keyword() { return keyword; }
    public Entrant winner() { return winner; }
    public Entrant lastEliminated() { return lastEliminated; }
    public int entrantCount() { return entrants.size(); }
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
        if (state == State.RUNNING || state == State.ELIMINATING || state == State.SPINNING) return true;
        return state == State.ENDED && System.currentTimeMillis() - endedAtMs < WINNER_HUD_MS;
    }

    public boolean wheelActive() {
        return mode == Mode.WHEEL && !wheel.isEmpty()
                && (state == State.SPINNING || (state == State.ENDED && winner != null));
    }

    public int wheelSize() { return wheel.size(); }

    /** Clockwise rotation of the wheel in radians, at this moment. */
    public double wheelRotation() {
        if (state != State.SPINNING) return wheelFinalRot;
        double u = Math.max(0.0, Math.min(1.0, (System.currentTimeMillis() - spinStartMs) / (double) SPIN_MS));
        double ease = 1.0 - Math.pow(1.0 - u, 3);
        return wheelFinalRot * ease;
    }

    public float spinProgress() {
        double u = (System.currentTimeMillis() - spinStartMs) / (double) SPIN_MS;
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
        remaining.clear();
        wheel.clear();
        pastWinners.clear();
        winner = null;
        lastEliminated = null;
        prize = prizeText;
        keyword = keywordText;
        mode = modeChoice;
        endAtMs = System.currentTimeMillis() + durationMs;
        state = State.RUNNING;
    }

    /** Called once per client tick. */
    public void tick() {
        long now = System.currentTimeMillis();
        if (state == State.RUNNING && now >= endAtMs) {
            end(RaffleConfig.autoPick);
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

    /** Draws a winner (Random) or restarts the elimination (Last Standing) among people who haven't won yet. */
    public boolean reroll() {
        if (state != State.ENDED) return false;
        List<Entrant> pool = new ArrayList<>();
        for (Map.Entry<String, Entrant> e : entrants.entrySet()) {
            if (!pastWinners.contains(e.getKey())) pool.add(e.getValue());
        }
        if (pool.isEmpty()) return false;

        if (mode == Mode.RANDOM || pool.size() == 1) {
            wheel.clear();
            declareWinner(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
            return true;
        }
        if (mode == Mode.WHEEL) {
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
            spinEndMs = spinStartMs + SPIN_MS;
            state = State.SPINNING;
            return true;
        }
        remaining.clear();
        remaining.addAll(pool);
        eliminationTotal = pool.size();
        lastEliminated = null;
        winner = null;
        state = State.ELIMINATING;
        nextEliminationAt = System.currentTimeMillis() + 2500;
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
            long delay = n <= 3 ? 2200 : Math.max(250, Math.min(1500, 20000L / eliminationTotal));
            nextEliminationAt = now + delay;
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
        winnerListener.accept(e);
    }

    public void cancel() {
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
        if (state != State.RUNNING || username == null || comment == null) return false;
        String user = clean(username);
        if (user.isEmpty() || user.length() > 40 || !matches(comment)) return false;
        String key = user.toLowerCase(Locale.ROOT);
        if (entrants.containsKey(key)) return false;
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
