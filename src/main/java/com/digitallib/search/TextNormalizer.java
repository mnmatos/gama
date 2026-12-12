package com.digitallib.search;

import java.text.Normalizer;
import java.util.Locale;

/** Folds text for searching: accents removed and lower case, so "Título" matches "titulo". */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalize(String s) {
        if (s == null) return "";
        return fold(s).trim();
    }

    /** As {@link #normalize} without trimming, so a folded character stays where it was. */
    static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Finds {@code normalizedQuery} in {@code text} the way {@link #normalize} would, and returns
     * the match with up to {@code context} characters on each side, in the original spelling.
     * Null when it does not occur.
     */
    public static Excerpt excerpt(String text, String normalizedQuery, int context) {
        if (text == null || normalizedQuery == null || normalizedQuery.isEmpty()) return null;
        // Fold one character at a time so each folded character remembers where it came from
        StringBuilder folded = new StringBuilder(text.length());
        int[] origin = new int[text.length() + 1];
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            String f = fold(String.valueOf(text.charAt(i)));
            for (int k = 0; k < f.length(); k++) {
                if (n == origin.length) origin = java.util.Arrays.copyOf(origin, origin.length * 2);
                origin[n++] = i;
            }
            folded.append(f);
        }
        int at = folded.indexOf(normalizedQuery);
        if (at < 0) return null;
        int start = origin[at];
        int end = origin[at + normalizedQuery.length() - 1] + 1;
        int from = Math.max(0, start - context);
        int to = Math.min(text.length(), end + context);
        // Don't cut words in half at the edges
        while (from > 0 && from < start && !Character.isWhitespace(text.charAt(from - 1))) from++;
        while (to < text.length() && to > end && !Character.isWhitespace(text.charAt(to))) to--;
        String before = (from > 0 ? "…" : "") + oneLine(text.substring(from, start));
        String after = oneLine(text.substring(end, to)) + (to < text.length() ? "…" : "");
        return new Excerpt(before, oneLine(text.substring(start, end)), after);
    }

    private static String oneLine(String s) {
        return s.replaceAll("\\s+", " ");
    }

    public record Excerpt(String before, String match, String after) {
    }
}
