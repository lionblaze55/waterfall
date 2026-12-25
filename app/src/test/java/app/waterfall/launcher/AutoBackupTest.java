/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which changes are worth a new automatic backup, and how backups are listed. */
public class AutoBackupTest {
    @Test
    public void settingsAndFavoritesTriggerABackup() {
        for (String key : new String[]{"favorites", Prefs.DIM, Prefs.TEMP_UNIT}) {
            assertTrue(key, AutoBackup.worthBackingUp(key));
        }
    }

    @Test
    public void bookkeepingDoesNotTriggerABackup() {
        for (String key : new String[]{Prefs.USAGE, Prefs.BACKUP_LAST, "widgets", Prefs.WEATHER, Prefs.WEATHER_SEEN}) {
            assertFalse(key, AutoBackup.worthBackingUp(key));
        }
    }

    @Test
    public void fileNamesAreShownAsDates() {
        assertEquals("2026-12-10 21:56", AutoBackup.prettyName("waterfall-backup-2026-12-10_215630.json"));
    }
}
