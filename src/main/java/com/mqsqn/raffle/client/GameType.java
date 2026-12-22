package com.mqsqn.raffle.client;

/** Every chat game. To add one: add a line here and, if it needs new rules, a case in GameManager.nextRound. */
public enum GameType {
    TRIVIA("Trivia Race", Kind.QA, "trivia", "First to type the correct answer wins."),
    MC_TRIVIA("Minecraft Trivia", Kind.QA, "minecraft_trivia", "Minecraft knowledge race."),
    QUICK_PICK("Quick Pick", Kind.CHOICE, "quick_pick", "Type 1, 2, 3 or 4. One guess each!"),
    GUESS_BLOCK("Guess the Minecraft Block", Kind.CLUES, "blocks", "Name the block. More clues appear over time."),
    GUESS_MOB("Guess the Minecraft Mob", Kind.CLUES, "mobs", "Name the mob. More clues appear over time."),
    GUESS_ITEM("Guess the Item From Clues", Kind.CLUES, "items", "Name the item. More clues appear over time."),
    SCRAMBLE("Word Scramble", Kind.SCRAMBLE, "words", "Unscramble the Minecraft word."),
    MISSING("Complete the Word", Kind.MISSING, "words", "Complete the word. Letters reveal over time."),
    REVERSE("Backwards Word", Kind.REVERSE, "words", "Type the backwards word the right way round."),
    MATH("Math Race", Kind.MATH, null, "First correct result wins."),
    RIDDLE("Riddle Challenge", Kind.QA, "riddles", "Solve the riddle first."),
    TYPE_RACE("Type Race", Kind.TYPE, null, "Type the code exactly, as fast as you can."),
    NUMBER("Guess the Number", Kind.NUMBER, null, "Higher / lower. If time runs out, closest wins."),
    BLITZ("Category Blitz", Kind.BLITZ, "categories", "Name as many as you can. Most new answers wins."),
    CUSTOM("Your Question", Kind.CUSTOM, null, "Ask your own question. Fastest answer wins.");

    public enum Kind { QA, CHOICE, CLUES, SCRAMBLE, MISSING, REVERSE, MATH, TYPE, NUMBER, BLITZ, CUSTOM }

    public final String label;
    public final Kind kind;
    public final String bank;
    public final String description;

    GameType(String label, Kind kind, String bank, String description) {
        this.label = label;
        this.kind = kind;
        this.bank = bank;
        this.description = description;
    }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    /** Name of the extra per-game setting, or null. */
    public String optionLabel() {
        return switch (kind) {
            case CLUES -> "New clue every";
            case MISSING -> "New letter every";
            case SCRAMBLE -> "First-letter hint";
            case MATH, QA -> "Difficulty";
            case TYPE -> "Code length";
            case NUMBER -> "Range";
            default -> null;
        };
    }

    public String[] optionChoices() {
        return switch (kind) {
            case CLUES -> new String[]{"4s", "7s", "10s"};
            case MISSING -> new String[]{"5s", "8s", "12s"};
            case SCRAMBLE -> new String[]{"off", "on"};
            case MATH -> new String[]{"Easy", "Medium", "Hard"};
            case TYPE -> new String[]{"5", "8", "12"};
            case NUMBER -> new String[]{"1-50", "1-100", "1-500", "1-1000"};
            case QA -> new String[]{"Any", "Easy", "Medium", "Hard"};
            default -> new String[]{""};
        };
    }
}
