/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The order of the blocks on the home screen, and what "Reset settings" keeps. */
public class LayoutTest {
    private Prefs prefs;

    /** Every test starts with two widgets, 7 and 9. */
    @Before
    public void addWidgets() {
        prefs = new Prefs(new MemoryPrefs());
        prefs.widgets.add(widget(7));
        prefs.widgets.add(widget(9));
        prefs.saveWidgets();
    }

    private static Prefs.Widget widget(int id) {
        Prefs.Widget w = new Prefs.Widget();
        w.id = id;
        w.heightDp = 120;
        return w;
    }

    private void saveLayout(String... blocks) {
        prefs.saveLayout(new ArrayList<>(Arrays.asList(blocks)));
    }

    private void assertLayout(String... blocks) {
        List<String> want = Arrays.asList(blocks);
        assertEquals(want, new ArrayList<>(prefs.layout()));
    }

    @Test
    public void newWidgetsGoBelowTheBuiltInBlocks() {
        assertLayout("clock", "date", "glance", "media", "w:7", "w:9");
    }

    @Test
    public void aChosenOrderIsKept() {
        saveLayout("w:9", "clock", "date", "glance", "w:7", "media");
        assertLayout("w:9", "clock", "date", "glance", "w:7", "media");
    }

    @Test
    public void aRemovedWidgetLeavesTheLayout() {
        saveLayout("w:9", "clock", "date", "glance", "w:7", "media");
        prefs.widgets.remove(0); // widget 7
        prefs.saveWidgets();
        assertLayout("w:9", "clock", "date", "glance", "media");
    }

    @Test
    public void missingBlocksComeBackAndUnknownOnesAreDropped() {
        prefs.widgets.remove(0); // widget 7
        prefs.saveWidgets();
        saveLayout("w:9", "media", "bogus", "clock");
        assertLayout("w:9", "date", "glance", "media", "clock");
    }

    @Test
    public void resetLayoutPutsWidgetsLast() {
        saveLayout("w:9", "media", "w:7", "clock", "date", "glance");
        prefs.resetLayout();
        assertLayout("clock", "date", "glance", "media", "w:7", "w:9");
    }

    @Test
    public void resetSettingsKeepsWhatThePersonMade() {
        prefs.addFavorite("A");
        prefs.hidden.add("H");
        prefs.saveHidden();
        prefs.put(Prefs.DIM, 60);
        prefs.put(Prefs.DRAWER_LAYOUT, "grid");
        prefs.put(Prefs.SHOW_CLOCK, false);
        saveLayout("media", "clock");
        prefs.sp.edit().putString(Prefs.BACKUP_URI, "content://folder").putString(Prefs.BACKUP_FREQ, "daily").apply();

        prefs.resetSettings();

        assertEquals("options go back to their defaults", 20, prefs.i(Prefs.DIM, 20));
        assertEquals("list", prefs.s(Prefs.DRAWER_LAYOUT, "list"));
        assertTrue(prefs.b(Prefs.SHOW_CLOCK, true));
        assertLayout("clock", "date", "glance", "media", "w:7", "w:9");

        assertTrue("favorites stay", prefs.isFavorite("A"));
        assertTrue("hidden apps stay", prefs.hidden.contains("H"));
        assertEquals("widgets stay", 2, prefs.widgets.size());
        assertEquals("the backup folder stays", "content://folder", prefs.s(Prefs.BACKUP_URI, ""));
        assertEquals("the backup schedule stays", "daily", prefs.s(Prefs.BACKUP_FREQ, ""));
    }
}
