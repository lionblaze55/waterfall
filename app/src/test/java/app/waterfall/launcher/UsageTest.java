/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;

/** The search boost for apps that are opened often and recently. */
public class UsageTest {
    private static final long NOW = 1_000_000_000_000L, DAY = 24L * 3600 * 1000;

    private final MemoryPrefs storage = new MemoryPrefs();
    /** Saves that are waiting for the background thread; tests run them by hand. */
    private final ArrayList<Runnable> waiting = new ArrayList<>();
    private final Usage usage = new Usage(storage, waiting::add);

    @Test
    public void anUnusedAppHasNoBoost() {
        assertEquals(0, usage.boost("a", NOW));
    }

    @Test
    public void oftenAndRecentBeatsOnceLongAgo() {
        for (int i = 0; i < 20; i++) usage.record("a", NOW);
        usage.record("b", NOW - 60 * DAY);
        assertTrue(usage.boost("a", NOW) > usage.boost("b", NOW));
        assertTrue("the boost has a limit", usage.boost("a", NOW) <= 45);
    }

    @Test
    public void countsAreSavedInTheBackground() {
        for (int i = 0; i < 20; i++) usage.record("a", NOW);
        usage.record("b", NOW - 60 * DAY);
        assertEquals("nothing is written straight away", "none", storage.getString(Prefs.USAGE, "none"));

        for (Runnable save : waiting) save.run();
        Usage reread = new Usage(storage, waiting::add);
        assertEquals(usage.boost("a", NOW), reread.boost("a", NOW));
        assertEquals(usage.boost("b", NOW), reread.boost("b", NOW));
    }

    @Test
    public void clearForgetsEverything() {
        usage.record("a", NOW);
        usage.clear();
        assertEquals(0, usage.boost("a", NOW));
    }
}
