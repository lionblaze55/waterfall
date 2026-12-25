/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** All persisted state: settings, favorites, folders, hidden apps, renames, widgets. */
final class Prefs {

    /** One entry in the favorites list: an app (app != null) or a folder of apps. */
    static final class Fav {
        String app;                                   // app key, or null when this is a folder
        String id;                                    // folder id
        String name;                                  // folder name
        final ArrayList<String> apps = new ArrayList<>();

        boolean isFolder() {
            return app == null;
        }
    }

    /** A placed app widget: its system id and its height on the home screen. */
    static final class Widget {
        int id;
        int heightDp;
    }

    // Setting keys
    static final String TEXT_MODE = "text_mode";       // auto | light | dark
    static final String DIM = "dim";                   // wallpaper dim, percent
    static final String ICON_SIZE = "icon_size";       // s | m | l
    static final String TEXT_SIZE = "text_size";       // s | m | l
    static final String FONT = "font";                 // system font family name
    static final String ICON_STYLE = "icon_style";     // original | gray | themed
    static final String ICON_PACK = "icon_pack";       // package name or ""
    static final String HIDE_ICONS = "hide_icons";
    static final String ACCENT = "accent";             // auto | #RRGGBB
    static final String MIRROR = "mirror";             // left-handed layout
    static final String SHOW_CLOCK = "show_clock";
    static final String SHOW_DATE = "show_date";
    static final String SHOW_BATTERY = "show_battery";
    static final String SHOW_ALARM = "show_alarm";
    static final String SHOW_EVENT = "show_event";
    static final String NOTIF_PREVIEW = "notif_preview";
    static final String MEDIA = "media_controls";
    static final String SWIPE_UP = "swipe_up";         // a gesture action id, see HomeActions.ACTION_IDS
    static final String SWIPE_DOWN = "swipe_down";
    static final String ALPHABET = "alphabet";
    static final String HAPTICS = "haptics";
    static final String AUTO_LAUNCH = "auto_launch";
    static final String LITE = "lite";                 // animation-free mode
    static final String DOUBLE_TAP = "double_tap";     // a gesture action id, see HomeActions.ACTION_IDS
    static final String TWO_UP = "two_finger_up";
    static final String TWO_DOWN = "two_finger_down";
    static final String SEARCH_ENGINE = "search_engine";
    static final String SEARCH_CALC = "search_calc";
    static final String SEARCH_SETTINGS = "search_settings";
    static final String SEARCH_HIDDEN = "search_hidden";
    static final String SEARCH_USAGE = "search_usage";
    static final String SCROLL_HIDES_KEYBOARD = "scroll_hides_keyboard";
    static final String ARC_GENERATE = "arcticons_generate";
    static final String DRAWER_LAYOUT = "drawer_layout"; // list | grid
    static final String CLOCK_APP = "clock_app";         // app key, "" = work it out
    static final String SHOW_WEATHER = "show_weather";
    static final String TEMP_UNIT = "temp_unit";         // c | f; unset = from the region
    static final String SHOW_AQI = "show_aqi";
    static final String WEATHER_APP = "weather_app";     // app key, "" = work it out
    /** The last weather reading from the weather app (see Weather.Reading). */
    static final String WEATHER = "weather";
    /** The last weather message that arrived, readable or not (see Weather.Seen). */
    static final String WEATHER_SEEN = "weather_seen";
    static final String GRID_COLUMNS = "grid_columns";
    // Automatic backups. Everything named backup_* is device-specific and never exported.
    static final String BACKUP_URI = "backup_uri";
    static final String BACKUP_FREQ = "backup_freq";
    static final String BACKUP_KEEP = "backup_keep";
    static final String BACKUP_LAST = "backup_last";
    static final String BACKUP_HASH = "backup_hash";
    static final String BACKUP_ERROR = "backup_error";
    // Update checks (see Updates).
    static final String UPDATE_POPUP = "update_popup";
    static final String UPDATE_CHECKED = "update_checked"; // when GitHub last answered
    static final String SETUP_DONE = "setup_done";
    static final String PENDING_WIDGET = "pending_widget";

    /** Order of the home screen blocks: built-in ids (see HeaderWidget) and "w:<widget id>". */
    static final String LAYOUT = "home_layout";

    private static final String FAVS = "favorites";
    private static final String HIDDEN = "hidden";
    private static final String RENAMES = "renames";
    private static final String WIDGETS = "widgets";
    /** Launch counts, owned by {@link Usage}. */
    static final String USAGE = "usage";

