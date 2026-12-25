/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The update check: comparing versions, when to look, and reading GitHub's answer. */
public class UpdatesTest {
    @Test
    public void comparesVersionsByNumber() {
        assertTrue(Updates.newer("1.8.2", "1.8.1"));
        assertFalse("same", Updates.newer("1.8.1", "1.8.1"));
        assertFalse("older", Updates.newer("1.8.0", "1.8.1"));
        assertTrue("ten comes after nine", Updates.newer("1.10.0", "1.9.2"));
        assertFalse("a missing part counts as 0", Updates.newer("1.9", "1.9.0"));
        assertTrue(Updates.newer("1.9.1", "1.9"));
        assertFalse("debug builds", Updates.newer("1.8.1", "1.8.1-debug"));
    }

    @Test
    public void looksOnceADay() {
        long day = Updates.EVERY_MS, now = 9 * day;
        assertTrue("never looked", Updates.due(0, now));
        assertFalse("an hour ago", Updates.due(now - day / 24, now));
        assertTrue("a day ago", Updates.due(now - day, now));
        assertTrue("the clock was set back", Updates.due(now + day, now));
    }

    @Test
    public void readsARelease() throws Exception {
        // Shaped like the ones tools/release_notes.py writes.
        Updates.Release r = Updates.parse("{\"tag_name\":\"v1.9.0\",\"html_url\":\"https://x/page\","
                + "\"body\":\"Steadier alphabet.\\r\\n\\r\\n- **Faster:** icons load sooner.\\r\\n"
                + "- Fixed `5m` timers.\\r\\n\\r\\n"
                + "Install **Waterfall-1.9.0.apk** below. It updates earlier versions in place.\\r\\n\\r\\n"
                + "SHA-256: `abc`\","
                + "\"assets\":[{\"name\":\"Waterfall-1.9.0.apk.sha256\",\"browser_download_url\":\"https://x/sha\"},"
                + "{\"name\":\"Waterfall-1.9.0.apk\",\"browser_download_url\":\"https://x/apk\"}]}");
        assertEquals("1.9.0", r.version);
        assertEquals("the APK, not its checksum", "https://x/apk", r.apk);
        assertEquals("plain text, without the install lines",
                "Steadier alphabet.\n\n\u2022 Faster: icons load sooner.\n\u2022 Fixed 5m timers.", r.notes);
    }

    @Test
    public void readsAReleaseWithNothingAttached() throws Exception {
        Updates.Release r = Updates.parse("{\"tag_name\":\"v2.0\",\"html_url\":\"https://x/page\"}");
        assertNull(r.apk);
        assertEquals("https://x/page", r.page);
        assertEquals("", r.notes);
    }
}
