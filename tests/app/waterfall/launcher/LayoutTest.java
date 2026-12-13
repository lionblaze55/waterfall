/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.util.ArrayList;
import java.util.Arrays;

/** Desktop-JVM checks for the home block order and the reset options. Run with tests/run.sh. */
public class LayoutTest {
    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    static Prefs.Widget widget(int id) {
        Prefs.Widget w = new Prefs.Widget();
        w.id = id;
        w.heightDp = 120;
        return w;
    }

    public static void main(String[] a) throws Exception {
        PrefsTest.Mem mem = new PrefsTest.Mem();
        Prefs p = new Prefs(mem);
        check("default order", p.layout(), "[clock, date, glance, media]");

        p.widgets.add(widget(7));
        p.widgets.add(widget(9));
        p.saveWidgets();
        check("new widgets are appended", p.layout(), "[clock, date, glance, media, w:7, w:9]");

        // widget 9 moved above the clock, media moved to the very bottom
        p.saveLayout(new ArrayList<>(Arrays.asList("w:9", "clock", "date", "glance", "w:7", "media")));
        check("custom order kept", p.layout(), "[w:9, clock, date, glance, w:7, media]");

        p.widgets.remove(0); // widget 7 removed
        p.saveWidgets();
        check("removed widget dropped", p.layout(), "[w:9, clock, date, glance, media]");

        p.saveLayout(new ArrayList<>(Arrays.asList("w:9", "media", "bogus", "clock")));
        check("missing built-ins restored, junk dropped", p.layout(), "[w:9, date, glance, media, clock]");

        p.resetLayout();
        check("reset layout", p.layout(), "[clock, date, glance, media, w:9]");

        p.addFavorite("A");
        p.hidden.add("H");
        p.saveHidden();
        p.put(Prefs.DIM, 60);
        p.put(Prefs.DRAWER_LAYOUT, "grid");
        p.put(Prefs.SHOW_CLOCK, false);
        p.saveLayout(new ArrayList<>(Arrays.asList("media", "clock")));
        p.sp.edit().putString(Prefs.BACKUP_URI, "content://folder").putString(Prefs.BACKUP_FREQ, "daily").apply();
        p.resetSettings();
        check("reset: options back to defaults", p.i(Prefs.DIM, 20) + " " + p.s(Prefs.DRAWER_LAYOUT, "list") + " "
                + p.b(Prefs.SHOW_CLOCK, true), "20 list true");
        check("reset: layout back to default", p.layout(), "[clock, date, glance, media, w:9]");
        check("reset: favorites kept", p.isFavorite("A"), true);
        check("reset: hidden apps kept", p.hidden.contains("H"), true);
        check("reset: widgets kept", p.widgets.size(), 1);
        check("reset: backup folder and schedule kept", p.s(Prefs.BACKUP_URI, "") + " " + p.s(Prefs.BACKUP_FREQ, ""),
                "content://folder daily");

        // icon memory cache: 32 MB on roomy phones, an eighth of the allowance on others, never under 8
        check("icon cache sizes", IconCache.cacheMb(512) + "/" + IconCache.cacheMb(192) + "/" + IconCache.cacheMb(48),
                "32/24/8");

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
