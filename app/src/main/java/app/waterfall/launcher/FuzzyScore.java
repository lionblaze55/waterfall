/*
 * Waterfall Launcher
 *
 * Adapted from KISS Launcher's fr.neamar.kiss.utils.fuzzy.FuzzyScore
 * (https://github.com/Neamar/KISS), Copyright (C) Neamar and KISS contributors, GPL-3.0-or-later,
 * itself based on the Sublime Text style fuzzy match described at
 * https://github.com/forrestthewoods/lib_fts/blob/master/docs/fuzzy_match.md
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Sublime-Text-style fuzzy matcher: every pattern character must appear in order in the text.
 * Higher scores mean better matches; scores are only comparable for the same pattern.
 */
final class FuzzyScore {
    // Scoring weights, from KISS (which took them from the "Sublime Text fuzzy match" algorithm).
    // Each run starts at 100, gains bonuses for matches that look intentional (runs of letters,
    // word starts, camelCase humps, the first letter), and loses points for every letter skipped
    // before the first match (capped) and every letter left unmatched. Only the relative sizes
    // matter.
    private static final int ADJACENCY_BONUS = 20;
    private static final int SEPARATOR_BONUS = 30;
    private static final int CAMEL_BONUS = 30;
    private static final int FIRST_LETTER_BONUS = 30;
    private static final int LEADING_LETTER_PENALTY = -5;
    private static final int MAX_LEADING_LETTER_PENALTY = -45;
    private static final int UNMATCHED_LETTER_PENALTY = -2;
    private static final int RECURSION_LIMIT = 7;

    private final int[] pattern;

    /** Set by the last successful {@link #match}: whether it matched, its score and the matched indices. */
    boolean matched;
    int score;
    final ArrayList<Integer> indices = new ArrayList<>();

    /** @param pattern what was typed, already folded with {@link #foldQuery} */
    FuzzyScore(String pattern) {
        int[] cps = new int[pattern.length()];
        for (int i = 0; i < cps.length; i++) cps[i] = Character.toLowerCase(pattern.charAt(i));
        this.pattern = cps;
    }

    boolean isEmpty() {
        return pattern.length == 0;
    }

    /** Matches against text given as UTF-16 chars (one index per char, so indices map onto the label). */
    boolean match(String text) {
        // Most apps don't contain the typed letters in order at all: rule them out without
        // allocating anything before running the full recursive scorer.
        int pi = 0;
        for (int i = 0; i < text.length() && pi < pattern.length; i++) {
            if (Character.toLowerCase(text.charAt(i)) == pattern[pi]) pi++;
        }
        if (pi < pattern.length) {
            matched = false;
            score = 0;
            indices.clear();
            return false;
        }
        int[] str = new int[text.length()];
        for (int i = 0; i < str.length; i++) str[i] = text.charAt(i);
        ArrayList<Integer> matches = new ArrayList<>();
        int[] out = new int[2];
        matchRecursive(str, 0, 0, null, matches, Math.min(pattern.length, str.length), 0, new int[]{0}, out);
        matched = out[0] == 1;
        score = out[1];
        indices.clear();
        if (matched) indices.addAll(matches);
        return matched;
    }

