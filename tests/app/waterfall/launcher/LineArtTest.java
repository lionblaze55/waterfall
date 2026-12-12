/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

/** Desktop-JVM checks for the line-icon tracer and backup bookkeeping. Run with tests/run.sh. */
public class LineArtTest {
    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    public static void main(String[] a) throws Exception {
        int n = 128;
        int[] empty = new int[n * n];
        check("empty icon -> nothing (letter fallback)", LineArt.trace(empty, n, LineArt.COLOR).isEmpty(), true);

        int[] disk = new int[n * n];
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                if (Math.hypot(x - 64, y - 64) < 40) disk[y * n + x] = 0xFF2266DD;
        LineArt.Result r = LineArt.trace(disk, n, LineArt.COLOR);
        check("disk -> one closed outline", r.lines.size() + " " + r.closed, "1 [true]");
        long span = Math.round(r.maxX - r.minX);
        check("disk outline spans the disk", span >= 76 && span <= 82, true);

        int[] bar = new int[n * n];
        for (int y = 60; y < 66; y++) for (int x = 20; x < 108; x++) bar[y * n + x] = 0xFF000000 | 0xEE3333;
        r = LineArt.trace(bar, n, LineArt.COLOR);
        check("thin bar -> one open centre line", r.lines.size() + " " + r.closed, "1 [false]");

        // a blue plate with a darker shadow half and a white square: plate silhouette + square only
        int[] plate = new int[n * n];
        for (int y = 4; y < 124; y++)
            for (int x = 4; x < 124; x++) {
                int c = x + y > 128 ? 0xFF1A4FA0 : 0xFF2E7BE6; // shadow: same hue, darker
                if (x > 44 && x < 84 && y > 44 && y < 84) c = 0xFFFFFFFF;
                plate[y * n + x] = c;
            }
        r = LineArt.trace(plate, n, LineArt.COLOR);
        check("plate + shadow + square -> 2 outlines (silhouette, square)", r.lines.size(), 2);

        int[] mono = disk.clone();
        r = LineArt.trace(mono, n, LineArt.MONO);
        check("mono layer traced", r.lines.size(), 1);

        // backups: change detection ignores usage counts and backup bookkeeping
        check("usage changes don't trigger backups", AutoBackup.worthBackingUp("usage"), false);
        check("backup state doesn't trigger backups", AutoBackup.worthBackingUp("backup_last"), false);
        check("favorites trigger backups", AutoBackup.worthBackingUp("favorites"), true);
        check("pretty name", AutoBackup.prettyName("waterfall-backup-2026-12-10_215630.json"), "2026-12-10 21:56");

        PrefsTest.Mem m = new PrefsTest.Mem();
        Prefs p = new Prefs(m);
        p.addFavorite("A");
        p.put(Prefs.DIM, 30);
        p.sp.edit().putString(Prefs.BACKUP_URI, "content://x").putString("usage", "{\"A\":[1,2]}").apply();
        String full = p.exportJson(), lean = p.exportJson(false);
        check("export is stable", full.equals(p.exportJson()), true);
        check("backup folder never exported", full.contains("backup_uri"), false);
        check("full export keeps usage", full.contains("usage"), true);
        check("change hash ignores usage", lean.contains("usage"), false);
        p.sp.edit().putString("usage", "{\"A\":[9,9]}").apply();
        check("usage-only change leaves hash alone", lean.equals(p.exportJson(false)), true);
        Prefs q = new Prefs(new PrefsTest.Mem());
        q.importJson(full);
        check("restore keeps own backup folder unset", q.s(Prefs.BACKUP_URI, "none"), "none");

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
