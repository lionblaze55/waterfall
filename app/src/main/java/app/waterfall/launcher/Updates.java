/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Checking GitHub for a newer version. This is the only thing Waterfall uses the internet for.
 *
 * <p>A check is one request to GitHub's API for the latest release. It sends nothing about you or
 * your phone beyond what any web request does (your IP address and "Waterfall" as the app name).
 *
 * <ul>
 *   <li>The home screen checks by itself once a day ({@link #EVERY_MS}), and only while the
 *       update popup is on. If there is a new version it shows the popup: the release notes from
 *       GitHub, Update, Later (asks again the next day) and "Don't show again". Update downloads
 *       and installs it ({@link UpdateInstaller}).</li>
 *   <li>"Don't show again" turns the popup off. From then on Waterfall never checks by itself;
 *       Settings → Updates can check by hand and turn the popup back on.</li>
 * </ul>
 */
final class Updates {
    private Updates() {
    }

    /** GitHub's API address for the newest published release. */
    static final String LATEST = "https://api.github.com/repos/lionblaze55/waterfall/releases/latest";
    /** Automatic checks are at least this far apart. */
    static final long EVERY_MS = 24L * 60 * 60 * 1000;
    /** After an automatic check fails (no connection, say), wait this long before the next try. */
    static final long RETRY_MS = 60L * 60 * 1000;

    /** A new version found while the home screen wasn't in front; shown when it next is. */
    private static Release waiting;
    /** When the last automatic check started, in time since the phone booted. */
    private static long triedAt = -RETRY_MS;

    /** A release as GitHub describes it. */
    static final class Release {
        final String version;
        /** The release notes, tidied for a plain-text popup (see {@link #notes}). */
        final String notes;
        /** The APK's address, or null if the release has none. */
        final String apk;
        /** The release's page on GitHub. */
        final String page;

        Release(String version, String notes, String apk, String page) {
            this.version = version;
            this.notes = notes;
            this.apk = apk;
            this.page = page;
        }
    }

    /** Receives the result of a check, on the main thread: a release, or an error message. */
    interface Result {
        void done(Release latest, String error);
    }

    // ---- pure logic (tested in UpdatesTest) ------------------------------------------------

    /** Reads GitHub's answer: the tag ("v1.9.0"), the notes and the APK attached to the release. */
    static Release parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        String version = o.getString("tag_name").replaceFirst("^v", "");
        String apk = null, page = o.optString("html_url", "https://github.com/lionblaze55/waterfall/releases/latest");
        JSONArray assets = o.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (a.optString("name").endsWith(".apk")) apk = a.getString("browser_download_url");
        }
        return new Release(version, notes(o.optString("body")), apk, page);
    }

    /** True if version {@code latest} is newer than {@code current}, comparing 1.10.0 > 1.9.2. */
    static boolean newer(String latest, String current) {
        String[] a = latest.split("[.-]"), b = current.split("[.-]");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? number(a[i]) : 0, y = i < b.length ? number(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    /** True if a day has passed since the last check, or the clock was set back since then. */
    static boolean due(long last, long now) {
        return now < last || now - last >= EVERY_MS;
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0; // "debug" and the like count as 0
        }
    }

    /**
     * Turns release notes into plain text for the popup: drops the install line and checksum
     * that tools/release_notes.py adds at the end, Markdown's ** and backticks, and turns "- "
     * bullets into "• ".
     */
    static String notes(String body) {
        StringBuilder out = new StringBuilder();
        for (String line : body.replace("\r", "").split("\n")) {
            if (line.startsWith("Install **") || line.startsWith("SHA-256")) break;
            line = line.replace("**", "").replace("`", "");
            if (line.startsWith("- ")) line = "\u2022 " + line.substring(2);
            out.append(line).append('\n');
        }
        return out.toString().trim();
    }

    // ---- checking -------------------------------------------------------------------------

    /** Opens an address on GitHub, or throws if it doesn't answer with the content. Blocks. */
    static HttpURLConnection connect(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "Waterfall"); // GitHub requires one
        if (c.getResponseCode() != 200) {
            c.disconnect();
            throw new IOException("GitHub answered " + c.getResponseCode());
        }
        return c;
    }

    /** Asks GitHub for the latest release. Blocks, so only call it off the main thread. */
    static Release fetch() throws IOException, JSONException {
        HttpURLConnection c = connect(LATEST);
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) bytes.write(buf, 0, n);
            return parse(bytes.toString("UTF-8"));
        } finally {
            c.disconnect();
        }
    }

    /** This copy's version, such as "1.8.1". */
    static String appVersion(WaterfallApp app) {
        try {
            return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    /**
     * Checks in the background and reports back on the main thread. It gets a thread of its own
     * because a bad connection can take half a minute to give up, and the shared {@code app.io}
     * threads have icons to load.
     */
    static void check(final WaterfallApp app, final Result result) {
        WaterfallApp.background("waterfall-net").newThread(new Runnable() {
            @Override
            public void run() {
                Release latest = null;
                String error = null;
                try {
                    latest = fetch();
                    // Written directly so the home screen doesn't rebuild for it (see Prefs.version).
                    app.prefs.sp.edit().putLong(Prefs.UPDATE_CHECKED, System.currentTimeMillis()).apply();
                } catch (Exception e) {
                    error = "Couldn't check for updates. Check your connection, or try again later.";
                }
                final Release r = latest;
                final String err = error;
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        result.done(r, err);
                    }
                });
            }
        }).start();
    }

    /**
     * The automatic check, run whenever the home screen comes to the front: once a day, and only
     * while the popup is on.
     */
    static void checkIfDue(final HomeActivity home) {
        final WaterfallApp app = home.app;
        if (!app.prefs.b(Prefs.UPDATE_POPUP, true) || !app.prefs.b(Prefs.SETUP_DONE, false)) return;
        if (waiting != null) {
            offer(home);
            return;
        }
        long sinceBoot = SystemClock.elapsedRealtime();
        if (!due(app.prefs.sp.getLong(Prefs.UPDATE_CHECKED, 0), System.currentTimeMillis())
                || sinceBoot - triedAt < RETRY_MS) {
            return;
        }
        triedAt = sinceBoot;
        check(app, new Result() {
            @Override
            public void done(Release latest, String error) {
                if (latest == null || !newer(latest.version, appVersion(app))) return;
                waiting = latest;
                offer(home);
            }
        });
    }

    /**
     * Shows the popup for {@link #waiting} if the plain home screen is in front. Otherwise it
     * keeps waiting, so it never lands on top of a search or gets lost because an app was opened.
     */
    private static void offer(HomeActivity home) {
        if (home.resumed && home.mode == HomeActivity.MODE_HOME && home.prefs.b(Prefs.UPDATE_POPUP, true)) {
            show(home, waiting, true);
        }
    }

    /**
     * The popup for a new version: its notes, Update (downloads and installs it) and Later, plus
     * "Don't show again" when it came up by itself.
     */
    static void show(final Activity activity, final Release latest, boolean automatic) {
        waiting = null; // it's being shown now, whoever asked
        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle("Waterfall " + latest.version + " is available")
                .setMessage(latest.notes.isEmpty() ? "A new version is out." : latest.notes)
                .setPositiveButton("Update", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (latest.apk != null) UpdateInstaller.start(activity, latest);
                        else UpdateInstaller.openPage(activity, latest);
                    }
                })
                .setNegativeButton("Later", null);
        if (automatic) {
            b.setNeutralButton("Don't show again", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    ((WaterfallApp) activity.getApplication()).prefs.put(Prefs.UPDATE_POPUP, false);
                }
            });
        }
        b.show();
    }
}
