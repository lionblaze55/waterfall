/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Desktop-JVM checks for the favorites, folder and backup logic. Run with tests/run.sh. */
public class PrefsTest {
    static int failures;

    /**
     * SharedPreferences kept in a map, so Prefs can run without Android. Longs and floats aren't
     * stored (Prefs only reads longs for backup bookkeeping), and apply() and commit() do nothing
     * because every change is already in the map.
     */
    static class Mem implements SharedPreferences {
        final HashMap<String, Object> m = new HashMap<>();

        public Map<String, ?> getAll() {
            return new HashMap<>(m);
        }

        public String getString(String k, String d) {
            Object v = m.get(k);
            return v == null ? d : (String) v;
        }

        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String k, Set<String> d) {
            Object v = m.get(k);
            return v == null ? d : (Set<String>) v;
        }

        public int getInt(String k, int d) {
            Object v = m.get(k);
            return v == null ? d : (Integer) v;
        }

        public long getLong(String k, long d) {
            return d;
        }

        public float getFloat(String k, float d) {
            return d;
        }

        public boolean getBoolean(String k, boolean d) {
            Object v = m.get(k);
            return v == null ? d : (Boolean) v;
        }

        public boolean contains(String k) {
            return m.containsKey(k);
        }

        public Editor edit() {
            return new Editor() {
                public Editor putString(String k, String v) {
                    m.put(k, v);
                    return this;
                }

                public Editor putStringSet(String k, Set<String> v) {
                    m.put(k, v);
                    return this;
                }

                public Editor putInt(String k, int v) {
                    m.put(k, v);
                    return this;
                }

                public Editor putLong(String k, long v) {
                    return this;
                }

                public Editor putFloat(String k, float v) {
                    return this;
                }

                public Editor putBoolean(String k, boolean v) {
                    m.put(k, v);
                    return this;
                }

                public Editor remove(String k) {
                    m.remove(k);
                    return this;
                }

                public Editor clear() {
                    m.clear();
                    return this;
                }

                public boolean commit() {
                    return true;
                }

                public void apply() {
                }
            };
        }

        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }

        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }
    }

    /** The favorites as text: apps by key, folders as [name:[apps]]. */
    static String dump(Prefs p) {
        StringBuilder b = new StringBuilder();
        for (Prefs.Fav f : p.favs) {
            if (f.isFolder()) {
                b.append("[").append(f.name).append(":").append(f.apps).append("] ");
            } else {
                b.append(f.app).append(" ");
            }
        }
        return b.toString().trim();
    }

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    public static void main(String[] a) throws Exception {
        // favorites and folders
        final Mem mem = new Mem();
        Prefs p = new Prefs(mem);
        for (String k : new String[]{"A", "B", "C", "D", "E"}) p.addFavorite(k);
        p.addFavorite("B");
        check("add", dump(p), "A B C D E");
        p.moveFav(p.favs.get(0), p.favs.get(2), true);
        check("move A after C", dump(p), "B C A D E");
        p.moveFav(p.favs.get(4), p.favs.get(0), false);
        check("move E before B", dump(p), "E B C A D");
        Prefs.Fav f = p.newFolder("Fun", "C");
        check("new folder from C", dump(p), "E B [Fun:[C]] A D");
        p.moveToFolder("D", f);
        check("D into folder", dump(p), "E B [Fun:[C, D]] A");
        check("isFavorite(D)", p.isFavorite("D"), true);
        check("folderOf(D)", p.folderOf("D").name, "Fun");
        p.removeFromFolder("C", f);
        check("C out of folder", dump(p), "E B [Fun:[D]] C A");
        p.moveFav(f, p.favs.get(4), true);
        check("folder to end", dump(p), "E B C A [Fun:[D]]");

        // export and import
        p.hidden.add("Z");
        p.saveHidden();
        p.renames.put("A", "Alpha");
        p.saveRenames();
        p.put(Prefs.DIM, 40);
        p.put(Prefs.MIRROR, true);
        p.put(Prefs.FONT, "serif");
        Prefs q = new Prefs(new Mem());
        q.importJson(p.exportJson());
        check("import favs", dump(q), "E B C A [Fun:[D]]");
        check("import hidden", q.hidden, "[Z]");
        check("import rename", q.renames, "{A=Alpha}");
        check("import dim/mirror/font",
                q.i(Prefs.DIM, 0) + "/" + q.b(Prefs.MIRROR, false) + "/" + q.s(Prefs.FONT, ""), "40/true/serif");
        q.deleteFolder(q.favs.get(4));
        check("delete folder", dump(q), "E B C A D");
        q.removeFavorite("B");
        check("remove B", dump(q), "E C A D");
        String bad;
        try {
            q.importJson("{\"x\":1}");
            bad = "accepted";
        } catch (Exception e) {
            bad = "rejected";
        }
        check("reject bad file", bad, "rejected");

        // device-only keys stay out of backups in both directions; usage is exported but isn't a
        // reason to make a new backup
        p.put(Prefs.BACKUP_KEEP, 9);
        p.put(Prefs.PENDING_WIDGET, 7);
        p.sp.edit().putString(Prefs.USAGE, "{}").commit();
        String json = p.exportJson();
        check("export skips backup_ and widgets",
                json.contains("backup_keep") + "/" + json.contains("pending_widget"), "false/false");
        check("export keeps usage", json.contains("\"usage\""), true);
        check("export without usage", p.exportJson(false).contains("\"usage\""), false);
        Prefs s = new Prefs(new Mem());
        s.importJson("{\"waterfall_backup\":1,\"values\":{"
                + "\"backup_keep\":{\"t\":\"i\",\"v\":3},"
                + "\"widgets\":{\"t\":\"s\",\"v\":\"[{\\\"id\\\":5}]\"},"
                + "\"dim\":{\"t\":\"i\",\"v\":20}}}");
        check("import skips device-only",
                s.i(Prefs.BACKUP_KEEP, -1) + "/" + s.widgets.size() + "/" + s.i(Prefs.DIM, 0), "-1/0/20");
        check("backup triggers", AutoBackup.worthBackingUp(Prefs.DIM) + "/" + AutoBackup.worthBackingUp(Prefs.USAGE)
                + "/" + AutoBackup.worthBackingUp(Prefs.BACKUP_LAST) + "/" + AutoBackup.worthBackingUp("widgets")
                + "/" + AutoBackup.worthBackingUp(Prefs.WEATHER) + "/" + AutoBackup.worthBackingUp(Prefs.WEATHER_SEEN)
                + "/" + AutoBackup.worthBackingUp(Prefs.TEMP_UNIT),
                "true/false/false/false/false/false/true");

        // reload from storage
        Prefs r = new Prefs(mem);
        check("persisted reload", dump(r), "E B C A [Fun:[D]]");

        // name normalisation
        check("norm accents", AppEntry.norm("  Écouteurs "), "ECOUTEURS");

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
