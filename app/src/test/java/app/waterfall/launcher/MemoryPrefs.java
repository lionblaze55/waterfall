/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * SharedPreferences kept in a map, so {@link Prefs} can be tested without Android. Longs and floats
 * aren't stored (Prefs only reads longs for backup bookkeeping), and apply() and commit() do nothing
 * because every change is already in the map.
 */
class MemoryPrefs implements SharedPreferences {
    final HashMap<String, Object> m = new HashMap<>();

    @Override

    public Map<String, ?> getAll() {
        return new HashMap<>(m);
    }

    @Override

    public String getString(String k, String d) {
        Object v = m.get(k);
        return v == null ? d : (String) v;
    }

    @SuppressWarnings("unchecked")
    @Override
    public Set<String> getStringSet(String k, Set<String> d) {
        Object v = m.get(k);
        return v == null ? d : (Set<String>) v;
    }

    @Override

    public int getInt(String k, int d) {
        Object v = m.get(k);
        return v == null ? d : (Integer) v;
    }

    @Override

    public long getLong(String k, long d) {
        return d;
    }

    @Override

    public float getFloat(String k, float d) {
        return d;
    }

    @Override

    public boolean getBoolean(String k, boolean d) {
        Object v = m.get(k);
        return v == null ? d : (Boolean) v;
    }

    @Override

    public boolean contains(String k) {
        return m.containsKey(k);
    }

    @Override

    public Editor edit() {
        return new Editor() {
            @Override
            public Editor putString(String k, String v) {
                m.put(k, v);
                return this;
            }

            @Override

            public Editor putStringSet(String k, Set<String> v) {
                m.put(k, v);
                return this;
            }

            @Override

            public Editor putInt(String k, int v) {
                m.put(k, v);
                return this;
            }

            @Override

            public Editor putLong(String k, long v) {
                return this;
            }

            @Override

            public Editor putFloat(String k, float v) {
                return this;
            }

            @Override

            public Editor putBoolean(String k, boolean v) {
                m.put(k, v);
                return this;
            }

            @Override

            public Editor remove(String k) {
                m.remove(k);
                return this;
            }

            @Override

            public Editor clear() {
                m.clear();
                return this;
            }

            @Override

            public boolean commit() {
                return true;
            }

            @Override

            public void apply() {
            }
        };
    }

    @Override

    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
    }

    @Override

    public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
    }
}
