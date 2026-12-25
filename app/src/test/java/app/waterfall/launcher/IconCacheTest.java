/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** How much memory icons may use: an eighth of the app's allowance, between 8 and 32 MB. */
public class IconCacheTest {
    @Test
    public void cacheFollowsThePhonesMemory() {
        assertEquals("roomy phone", 32, IconCache.cacheMb(512));
        assertEquals("ordinary phone", 24, IconCache.cacheMb(192));
        assertEquals("tiny phone", 8, IconCache.cacheMb(48));
    }
}
