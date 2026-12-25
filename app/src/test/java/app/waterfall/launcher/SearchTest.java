/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** Which apps a search finds, and in what order (ported from KISS). */
public class SearchTest {
    private static final int NO_MATCH = Integer.MIN_VALUE;

    private static int score(String query, String label) {
        FuzzyScore f = new FuzzyScore(FuzzyScore.foldQuery(query));
        return f.match(FuzzyScore.fold(label)) ? f.score : NO_MATCH;
    }

    @Test
    public void accentsAndDashesAreIgnored() {
        assertEquals("F Droid Cafe", FuzzyScore.fold("F-Droid Caf\u00e9"));
        assertEquals("fdroid", FuzzyScore.foldQuery("F-Dro\u00efd"));
        assertTrue(score("fdroid", "F-Droid") > 0);
        assertTrue(score("cafe", "Caf\u00e9 Finder") > 0);
    }

    @Test
    public void foldingKeepsTheLength() {
        // Highlighting uses positions in the folded text to colour the original label.
        String label = "F-Droid Caf\u00e9";
        assertEquals(label.length(), FuzzyScore.fold(label).length());
    }

    @Test
    public void initialsMatch() {
        assertTrue(score("gm", "Google Maps") > NO_MATCH);
        FuzzyScore f = new FuzzyScore("gm");
        f.match(FuzzyScore.fold("Google Maps"));
        assertEquals("letters to highlight", Arrays.asList(0, 7), f.indices);
    }

    @Test
    public void otherLettersDoNotMatch() {
        assertEquals(NO_MATCH, score("xyz", "Google Maps"));
    }

    @Test
    public void aMatchAtTheStartComesFirst() {
        assertTrue(score("map", "Maps") > score("map", "Google Maps"));
    }

    @Test
    public void appNamesSortWithoutAccentsOrSpaces() {
        assertEquals("ECOUTEURS", AppEntry.norm("  \u00c9couteurs "));
    }
}
