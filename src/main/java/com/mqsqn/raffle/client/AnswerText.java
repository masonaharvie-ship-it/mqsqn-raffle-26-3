package com.mqsqn.raffle.client;

import java.text.Normalizer;
import java.util.Locale;

/** Forgiving comparison of chat messages with answers: case, accents, punctuation, "the", spacing. */
final class AnswerText {
    private AnswerText() {}

    static String normalize(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        t = t.replaceAll("['\u2019`]", "").replaceAll("(?<=\\d),(?=\\d{3})", "");
        // keep a minus sign in front of a number and a decimal point inside one
        t = t.replaceAll("(?<!\\d)\\.|\\.(?!\\d)", " ").replaceAll("-(?!\\d)|(?<=[\\p{L}\\d])-", " ");
        t = t.replaceAll("[^\\p{L}\\p{N}.\\-]+", " ").trim();
        return t.replaceFirst("^(a|an|the) (?=.)", "");
    }

    /** Normalized form without spaces, so "ender dragon" equals "enderdragon". */
    static String key(String s) { return normalize(s).replace(" ", ""); }
}
