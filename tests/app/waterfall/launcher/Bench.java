/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

/**
 * Timings for the code that runs most often or costs most: search on every keystroke over 600 real
 * app names (taken from the Arcticons table), the fuzzy matcher's worst cases, quick answers, and
 * tracing a line icon. Run with tests/bench.sh after changing any of them. These are desktop-JVM
 * numbers; a slow phone is roughly 5 to 20 times slower, so a keystroke should stay well under a
 * millisecond here.
 */
public class Bench {
    static final String TABLE = "../app/src/main/assets/arcticons/appfilter.txt.gz";

    public static void main(String[] a) throws Exception {
        List<String> labels = labels(600);
        String[] folded = new String[labels.size()];
        for (int i = 0; i < folded.length; i++) folded[i] = FuzzyScore.fold(labels.get(i));
        Random rnd = new Random(1);
        int[] counts = new int[folded.length];
        double[] ages = new double[folded.length];
        for (int i = 0; i < counts.length; i++) {
            counts[i] = rnd.nextInt(50);
            ages[i] = rnd.nextDouble() * 60;
        }
        searchTimes(folded, counts, ages);
        matcherWorstCases();
        quickAnswers();
        tracing(rnd);
    }

    /** Every prefix of some typical queries, then the spread for a few short ones. */
    static void searchTimes(String[] folded, int[] counts, double[] ages) {
        String[] typed = {"google maps", "signal", "calc", "f droid", "wh", "zzzz", "aeiou", "settings"};
        for (int w = 0; w < 300; w++) for (String t : typed) search(t, folded, counts, ages); // warm up
        long total = 0;
        int keys = 0;
        for (int rep = 0; rep < 50; rep++) {
            for (String t : typed) {
                for (int len = 1; len <= t.length(); len++) {
                    long s = System.nanoTime();
                    search(t.substring(0, len), folded, counts, ages);
                    total += System.nanoTime() - s;
                    keys++;
                }
            }
        }
        System.out.printf("search over %d apps: %.0f us per keystroke on average%n",
                folded.length, total / 1000.0 / keys);
        for (String q : new String[]{"a", "ae", "s", "se", "go"}) {
            long[] t = new long[400];
            for (int i = 0; i < t.length; i++) {
                long s = System.nanoTime();
                search(q, folded, counts, ages);
                t[i] = System.nanoTime() - s;
            }
            Arrays.sort(t);
            System.out.printf("  \"%s\": median %.0f us, 99th percentile %.0f us, %d results%n",
                    q, t[200] / 1000.0, t[396] / 1000.0, search(q, folded, counts, ages));
        }
    }

    /** Inputs that make a recursive matcher branch the most. */
    static void matcherWorstCases() {
        String[][] bad = {
                {"aaaaaaaa", "a a a a a a a a a a a a a a a a a a a a a a a a a a a a a a"},
                {"eeeeee", "Eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"},
                {"abcabcabc", "abcabcabcabcabcabcabcabcabcabcabcabcabcabcabcabcabc"},
                {"ssssssssss", "Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss Sss"},
        };
        for (String[] b : bad) {
            FuzzyScore f = new FuzzyScore(FuzzyScore.foldQuery(b[0]));
            String label = FuzzyScore.fold(b[1]);
            for (int i = 0; i < 200; i++) f.match(label);
            long s = System.nanoTime();
            for (int i = 0; i < 1000; i++) f.match(label);
            System.out.printf("matcher worst case \"%s\" vs %d chars: %.1f us%n",
                    b[0], label.length(), (System.nanoTime() - s) / 1000.0 / 1000);
        }
    }

    /** The checks SearchExtras.top makes on every keystroke. */
    static void quickAnswers() {
        String[] queries = {"12*3", "80+15%", "(1+2)*3^2-4/5", "0.1+0.2", "5m", "1h 30m", "+1 555 0100"};
        for (int i = 0; i < 2000; i++) for (String x : queries) answer(x);
        long s = System.nanoTime();
        for (int i = 0; i < 2000; i++) for (String x : queries) answer(x);
        System.out.printf("calculator + timer + phone checks: %.1f us per query%n",
                (System.nanoTime() - s) / 1000.0 / (2000 * queries.length));
    }