    /** out[0] = 1 when matched, out[1] = score. */
    private void matchRecursive(int[] str, int patternIdx, int strIdx, List<Integer> srcMatches,
                                List<Integer> matches, int maxMatches, int nextMatch, int[] recursion, int[] out) {
        out[0] = 0;
        out[1] = 0;
        // The search is exponential in the worst case ("aaaa" against "aaaaaaaa"), so it gives up
        // after a few branches and keeps the best match found so far. In practice app labels are
        // short and this limit is rarely reached.
        if (++recursion[0] >= RECURSION_LIMIT) return;
        if (patternIdx == pattern.length || strIdx == str.length) return;

        boolean recursiveMatch = false;
        List<Integer> bestRecursiveMatches = new ArrayList<>();
        int bestRecursiveScore = 0;
        boolean firstMatch = true;
        int[] rec = new int[2];

        // Greedy left-to-right walk: take each pattern letter at its first occurrence. At every taken
        // letter, also try leaving it for a later occurrence (the recursive call), because a later
        // occurrence may start a word or sit next to the previous match, and so score higher.
        while (patternIdx < pattern.length && strIdx < str.length) {
            if (pattern[patternIdx] == Character.toLowerCase(str[strIdx])) {
                if (nextMatch >= maxMatches) return;
                // A recursive branch inherits the matches its parent made before it.
                if (firstMatch && srcMatches != null) {
                    matches.clear();
                    matches.addAll(srcMatches);
                    firstMatch = false;
                }
                List<Integer> recursiveMatches = new ArrayList<>();
                matchRecursive(str, patternIdx, strIdx + 1, matches, recursiveMatches, maxMatches, nextMatch,
                        recursion, rec);
                if (rec[0] == 1) {
                    if (!recursiveMatch || rec[1] > bestRecursiveScore) {
                        bestRecursiveMatches.clear();
                        bestRecursiveMatches.addAll(recursiveMatches);
                        bestRecursiveScore = rec[1];
                    }
                    recursiveMatch = true;
                }
                matches.add(strIdx);
                ++nextMatch;
                ++patternIdx;
            }
            ++strIdx;
        }

        // Score this branch only if it placed every pattern letter.
        boolean matchedHere = patternIdx == pattern.length;
        int outScore = 0;
        if (matchedHere) {
            outScore = 100;
            outScore += Math.max(MAX_LEADING_LETTER_PENALTY, LEADING_LETTER_PENALTY * matches.get(0));
            outScore += UNMATCHED_LETTER_PENALTY * (str.length - nextMatch);
            for (int i = 0; i < matches.size(); i++) {
                int cur = matches.get(i);
                if (i > 0 && cur == matches.get(i - 1) + 1) outScore += ADJACENCY_BONUS;
                if (cur > 0) {
                    int neighbor = str[cur - 1], c = str[cur];
                    // Lower-case letter followed by an upper-case one: a camelCase hump such as the
                    // D in "FDroid".
                    if (neighbor != Character.toUpperCase(neighbor) && c != Character.toLowerCase(c)) {
                        outScore += CAMEL_BONUS;
                    }
                    if (Character.isWhitespace(neighbor)) outScore += SEPARATOR_BONUS;
                } else {
                    outScore += FIRST_LETTER_BONUS;
                }
            }
        }
        // Keep whichever is better: the greedy placement or the best branch that skipped ahead.
        if (recursiveMatch && (!matchedHere || bestRecursiveScore > outScore)) {
            matches.clear();
            matches.addAll(bestRecursiveMatches);
            out[0] = 1;
            out[1] = bestRecursiveScore;
        } else if (matchedHere) {
            out[0] = 1;
            out[1] = outScore;
        }
    }

    /**
     * Folds a label for matching while keeping one output char per input char, so match indices
     * can be used to highlight the original label. Accents are stripped (KISS / Fokus style) and
     * punctuation becomes a space so "F-Droid" behaves like "F Droid".
     */
    static String fold(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char f = c;
            // Decompose accented letters (é becomes e plus a combining accent) and keep the base
            // letter, so "cafe" finds "Café". One char out per char in, so match indices still line
            // up with the label.
            if (c > 127) {
                String n = java.text.Normalizer.normalize(String.valueOf(c), java.text.Normalizer.Form.NFD);
                f = n.length() > 0 ? n.charAt(0) : c;
            }
            if (!Character.isLetterOrDigit(f)) f = ' ';
            b.append(f);
        }
        return b.toString();
    }

    /** Pattern form of a query: folded, lower-cased, without spaces. */
    static String foldQuery(String q) {
        String f = fold(q);
        StringBuilder b = new StringBuilder(f.length());
        for (int i = 0; i < f.length(); i++) {
            char c = f.charAt(i);
            if (c != ' ') b.append(Character.toLowerCase(c));
        }
        return b.toString();
    }
}
