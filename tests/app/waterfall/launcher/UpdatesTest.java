/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

/**
 * Desktop-JVM checks for the update check: comparing versions and reading GitHub's answer, with a
 * release shaped like the ones tools/release_notes.py writes. Run with tests/run.sh.
 */
public class UpdatesTest {
    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    public static void main(String[] a) throws Exception {
        check("newer patch", Updates.newer("1.8.2", "1.8.1"), true);
        check("same version", Updates.newer("1.8.1", "1.8.1"), false);
        check("older", Updates.newer("1.8.0", "1.8.1"), false);
        check("1.10 is newer than 1.9", Updates.newer("1.10.0", "1.9.2"), true);
        check("missing part counts as 0", Updates.newer("1.9", "1.9.0") + " " + Updates.newer("1.9.1", "1.9"),
                "false true");
        check("debug builds compare by number", Updates.newer("1.8.1", "1.8.1-debug"), false);

        long day = Updates.EVERY_MS;
        check("due: never, an hour ago, a day ago, clock set back", Updates.due(0, 9 * day) + " "
                + Updates.due(9 * day, 9 * day + day / 24) + " " + Updates.due(8 * day, 9 * day) + " "
                + Updates.due(10 * day, 9 * day), "true false true true");

        String json = "{\"tag_name\":\"v1.9.0\",\"html_url\":\"https://x/page\","
                + "\"body\":\"Steadier alphabet.\\r\\n\\r\\n- **Faster:** icons load sooner.\\r\\n"
                + "- Fixed `5m` timers.\\r\\n\\r\\n"
                + "Install **Waterfall-1.9.0.apk** below. It updates earlier versions in place.\\r\\n\\r\\n"
                + "SHA-256: `abc`\","
                + "\"assets\":[{\"name\":\"Waterfall-1.9.0.apk.sha256\",\"browser_download_url\":\"https://x/sha\"},"
                + "{\"name\":\"Waterfall-1.9.0.apk\",\"browser_download_url\":\"https://x/apk\"}]}";
        Updates.Release r = Updates.parse(json);
        check("version without the v", r.version, "1.9.0");
        check("downloads the APK, not the checksum", r.apk, "https://x/apk");
        check("notes are plain text without the install lines", r.notes,
                "Steadier alphabet.\n\n\u2022 Faster: icons load sooner.\n\u2022 Fixed 5m timers.");
        Updates.Release bare = Updates.parse("{\"tag_name\":\"v2.0\",\"html_url\":\"https://x/page\"}");
        check("no APK: the release page", bare.apk + " " + bare.page + " [" + bare.notes + "]",
                "null https://x/page []");

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