    static void answer(String q) {
        Calculator.compute(q);
        Calculator.timerSeconds(q);
        Calculator.isPhoneNumber(q);
    }

    /** Tracing an icon Arcticons doesn't cover (128 px; 96 px in animation-free mode). */
    static void tracing(Random rnd) {
        for (int n : new int[]{128, 96}) {
            int[] px = icon(n);
            for (int i = 0; i < 20; i++) LineArt.trace(px, n, LineArt.COLOR);
            int reps = 50;
            long s = System.nanoTime();
            for (int i = 0; i < reps; i++) LineArt.trace(px, n, LineArt.COLOR);
            System.out.printf("trace one %d px colour icon: %.2f ms%n", n, (System.nanoTime() - s) / 1e6 / reps);
        }
    }

    /** What DrawerAdapter.rank does for one keystroke: match, score and sort. Returns the hit count. */
    static int search(String q, String[] folded, int[] counts, double[] ages) {
        FuzzyScore fs = new FuzzyScore(FuzzyScore.foldQuery(q));
        if (fs.isEmpty()) return 0;
        boolean oneLetter = FuzzyScore.foldQuery(q).length() == 1;
        ArrayList<long[]> out = new ArrayList<>();
        for (int i = 0; i < folded.length; i++) {
            String f = folded[i];
            if (!fs.match(f)) continue;
            int first = fs.indices.get(0);
            boolean wordStart = first == 0 || f.charAt(first - 1) == ' ';
            if (oneLetter && !wordStart) continue;
            int score = fs.score + (first == 0 ? 25 : 0) + (int) boost(counts[i], ages[i]);
            int[] matched = new int[fs.indices.size()]; // Hit copies the matched positions too
            for (int k = 0; k < matched.length; k++) matched[k] = fs.indices.get(k);
            out.add(new long[]{score, i});
        }
        Collections.sort(out, new Comparator<long[]>() {
            @Override
            public int compare(long[] x, long[] y) {
                return Long.compare(y[0], x[0]);
            }
        });
        return out.size();
    }

    /** The same formula as Usage.boost, without needing stored counts. */
    static double boost(int count, double ageDays) {
        double freq = Math.min(30, 10 * Math.log(1 + count) / Math.log(2));
        double recency = 1 / (1 + ageDays / 7);
        return Math.round(freq * (0.5 + 0.5 * recency) + 15 * recency);
    }

    /** n app names, from the icon names in the Arcticons table ("google_maps" becomes "Google Maps"). */
    static List<String> labels(int n) throws Exception {
        TreeSet<String> names = new TreeSet<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(new FileInputStream(TABLE)), "UTF-8"));
        try {
            for (String line; (line = r.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab < 0) continue;
                String icon = line.substring(tab + 1);
                if (icon.startsWith("@") || icon.startsWith("letter_")) continue;
                StringBuilder b = new StringBuilder();
                for (String w : icon.split("_")) {
                    if (w.length() > 0) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
                }
                names.add(b.toString().trim());
            }
        } finally {
            r.close();
        }
        List<String> all = new ArrayList<>(names);
        Collections.shuffle(all, new Random(42));
        return all.subList(0, n);
    }

    /** A colourful icon: a round plate, a white disc, a red bar and a shaded corner. */
    static int[] icon(int n) {
        int[] px = new int[n * n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int dx = x - n / 2, dy = y - n / 2, c = 0;
                if (dx * dx + dy * dy < (n * 0.46) * (n * 0.46)) c = 0xff1e88e5;
                if (dx * dx + dy * dy < (n * 0.25) * (n * 0.25)) c = 0xffffffff;
                if (Math.abs(dx) < n / 20 && Math.abs(dy) < n / 3) c = 0xffe53935;
                if (x > n * 0.6 && y > n * 0.6 && x + y < n * 1.5) c = 0xff000000 | ((x * 2 & 0xff) << 8) | 0x30;
                px[y * n + x] = c;
            }
        }
        return px;
    }
}
