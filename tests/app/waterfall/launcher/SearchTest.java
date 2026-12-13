/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.math.BigDecimal;

/** Desktop-JVM checks for the search logic ported from KISS. Run with tests/run.sh. */
public class SearchTest {
    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    static int score(String q, String label) {
        FuzzyScore f = new FuzzyScore(FuzzyScore.foldQuery(q));
        return f.match(FuzzyScore.fold(label)) ? f.score : Integer.MIN_VALUE;
    }

    static String calc(String q) {
        BigDecimal v = Calculator.compute(q);
        return v == null ? "null" : Calculator.format(v);
    }

    public static void main(String[] a) {
        // fuzzy matching and ranking
        check("fold keeps length", FuzzyScore.fold("F-Droid Café").length(), "F-Droid Café".length());
        check("fold", FuzzyScore.fold("F-Droid Café"), "F Droid Cafe");
        check("foldQuery", FuzzyScore.foldQuery("F-Droïd"), "fdroid");
        check("fdroid matches F-Droid", score("fdroid", "F-Droid") > 0, true);
        check("gm matches Google Maps", score("gm", "Google Maps") > Integer.MIN_VALUE, true);
        check("no match", score("xyz", "Google Maps"), Integer.MIN_VALUE);
        check("prefix beats middle", score("map", "Maps") > score("map", "Google Maps"), true);
        check("cafe matches Café", score("cafe", "Café Finder") > 0, true);
        FuzzyScore f = new FuzzyScore("gm");
        f.match(FuzzyScore.fold("Google Maps"));
        check("highlight indices", f.indices, "[0, 7]");

        // calculator
        check("12*3", calc("12*3"), "36");
        check("2+3*4", calc("2 + 3 * 4"), "14");
        check("(2+3)*4", calc("(2+3)*4"), "20");
        check("2^10", calc("2^10"), "1024");
        check("10/4", calc("10/4"), "2.5");
        check("1/3", calc("1/3"), "0.3333333333333333");
        check("80+15%", calc("80+15%"), "92");
        check("-5+2", calc("-5+2"), "-3");
        check("1,5*2", calc("1,5*2"), "3");
        check("plain number is not math", calc("12345"), "null");
        check("unbalanced", calc("(2+3"), "null");
        check("div by zero", calc("1/0"), "null");
        check("text is not math", calc("maps"), "null");

        // timers and phone numbers
        check("timer 5m", Calculator.timerSeconds("5m"), 300);
        check("timer 1h 30m", Calculator.timerSeconds("1h 30m"), 5400);
        check("timer 45s", Calculator.timerSeconds("45 s"), 45);
        check("timer 2 min", Calculator.timerSeconds("2 min"), 120);
        check("timer words", Calculator.timerSeconds("maps"), -1);
        check("timer bare number", Calculator.timerSeconds("5"), -1);
        check("phone", Calculator.isPhoneNumber("+1 555 123 4567"), true);
        check("phone mmi", Calculator.isPhoneNumber("*#06#"), true);
        check("phone not math", Calculator.isPhoneNumber("12*3+4"), false);
        check("phone not text", Calculator.isPhoneNumber("signal"), false);

        // usage ranking
        PrefsTest.Mem store = new PrefsTest.Mem();
        final java.util.ArrayList<Runnable> queued = new java.util.ArrayList<>();
        java.util.concurrent.Executor later = new java.util.concurrent.Executor() {
            public void execute(Runnable r) {
                queued.add(r);
            }
        };
        Usage u = new Usage(store, later);
        long now = 1_000_000_000_000L;
        check("unused boost", u.boost("a", now), 0);
        for (int i = 0; i < 20; i++) u.record("a", now);
        u.record("b", now - 60L * 24 * 3600 * 1000);
        check("frequent+recent beats old", u.boost("a", now) > u.boost("b", now), true);
        check("boost capped", u.boost("a", now) <= 45, true);
        // saves wait for the writer; run in order, the last one leaves the latest counts
        check("saved in the background", store.getString(Prefs.USAGE, "none"), "none");
        for (Runnable r : queued) r.run();
        queued.clear();
        Usage reread = new Usage(store, later);
        check("written", reread.boost("a", now) + "/" + reread.boost("b", now),
                u.boost("a", now) + "/" + u.boost("b", now));
        u.clear();
        check("cleared", u.boost("a", now), 0);

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
