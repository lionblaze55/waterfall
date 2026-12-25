/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

/** Favorites, folders, and saving settings to a file and reading them back. */
public class PrefsTest {
    private final MemoryPrefs storage = new MemoryPrefs();
    private Prefs prefs;

    /** Every test starts with five favorites: A B C D E. */
    @Before
    public void addFavorites() {
        prefs = new Prefs(storage);
        for (String app : new String[]{"A", "B", "C", "D", "E"}) prefs.addFavorite(app);
    }

    /** The favorites as text: apps by key, folders as [name:[apps]]. */
    private static String favorites(Prefs p) {
        StringBuilder b = new StringBuilder();
        for (Prefs.Fav f : p.favs) {
            b.append(f.isFolder() ? "[" + f.name + ":" + f.apps + "]" : f.app).append(" ");
        }
        return b.toString().trim();
    }

    @Test
    public void addingAFavoriteTwiceKeepsOne() {
        prefs.addFavorite("B");
        assertEquals("A B C D E", favorites(prefs));
    }

    @Test
    public void favoritesMoveBeforeOrAfterAnother() {
        prefs.moveFav(prefs.favs.get(0), prefs.favs.get(2), true);
        assertEquals("A after C", "B C A D E", favorites(prefs));
        prefs.moveFav(prefs.favs.get(4), prefs.favs.get(0), false);
        assertEquals("E before B", "E B C A D", favorites(prefs));
    }

    @Test
    public void foldersTakeTheirFirstAppsPlace() {
        Prefs.Fav folder = prefs.newFolder("Fun", "C");
        assertEquals("A B [Fun:[C]] D E", favorites(prefs));
        prefs.moveToFolder("D", folder);
        assertEquals("A B [Fun:[C, D]] E", favorites(prefs));
        assertTrue("an app in a folder is still a favorite", prefs.isFavorite("D"));
        assertEquals("Fun", prefs.folderOf("D").name);
    }

    @Test
    public void appsLeaveAFolderToJustBelowIt() {
        Prefs.Fav folder = prefs.newFolder("Fun", "C");
        prefs.moveToFolder("D", folder);
        prefs.removeFromFolder("C", folder);
        assertEquals("A B [Fun:[D]] C E", favorites(prefs));
    }

    @Test
    public void deletingAFolderKeepsItsApps() {
        Prefs.Fav folder = prefs.newFolder("Fun", "C");
        prefs.moveToFolder("D", folder);
        prefs.deleteFolder(folder);
        assertEquals("A B C D E", favorites(prefs));
    }

    @Test
    public void removingAFavorite() {
        prefs.removeFavorite("B");
        assertEquals("A C D E", favorites(prefs));
    }

    @Test
    public void favoritesSurviveARestart() {
        prefs.newFolder("Fun", "C");
        assertEquals("A B [Fun:[C]] D E", favorites(new Prefs(storage)));
    }

    // ---- saving to a file ---------------------------------------------------------------------------

    @Test
    public void importRestoresWhatExportSaved() throws Exception {
        prefs.newFolder("Fun", "C");
        prefs.hidden.add("Z");
        prefs.saveHidden();
        prefs.renames.put("A", "Alpha");
        prefs.saveRenames();
        prefs.put(Prefs.DIM, 40);
        prefs.put(Prefs.MIRROR, true);
        prefs.put(Prefs.FONT, "serif");

        Prefs other = new Prefs(new MemoryPrefs());
        other.importJson(prefs.exportJson());
        assertEquals("A B [Fun:[C]] D E", favorites(other));
        assertTrue(other.hidden.contains("Z"));
        assertEquals("Alpha", other.renames.get("A"));
        assertEquals(40, other.i(Prefs.DIM, 0));
        assertTrue(other.b(Prefs.MIRROR, false));
        assertEquals("serif", other.s(Prefs.FONT, ""));
    }

    @Test
    public void importRejectsOtherFiles() {
        assertThrows(Exception.class, () -> prefs.importJson("{\"x\":1}"));
    }

    @Test
    public void exportLeavesOutWhatOnlyMakesSenseOnThisPhone() throws Exception {
        prefs.put(Prefs.BACKUP_KEEP, 9);
        prefs.put(Prefs.PENDING_WIDGET, 7);
        prefs.sp.edit().putString(Prefs.BACKUP_URI, "content://x").apply();
        String json = prefs.exportJson();
        assertFalse(json.contains("backup_keep"));
        assertFalse(json.contains("pending_widget"));
        assertFalse(json.contains("backup_uri"));
    }

    @Test
    public void importIgnoresWhatOnlyMakesSenseOnAnotherPhone() throws Exception {
        Prefs other = new Prefs(new MemoryPrefs());
        other.importJson("{\"waterfall_backup\":1,\"values\":{"
                + "\"backup_keep\":{\"t\":\"i\",\"v\":3},"
                + "\"widgets\":{\"t\":\"s\",\"v\":\"[{\\\"id\\\":5}]\"},"
                + "\"dim\":{\"t\":\"i\",\"v\":20}}}");
        assertEquals("backup settings", -1, other.i(Prefs.BACKUP_KEEP, -1));
        assertEquals("widgets", 0, other.widgets.size());
        assertEquals("ordinary settings still come in", 20, other.i(Prefs.DIM, 0));
    }

    @Test
    public void usageCountsCanBeLeftOutOfAnExport() throws Exception {
        prefs.sp.edit().putString(Prefs.USAGE, "{\"A\":[1,2]}").apply();
        assertTrue(prefs.exportJson().contains("\"usage\""));
        String without = prefs.exportJson(false);
        assertFalse(without.contains("\"usage\""));
        prefs.sp.edit().putString(Prefs.USAGE, "{\"A\":[9,9]}").apply();
        assertEquals("opening apps doesn't change it", without, prefs.exportJson(false));
    }
}
