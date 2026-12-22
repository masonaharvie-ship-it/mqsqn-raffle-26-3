package com.mqsqn.raffle.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Runs the chat games. Only touched from the client thread. Messages are judged one at a time in
 * the order they arrived, so the first correct message wins and there can never be two winners.
 * All times are passed in, which keeps the rules testable without Minecraft.
 */
public final class GameManager {
    public enum Phase { IDLE, COUNTDOWN, OPEN, RESULT, DONE }

    public static final long COUNTDOWN_MS = 3000;
    public static final long BETWEEN_ROUNDS_MS = 5000;
    private static final int MAX_EMPTY_ROUNDS = 3;

    public static final GameManager INSTANCE = new GameManager(new Random());

    /** A player's standing. {@code reachedAt} breaks ties: whoever got there first ranks higher. */
    public static final class Score {
        public final RaffleManager.Entrant who;
        public int points;
        long reachedAt;

        Score(RaffleManager.Entrant who) { this.who = who; }
    }

    private static final Comparator<Score> RANK =
            Comparator.<Score>comparingInt(s -> -s.points).thenComparingLong(s -> s.reachedAt);
    private static final String[] TEST_NAMES = {"Alex", "Bella", "Carter", "Daisy"};

    private final Random random;
    private final List<String> recent = new ArrayList<>();
    private final Map<String, Score> scores = new LinkedHashMap<>();
    private final Map<String, Score> blitz = new LinkedHashMap<>();
    private final Map<String, Long> lastGuess = new HashMap<>();
    private final Set<String> answeredChoice = new HashSet<>();
    private final Set<String> pastWinners = new HashSet<>();
    private final Map<GameType, Set<String>> used = new HashMap<>();

    public Consumer<String> announcer = s -> {};
    public Runnable winSound = () -> {};

    private Phase phase = Phase.IDLE;
    private GameType type = GameType.TRIVIA;
    private GameOptions.Settings settings;
    private boolean entrantsOnly, repeatWinners, test;
    private Predicate<String> isEntrant = u -> false;
    private String prize = "", customQuestion = "", customAnswer = "";
    private int round, emptyRounds, testStep;
    private long phaseStart, phaseEnd, nextTestAt;

    // the current question
    private String prompt = "", big = "", answerShown = "", feedback = "";
    private final Set<String> answers = new HashSet<>();
    private final List<String> clues = new ArrayList<>();
    private final List<String> choices = new ArrayList<>();
    private final Map<String, String> category = new HashMap<>();
    private final Set<String> found = new HashSet<>();
    private final List<Integer> hiddenOrder = new ArrayList<>();
    private int categorySize, target, low, high;
    private RaffleManager.Entrant closest;
    private int closestDiff, closestGuess;

    // the last result
    private RaffleManager.Entrant winner;
    private boolean matchWin;
    private long winMs;

    GameManager(Random random) { this.random = random; }

    public Phase phase() { return phase; }
    public GameType type() { return type; }
    public boolean isTest() { return test; }
    public String prize() { return prize; }
    public int round() { return round; }
    public int roundsToWin() { return settings == null ? 1 : settings.rounds; }
    public String prompt() { return prompt; }
    public String big() { return big; }
    public String answer() { return answerShown; }
    public String feedback() { return feedback; }
    public List<String> choices() { return choices; }
    public List<String> recent() { return recent; }
    public boolean entrantsOnly() { return entrantsOnly; }
    public RaffleManager.Entrant winner() { return winner; }
    public boolean matchWin() { return matchWin; }
    public long winMs() { return winMs; }
    public long phaseStart() { return phaseStart; }
    public int low() { return low; }
    public int high() { return high; }
    public int foundCount() { return found.size(); }
    public int categorySize() { return categorySize; }
    public int pastWinnerCount() { return pastWinners.size(); }

    /** True while a match is being played (starting a raffle is blocked meanwhile). */
    public boolean busy() { return phase == Phase.COUNTDOWN || phase == Phase.OPEN || phase == Phase.RESULT; }

