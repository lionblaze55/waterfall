/*
 * Waterfall Launcher
 *
 * The "frecency" idea (rank by how often and how recently something was opened) follows KISS
 * Launcher's history modes (https://github.com/Neamar/KISS, db/DBHelper), GPL-3.0-or-later.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * Remembers how often and how recently each app was opened, on-device only. Used on the main
 * thread.
 *
 * Saving happens on every launch, just as Waterfall goes into the background, so it is written on
 * a background thread with commit(). The usual apply() would look just as quick, but Android makes
 * an activity wait in onStop until applied changes are written and synced, which on slow storage
 * freezes the launcher for tens of milliseconds.
 */
final class Usage {
    private static final long DAY = 24L * 3600L * 1000L;
    private static final int MAX_ENTRIES = 400;

    private final SharedPreferences sp;
    /** Runs saves one at a time, in order (WaterfallApp.saves), so the newest always lands last. */
    private final Executor writer;
    private final HashMap<String, long[]> map = new HashMap<>(); // key -> {count, lastMillis}

    Usage(SharedPreferences sp, Executor writer) {
        this.sp = sp;
        this.writer = writer;
        load();
    }

    /** Reads the counts from storage: {"appKey": [launches, lastLaunchMillis], ...}. */
    void load() {
        map.clear();
        try {
            JSONObject o = new JSONObject(sp.getString(Prefs.USAGE, "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONArray a = o.getJSONArray(k);
                map.put(k, new long[]{a.getLong(0), a.getLong(1)});
            }
        } catch (Exception ignored) {
        }
    }

    /** Counts one launch. Keeps at most 400 apps, dropping the longest unused. */
    void record(String key, long now) {
        long[] v = map.get(key);
        if (v == null) {
            v = new long[2];
            map.put(key, v);
        }
        v[0] = Math.min(v[0] + 1, 100000); // capped; the boost is logarithmic, so this never matters
        v[1] = now;
        if (map.size() > MAX_ENTRIES) dropOldest();
        save();
    }

    /** Forgets all usage history. */
    void clear() {
        map.clear();
        save();
    }

    /** Removes the entry that was used longest ago. */
    private void dropOldest() {
        String oldest = null;
        long t = Long.MAX_VALUE;
        for (Map.Entry<String, long[]> e : map.entrySet()) {
            if (e.getValue()[1] < t) {
                t = e.getValue()[1];
                oldest = e.getKey();
            }
        }
        if (oldest != null) map.remove(oldest);
    }

    /** Writes the counts back to storage in the background (see the class comment for why). */
    private void save() {
        final String json = toJson(map); // made here, so the writer never touches the map
        writer.execute(new Runnable() {
            @Override
            public void run() {
                sp.edit().putString(Prefs.USAGE, json).commit();
            }
        });
    }

    /** The stored form. */
    static String toJson(Map<String, long[]> counts) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, long[]> e : counts.entrySet()) {
                o.put(e.getKey(), new JSONArray().put(e.getValue()[0]).put(e.getValue()[1]));
            }
        } catch (Exception ignored) {
        }
        return o.toString();
    }

    /**
     * Search bonus from 0 to about 45: grows with the log of the launch count and fades over
     * roughly a month without use, so habits count but stale ones fall away.
     */
    int boost(String key, long now) {
        long[] v = map.get(key);
        if (v == null || v[0] <= 0) return 0;
        double freq = 10.0 * Math.log(1 + v[0]) / Math.log(2);
        double ageDays = Math.max(0, (now - v[1]) / (double) DAY);
        double recency = 1.0 / (1.0 + ageDays / 7.0);
        return (int) Math.round(Math.min(30, freq) * (0.5 + 0.5 * recency) + 15 * recency);
    }
}