    /**
     * Keys that only make sense on this phone, so backups never carry them: widget ids are issued
     * by this phone's widget host, the backup_ settings describe this phone's backups rather than
     * the setup being backed up, the weather reading is just the latest data from the weather
     * app, and the last update check was this phone's. Export, import and the automatic-backup
     * trigger all use this.
     */
    static boolean deviceOnly(String key) {
        return WIDGETS.equals(key) || PENDING_WIDGET.equals(key) || WEATHER.equals(key)
                || WEATHER_SEEN.equals(key) || UPDATE_CHECKED.equals(key) || key.startsWith("backup_");
    }

    final SharedPreferences sp;
    final ArrayList<Fav> favs = new ArrayList<>();
    final HashSet<String> hidden = new HashSet<>();
    final HashMap<String, String> renames = new HashMap<>();
    final ArrayList<Widget> widgets = new ArrayList<>();

    /** Bumped on every change so screens know when to rebuild. */
    int version;

    Prefs(Context c) {
        this(c.getSharedPreferences("waterfall", Context.MODE_PRIVATE));
    }

    /** Lets the storage be swapped out in tests. */
    Prefs(SharedPreferences sp) {
        this.sp = sp;
        loadData();
    }

    // ---- simple settings -------------------------------------------------------------

    /**
     * Reads a string setting; a value stored with another type (from an old version) reads as the
     * default.
     */
    String s(String key, String def) {
        try {
            String v = sp.getString(key, def);
            return v == null ? def : v;
        } catch (ClassCastException e) {
            return def;
        }
    }