    /** True while the HUD should show the game. */
    public boolean visible(long now, int winnerSeconds) {
        return busy() || (phase == Phase.DONE && now - phaseStart < winnerSeconds * 1000L);
    }

    public long remainingMs(long now) { return Math.max(0, phaseEnd - now); }

    public float timeLeft(long now) {
        long total = Math.max(1, phaseEnd - phaseStart);
        return Math.max(0f, Math.min(1f, remainingMs(now) / (float) total));
    }

    public List<Score> leaders(int n) { return top(scores, n); }
    public List<Score> blitzLeaders(int n) { return top(blitz, n); }

    private static List<Score> top(Map<String, Score> map, int n) {
        return map.values().stream().sorted(RANK).limit(n).toList();
    }

    public void resetWinners() { pastWinners.clear(); }

    /** Returns null when the game started, otherwise the reason it could not. */
    public String start(GameType game, GameOptions options, String prizeText, Predicate<String> entrant,
                        boolean testRun, long now) {
        if (busy()) return "Stop the current game first.";
        if (game.kind == GameType.Kind.CUSTOM && !testRun) {
            if (options.customQuestion.isBlank()) return "Type your question first.";
            if (options.customAnswer.isBlank()) return "Type the correct answer first.";
        }
        if (game.bank != null && QuestionBank.load(game.bank, fields(game.kind)).isEmpty()) return "No questions found for this game.";
        GameOptions.Settings from = options.get(game);
        settings = new GameOptions.Settings();
        settings.time = from.time;
        settings.rounds = game.kind == GameType.Kind.CUSTOM || testRun ? 1 : from.rounds;
        settings.cooldown = from.cooldown;
        settings.option = from.option;
        type = game;
        entrantsOnly = options.entrantsOnly && !testRun;
        repeatWinners = options.repeatWinners;
        customQuestion = options.customQuestion.isBlank() ? "What is 2 + 2?" : options.customQuestion.trim();
        customAnswer = options.customAnswer.isBlank() ? "4" : options.customAnswer.trim();
        isEntrant = entrant;
        prize = prizeText;
        test = testRun;
        scores.clear();
        round = 0;
        emptyRounds = 0;
        nextRound(now);
        return null;
    }

    public void stop() {
        phase = Phase.IDLE;
        winner = null;
        scores.clear();
    }

    /** Ends the open round without a winner (streamer button). */
    public void skip(long now) {
        if (phase == Phase.COUNTDOWN || phase == Phase.OPEN) finishRound(null, now);
    }

    private static int fields(GameType.Kind kind) {
        return switch (kind) {
            case CLUES -> 3;
            case CHOICE -> 5;
            case QA, BLITZ -> 2;
            default -> 1;
        };
    }

    /** Picks a line that has not been used yet; starts over when all have been. */
    private String[] pick() {
        List<String[]> all = QuestionBank.load(type.bank, fields(type.kind));
        Set<String> seen = used.computeIfAbsent(type, t -> new HashSet<>());
        if (type.kind == GameType.Kind.QA && settings.option > 0) {
            String level = new String[]{"easy", "medium", "hard"}[settings.option - 1];
            // lines without a level (your own files) fit every difficulty
            List<String[]> fit = all.stream().filter(f -> f.length < 3 || f[2].equalsIgnoreCase(level)).toList();
            if (!fit.isEmpty()) all = fit;
        }
        List<String[]> all2 = all;
        List<String[]> fresh = all.stream().filter(f -> !seen.contains(String.join("|", f))).toList();
        if (fresh.isEmpty()) {
            seen.clear();
            fresh = all2;
        }
        String[] chosen = fresh.get(random.nextInt(fresh.size()));
        seen.add(String.join("|", chosen));
        return chosen;
    }

    private void accept(String alternatives) {
        String[] parts = alternatives.split(";");
        answerShown = parts[0].trim();
        for (String a : parts) {
            String k = AnswerText.key(a);
            if (!k.isEmpty()) answers.add(k);
        }
    }

