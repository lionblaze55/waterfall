/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.PendingIntent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/** In-memory snapshot of the active notifications, grouped per app and profile. */
final class NotifStore {

    /** One notification as shown on the home screen. */
    static final class Item {
        String key;
        CharSequence title;
        CharSequence text;
        long when;
        PendingIntent intent;
        boolean autoCancel;

        /** "Title: text" on one line, as shown under a favorite. */
        CharSequence line() {
            boolean t = title != null && title.length() > 0;
            boolean x = text != null && text.length() > 0;
            if (t && x) return title + ": " + text;
            return t ? title : (x ? text : "");
        }
    }

    /** Told on the main thread after the notifications change. */
    interface Listener {
        void onNotifsChanged();
    }

    private HashMap<String, ArrayList<Item>> byApp = new HashMap<>();
    private final ArrayList<Listener> listeners = new ArrayList<>();

    /** Key for one app in one profile: notifications from a work copy of an app are kept apart. */
    static String appKey(String pkg, long serial) {
        return pkg + "#" + serial;
    }

    void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Replaces every app's notifications at once and tells listeners. */
    void set(HashMap<String, ArrayList<Item>> map) {
        byApp = map;
        for (Listener l : new ArrayList<>(listeners)) l.onNotifsChanged();
    }

    /** Forgets every notification (the listener was disconnected). */
    void clear() {
        if (byApp.isEmpty()) return;
        set(new HashMap<String, ArrayList<Item>>());
    }

    /** Newest first; never null. */
    List<Item> get(String pkg, long serial) {
        ArrayList<Item> l = byApp.get(appKey(pkg, serial));
        if (l == null) return Collections.emptyList();
        return l;
    }

    List<Item> get(AppEntry e) {
        return get(e.pkg, e.serial);
    }

    boolean has(AppEntry e) {
        return !get(e.pkg, e.serial).isEmpty();
    }
}