    boolean b(String key, boolean def) {
        try {
            return sp.getBoolean(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    int i(String key, int def) {
        try {
            return sp.getInt(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    /**
     * Saves a setting and bumps {@link #version} so the home screen rebuilds on its next resume.
     */
    void put(String key, String v) {
        sp.edit().putString(key, v).apply();
        version++;
    }

    void put(String key, boolean v) {
        sp.edit().putBoolean(key, v).apply();
        version++;
    }

    void put(String key, int v) {
        sp.edit().putInt(key, v).apply();
        version++;
    }

    // ---- structured data ---------------------------------------------------------------

    /**
     * Reads favorites, hidden apps, renames and widgets from storage. Malformed data is skipped
     * rather than failing.
     */
    void loadData() {
        favs.clear();
        hidden.clear();
        renames.clear();
        widgets.clear();
        try {
            // Each part is read in its own try block, so a damaged value (a hand-edited backup, a
            // bug in an old version) loses only that part, never the whole setup.
            JSONArray a = new JSONArray(s(FAVS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Fav f = new Fav();
                // An entry with "a" is an app; anything else is a folder. Missing folder fields get
                // safe defaults rather than failing.
                if (o.has("a")) {
                    f.app = o.getString("a");
                } else {
                    f.id = o.optString("f", "f" + i);
                    f.name = o.optString("n", "Folder");
                    JSONArray apps = o.optJSONArray("apps");
                    if (apps != null) {
                        for (int j = 0; j < apps.length(); j++) f.apps.add(apps.getString(j));
                    }
                }
                favs.add(f);
            }
        } catch (Exception ignored) {
        }
        try {
            Set<String> h = sp.getStringSet(HIDDEN, null);
            if (h != null) hidden.addAll(h);
        } catch (Exception ignored) {
        }
        try {
            JSONObject o = new JSONObject(s(RENAMES, "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                renames.put(k, o.getString(k));
            }
        } catch (Exception ignored) {
        }
        try {
            JSONArray a = new JSONArray(s(WIDGETS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Widget w = new Widget();
                w.id = o.getInt("id");
                w.heightDp = o.optInt("h", 120); // 120 dp for entries saved before heights existed
                widgets.add(w);
            }
        } catch (Exception ignored) {
        }
        version++;
    }

    /**
     * Stores the favorites list as JSON: {"a": appKey} for apps, {"f": id, "n": name, "apps":
     * [...]} for folders.
     */
    void saveFavs() {
        JSONArray a = new JSONArray();
        try {
            for (Fav f : favs) {
                JSONObject o = new JSONObject();
                if (f.isFolder()) {
                    o.put("f", f.id);
                    o.put("n", f.name);
                    JSONArray apps = new JSONArray();
                    for (String k : f.apps) apps.put(k);
                    o.put("apps", apps);
                } else {
                    o.put("a", f.app);
                }
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        sp.edit().putString(FAVS, a.toString()).apply();
        version++;
    }

    void saveHidden() {
        sp.edit().putStringSet(HIDDEN, new HashSet<>(hidden)).apply();
        version++;
    }

    void saveRenames() {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : renames.entrySet()) o.put(e.getKey(), e.getValue());
        } catch (Exception ignored) {
        }
        sp.edit().putString(RENAMES, o.toString()).apply();
        version++;
    }

    void saveWidgets() {
        JSONArray a = new JSONArray();
        try {
            for (Widget w : widgets) {
                JSONObject o = new JSONObject();
                o.put("id", w.id);
                o.put("h", w.heightDp);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        sp.edit().putString(WIDGETS, a.toString()).apply();
        version++;
    }

    // ---- favorites -----------------------------------------------------------------------

    /** True when the app is a top-level favorite or sits inside a folder. */
    boolean isFavorite(String key) {
        for (Fav f : favs) {
            if (f.isFolder()) {
                if (f.apps.contains(key)) return true;
            } else if (key.equals(f.app)) {
                return true;
            }
        }
        return false;
    }

    /** The folder an app is in, or null if it is not in one. */
    Fav folderOf(String key) {
        for (Fav f : favs) {
            if (f.isFolder() && f.apps.contains(key)) return f;
        }
        return null;
    }

    /** Adds an app to the end of the favorites, unless it is already a favorite or in a folder. */
    void addFavorite(String key) {
        if (isFavorite(key)) return;
        Fav f = new Fav();
        f.app = key;
        favs.add(f);
        saveFavs();
    }

    /** Removes an app from the favorites and from any folder. */
    void removeFavorite(String key) {
        Iterator<Fav> it = favs.iterator();
        while (it.hasNext()) {
            Fav f = it.next();
            if (f.isFolder()) {
                f.apps.remove(key);
            } else if (key.equals(f.app)) {
                it.remove();
            }
        }
        saveFavs();
    }

    /** Creates a folder where {@code firstAppKey} was in the list, moving that app into it. */
    Fav newFolder(String name, String firstAppKey) {
        Fav folder = new Fav();
        folder.id = "f" + System.currentTimeMillis();
        folder.name = name;
        int at = favs.size();
        for (int i = 0; i < favs.size(); i++) {
            Fav f = favs.get(i);
            if (!f.isFolder() && firstAppKey != null && firstAppKey.equals(f.app)) {
                at = i;
                break;
            }
        }
        if (firstAppKey != null) {
            removeFromAll(firstAppKey);
            folder.apps.add(firstAppKey);
        }
        favs.add(Math.min(at, favs.size()), folder);
        saveFavs();
        return folder;
    }

    /** Takes an app out of the top level and out of every folder, without saving. */
    private void removeFromAll(String key) {
        Iterator<Fav> it = favs.iterator();
        while (it.hasNext()) {
            Fav f = it.next();
            if (f.isFolder()) {
                f.apps.remove(key);
            } else if (key.equals(f.app)) {
                it.remove();
            }
        }
    }

    /** Moves an app into a folder (from wherever it was). */
    void moveToFolder(String key, Fav folder) {
        removeFromAll(key);
        if (!favs.contains(folder)) favs.add(folder);
        folder.apps.add(key);
        saveFavs();
    }

    /** Takes an app out of its folder and puts it back in the main list, right after the folder. */
    void removeFromFolder(String key, Fav folder) {
        folder.apps.remove(key);
        int at = favs.indexOf(folder);
        Fav f = new Fav();
        f.app = key;
        favs.add(at < 0 ? favs.size() : at + 1, f);
        saveFavs();
    }

    /** Deletes a folder; its apps take its place in the list, in order. */
    void deleteFolder(Fav folder) {
        int at = favs.indexOf(folder);
        if (at < 0) return;
        favs.remove(at);
        for (String k : folder.apps) {
            Fav f = new Fav();
            f.app = k;
            favs.add(at++, f);
        }
        saveFavs();
    }

    /** Moves {@code f} so it sits directly before or after {@code target}. */
    void moveFav(Fav f, Fav target, boolean after) {
        if (f == target || !favs.contains(f) || !favs.contains(target)) return;
        favs.remove(f);
        int idx = favs.indexOf(target);
        favs.add(after ? idx + 1 : idx, f);
        saveFavs();
    }

    // ---- home screen block order ---------------------------------------------------------------

    /** The layout key for a widget id, e.g. "w:42". */
    static String widgetKey(int id) {
        return "w:" + id;
    }

    /**
     * The block order, cleaned up: every built-in block appears once (missing ones go back to
     * their default place), removed widgets are dropped and new widgets are appended.
     */
    ArrayList<String> layout() {
        ArrayList<String> stored = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(s(LAYOUT, "[]"));
            for (int i = 0; i < a.length(); i++) stored.add(a.getString(i));
        } catch (Exception ignored) {
        }
        HashSet<String> widgetKeys = new HashSet<>();
        for (Widget w : widgets) widgetKeys.add(widgetKey(w.id));
        ArrayList<String> out = new ArrayList<>();
        for (String k : stored) {
            boolean builtIn = java.util.Arrays.asList(HeaderWidget.BUILT_INS).contains(k);
            if ((builtIn || widgetKeys.contains(k)) && !out.contains(k)) out.add(k);
        }
        String[] defaults = HeaderWidget.BUILT_INS;
        for (int i = 0; i < defaults.length; i++) {
            if (!out.contains(defaults[i])) out.add(Math.min(i, out.size()), defaults[i]);
        }
        for (Widget w : widgets) {
            if (!out.contains(widgetKey(w.id))) out.add(widgetKey(w.id));
        }
        return out;
    }

    /** Saves the order of the home screen blocks. */
    void saveLayout(List<String> order) {
        JSONArray a = new JSONArray();
        for (String k : order) a.put(k);
        sp.edit().putString(LAYOUT, a.toString()).apply();
        version++;
    }

    /** Built-in blocks in their default order, then widgets in the order they were added. */
    void resetLayout() {
        sp.edit().remove(LAYOUT).apply();
        version++;
    }

    /**
     * Returns every option to its default. Keeps what the user built: favorites, folders, hidden
     * and renamed apps, widgets, usage history, the backup folder and backup schedule.
     */
    @SuppressLint("ApplySharedPref") // on the disk before anything else happens
    void resetSettings() {
        HashSet<String> keep = new HashSet<>(java.util.Arrays.asList(FAVS, HIDDEN, RENAMES, WIDGETS, USAGE,
                WEATHER, WEATHER_SEEN, UPDATE_CHECKED, SETUP_DONE, PENDING_WIDGET));
        SharedPreferences.Editor ed = sp.edit();
        for (String k : sp.getAll().keySet()) {
            if (!keep.contains(k) && !k.startsWith("backup_")) ed.remove(k);
        }
        ed.commit();
        loadData();
    }

    // ---- backup --------------------------------------------------------------------------

    /** A long setting, or def if it's missing or was stored as another type. */
    long l(String key, long def) {
        try {
            return sp.getLong(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    /** Every setting as a backup file, including usage counts. */
    String exportJson() throws Exception {
        return exportJson(true);
    }

    /** @param withUsage false leaves out launch counts, which change on every app launch */
    String exportJson(boolean withUsage) throws Exception {
        JSONObject root = new JSONObject();
        // Backup format: {"waterfall_backup": 1, "values": {key: {"t": type, "v": value}}}. Each
        // value carries its type (b = boolean, i = int, s = string, set = string set) because
        // SharedPreferences needs it to write the value back. The 1 is a format version for future
        // changes.
        root.put("waterfall_backup", 1);
        JSONObject vals = new JSONObject();
        // Sorted, so the same settings always give the same text (backups compare it).
        for (Map.Entry<String, ?> e : new java.util.TreeMap<String, Object>(sp.getAll()).entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (deviceOnly(k)) continue;
            if (!withUsage && USAGE.equals(k)) continue;
            JSONObject o = new JSONObject();
            if (v instanceof Boolean) {
                o.put("t", "b").put("v", ((Boolean) v).booleanValue());
            } else if (v instanceof Integer) {
                o.put("t", "i").put("v", ((Integer) v).intValue());
            } else if (v instanceof String) {
                o.put("t", "s").put("v", (String) v);
            } else if (v instanceof Set) {
                JSONArray a = new JSONArray();
                for (Object x : new java.util.TreeSet<Object>((Set<?>) v)) a.put(String.valueOf(x));
                o.put("t", "set").put("v", a);
            } else {
                continue;
            }
            vals.put(k, o);
        }
        root.put("values", vals);
        return root.toString(2);
    }

    /**
     * Restores a backup made by {@link #exportJson}. Widgets and the backup folder are
     * device-specific and are left as they are.
     */
    @SuppressLint("ApplySharedPref") // on the disk before anything else happens
    void importJson(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!root.has("waterfall_backup")) throw new IllegalArgumentException("Not a Waterfall backup");
        JSONObject vals = root.getJSONObject("values");
        // Values are written over the current ones key by key. A setting that isn't in the backup
        // (one still at its default when the backup was made) keeps whatever value it has on this
        // phone. commit() rather than apply() so the data is on disk before loadData() reads it
        // back.
        SharedPreferences.Editor ed = sp.edit();
        Iterator<String> it = vals.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (deviceOnly(k)) continue;
            JSONObject o = vals.getJSONObject(k);
            String t = o.optString("t");
            if ("b".equals(t)) {
                ed.putBoolean(k, o.getBoolean("v"));
            } else if ("i".equals(t)) {
                ed.putInt(k, o.getInt("v"));
            } else if ("s".equals(t)) {
                ed.putString(k, o.getString("v"));
            } else if ("set".equals(t)) {
                JSONArray a = o.getJSONArray("v");
                HashSet<String> set = new HashSet<>();
                for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
                ed.putStringSet(k, set);
            }
        }
        ed.commit();
        loadData();
    }
}