    private void nextRound(long now) {
        round++;
        prompt = "";
        big = "";
        answerShown = "";
        feedback = "";
        answers.clear();
        clues.clear();
        choices.clear();
        category.clear();
        found.clear();
        hiddenOrder.clear();
        blitz.clear();
        lastGuess.clear();
        answeredChoice.clear();
        recent.clear();
        winner = null;
        matchWin = false;
        closest = null;
        closestDiff = Integer.MAX_VALUE;

        switch (type.kind) {
            case QA -> {
                String[] f = pick();
                prompt = f[0];
                accept(f[1]);
            }
            case CUSTOM -> {
                prompt = customQuestion;
                accept(customAnswer);
            }
            case CHOICE -> {
                String[] f = pick();
                prompt = f[0];
                List<String> opts = new ArrayList<>(List.of(f).subList(1, 5));
                java.util.Collections.shuffle(opts, random);
                choices.addAll(opts);
                answerShown = f[1];
                int n = opts.indexOf(f[1]) + 1;
                answers.add(String.valueOf(n));
                // if the options are numbers, a typed 1-4 always means the position, never the value
                if (!AnswerText.key(f[1]).matches("[1-4]")) answers.add(AnswerText.key(f[1]));
            }
            case CLUES -> {
                String[] f = pick();
                accept(f[0]);
                for (int i = 1; i < f.length; i++) clues.add(f[i]);
                prompt = "What is it?";
            }
            case SCRAMBLE, MISSING, REVERSE -> wordRound();
            case MATH -> mathRound();
            case TYPE -> {
                int len = new int[]{5, 8, 12}[settings.option];
                String abc = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < len; i++) sb.append(abc.charAt(random.nextInt(abc.length())));
                prompt = "Type this exactly:";
                big = sb.toString();
                accept(big);
            }
            case NUMBER -> {
                int max = new int[]{50, 100, 500, 1000}[settings.option];
                target = 1 + random.nextInt(max);
                low = 1;
                high = max;
                prompt = "Guess my number!";
                answerShown = String.valueOf(target);
            }
            case BLITZ -> {
                String[] f = pick();
                prompt = "Name: " + f[0];
                categorySize = f.length - 1;
                for (int i = 1; i < f.length; i++) {
                    String[] alias = f[i].split(";");
                    for (String a : alias) category.put(AnswerText.key(a), alias[0].trim());
                }
                answerShown = "";
            }
        }
        phase = Phase.COUNTDOWN;
        phaseStart = now;
        phaseEnd = now + COUNTDOWN_MS;
    }

    private void wordRound() {
        String word = pick()[0].toUpperCase(Locale.ROOT);
        accept(word);
        answerShown = word;
        if (type.kind == GameType.Kind.REVERSE) {
            prompt = "Read it backwards:";
            big = new StringBuilder(word).reverse().toString();
        } else if (type.kind == GameType.Kind.SCRAMBLE) {
            prompt = "Unscramble:";
            char[] c = word.toCharArray();
            for (int attempt = 0; attempt < 20; attempt++) {
                for (int i = c.length - 1; i > 0; i--) {
                    int j = random.nextInt(i + 1);
                    char t = c[i];
                    c[i] = c[j];
                    c[j] = t;
                }
                if (!new String(c).equals(word)) break;
            }
            big = new String(c);
        } else {
            prompt = "Complete the word:";
            for (int i = 1; i < word.length(); i++) hiddenOrder.add(i);
            java.util.Collections.shuffle(hiddenOrder, random);
            // about two thirds of the letters start hidden; the first is always shown
            int hide = Math.max(1, word.length() * 2 / 3);
            while (hiddenOrder.size() > hide) hiddenOrder.remove(hiddenOrder.size() - 1);
        }
    }

    private void mathRound() {
        int a, b, c, result;
        String q;
        if (settings.option == 0) {
            a = 5 + random.nextInt(46);
            b = 1 + random.nextInt(a);
            boolean plus = random.nextBoolean();
            q = a + (plus ? " + " : " - ") + b;
            result = plus ? a + b : a - b;
        } else if (settings.option == 1) {
            a = 3 + random.nextInt(10);
            b = 3 + random.nextInt(10);
            c = 1 + random.nextInt(30);
            q = a + " x " + b + " + " + c;
            result = a * b + c;
        } else {
            a = 5 + random.nextInt(20);
            b = 5 + random.nextInt(20);
            c = 3 + random.nextInt(9);
            int d = 1 + random.nextInt(50);
            q = "(" + a + " + " + b + ") x " + c + " - " + d;
            result = (a + b) * c - d;
        }
        prompt = "Solve:";
        big = q;
        accept(String.valueOf(result));
    }

    /** Clues visible so far. */
    public List<String> clues(long now) {
        if (clues.isEmpty() || phase == Phase.COUNTDOWN) return List.of();
        long every = new int[]{4000, 7000, 10000}[settings.option];
        int n = phase == Phase.OPEN ? (int) Math.min(clues.size(), 1 + (now - phaseStart) / every) : clues.size();
        return clues.subList(0, n);
    }

    /** The big line, including the letters revealed so far. */
    public String display(long now) {
        if (phase == Phase.COUNTDOWN) return "";
        if (type.kind == GameType.Kind.MISSING) {
            long every = new int[]{5000, 8000, 12000}[settings.option];
            // never give away the last missing letter
            int revealed = phase == Phase.OPEN ? (int) Math.min(hiddenOrder.size() - 1, (now - phaseStart) / every) : 0;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < answerShown.length(); i++) {
                int at = hiddenOrder.indexOf(i);
                if (i > 0) sb.append(' ');
                sb.append(at >= 0 && at >= revealed ? '_' : answerShown.charAt(i));
            }
            return sb.toString();
        }
        return big;
    }

    public String hint(long now) {
        if (type.kind == GameType.Kind.SCRAMBLE && settings.option == 1 && phase == Phase.OPEN
                && now - phaseStart >= (phaseEnd - phaseStart) / 2) {
            return "Hint: starts with " + answerShown.charAt(0);
        }
        return "";
    }

    /** Judges one chat message. Returns true if it was accepted as a correct answer. */
    public boolean offer(String username, String nickname, String comment, long now) {
        return !test && judge(username, nickname, comment, now);
    }

    private boolean judge(String username, String nickname, String comment, long now) {
        if (phase != Phase.OPEN || now >= phaseEnd || username == null || comment == null) return false;
        String user = username.replaceAll("\\p{Cntrl}", "").trim();
        if (user.isEmpty() || user.length() > 40 || comment.isBlank()) return false;
        String id = user.toLowerCase(Locale.ROOT);
        if (entrantsOnly && !isEntrant.test(id)) return false;
        if (!repeatWinners && !test && pastWinners.contains(id)) return false;
        Long last = lastGuess.get(id);
        if (last != null && now - last < settings.cooldown * 1000L) return false;

        String said = AnswerText.key(comment);
        String display = nickname == null ? "" : nickname.replaceAll("\\p{Cntrl}", "").trim();
        if (display.isEmpty()) display = user;
        if (display.length() > 32) display = display.substring(0, 32);
        RaffleManager.Entrant who = new RaffleManager.Entrant(user, display);

        if (type.kind == GameType.Kind.CHOICE) {
            boolean isPick = said.matches("[1-4]") || choices.stream().anyMatch(c -> AnswerText.key(c).equals(said));
            if (!isPick || !answeredChoice.add(id)) return false;
        }
        if (type.kind == GameType.Kind.NUMBER && !comment.trim().matches("\\d{1,6}[.!?]*")) return false;
        lastGuess.put(id, now);
        String guess = comment.trim();
        recent.add(display + ": " + (guess.length() > 40 ? guess.substring(0, 40) : guess));
        if (recent.size() > 3) recent.remove(0);

        if (type.kind == GameType.Kind.NUMBER) return numberGuess(who, comment.trim(), now);
        if (type.kind == GameType.Kind.BLITZ) {
            String item = category.get(said);
            if (item == null || !found.add(item)) return false; // unknown, or someone already said it
            Score s = blitz.computeIfAbsent(id, k -> new Score(who));
            s.points++;
            s.reachedAt = now;
            feedback = who.display() + ": " + item;
            if (found.size() >= categorySize) finishRound(blitz.values().stream().sorted(RANK).findFirst().get().who, now);
            return true;
        }
        if (!answers.contains(said)) return false;
        finishRound(who, now);
        return true;
    }

    private boolean numberGuess(RaffleManager.Entrant who, String text, long now) {
        int n = Integer.parseInt(text.replaceAll("\\D", ""));
        if (n == target) {
            finishRound(who, now);
            return true;
        }
        int diff = Math.abs(n - target);
        if (diff < closestDiff) { // strictly closer: an equal guess that came later does not replace it
            closestDiff = diff;
            closest = who;
            closestGuess = n;
        }
        if (n < target) low = Math.max(low, n + 1);
        else high = Math.min(high, n - 1);
        feedback = who.display() + ": " + n + (n < target ? " is too LOW" : " is too HIGH");
        return false;
    }

    private void finishRound(RaffleManager.Entrant roundWinner, long now) {
        winMs = phase == Phase.OPEN ? now - phaseStart : 0;
        winner = roundWinner;
        if (roundWinner != null) {
            emptyRounds = 0;
            Score s = scores.computeIfAbsent(roundWinner.user().toLowerCase(Locale.ROOT), k -> new Score(roundWinner));
            s.points++;
            s.reachedAt = now;
            matchWin = s.points >= settings.rounds;
        } else {
            emptyRounds++;
            matchWin = false;
        }
        boolean over = matchWin || settings.rounds == 1;
        if (!over && emptyRounds >= MAX_EMPTY_ROUNDS) {
            // chat went quiet: the leader takes it
            over = true;
            if (!scores.isEmpty()) {
                winner = leaders(1).get(0).who;
                matchWin = true;
            }
        }
        phase = over ? Phase.DONE : Phase.RESULT;
        phaseStart = now;
        phaseEnd = now + BETWEEN_ROUNDS_MS;
        if (winner != null) {
            if (matchWin && !test) pastWinners.add(winner.user().toLowerCase(Locale.ROOT));
            announcer.accept((test ? "[TEST] " : "") + "[Raffle] " + type.label + ": " + winner.display()
                    + " (" + winner.handle() + ") " + (matchWin ? "WINS  -  " + prize : "takes round " + round));
            winSound.run();
        }
    }

    private void timeUp(long now) {
        RaffleManager.Entrant w = null;
        if (type.kind == GameType.Kind.BLITZ && !blitz.isEmpty()) w = blitzLeaders(1).get(0).who;
        if (type.kind == GameType.Kind.NUMBER && closest != null) {
            w = closest;
            feedback = "Closest guess: " + closestGuess;
        }
        finishRound(w, now);
    }

    public void tick(long now) {
        if (phase == Phase.COUNTDOWN && now >= phaseEnd) {
            phase = Phase.OPEN;
            phaseStart = now;
            phaseEnd = now + settings.time * 1000L;
            testStep = 0;
            nextTestAt = now + 1500;
        } else if (phase == Phase.OPEN) {
            if (now >= phaseEnd) timeUp(now);
            else if (test && now >= nextTestAt) testMessage(now);
        } else if (phase == Phase.RESULT && now >= phaseEnd) {
            nextRound(now);
        }
    }

    /** Pretend viewers: a few wrong messages, then a right one, through the same judging code as real chat. */
    private void testMessage(long now) {
        String name = TEST_NAMES[testStep % TEST_NAMES.length];
        String say = testStep < 2 ? "hmm no idea" : answers.isEmpty() ? "" : answerShown;
        if (type.kind == GameType.Kind.NUMBER) say = String.valueOf(testStep < 2 ? (target > 1 ? target - 1 : 2) : target);
        if (type.kind == GameType.Kind.BLITZ) {
            say = category.values().stream().filter(v -> !found.contains(v)).sorted().findFirst().orElse("");
        }
        if (type.kind == GameType.Kind.CHOICE && testStep < 2) {
            say = String.valueOf(1 + (choices.indexOf(answerShown) + 1) % 4);
        }
        testStep++;
        nextTestAt = now + 1200;
        judge(name.toLowerCase(Locale.ROOT) + "_test", name, say, now);
    }
}
