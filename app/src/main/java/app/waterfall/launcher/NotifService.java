/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.UserManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Feeds notification previews and media sessions to the home screen. Nothing read here ever
 * leaves the device: the only thing the app goes online for is {@link Updates}.
 */
public class NotifService extends NotificationListenerService {

    static NotifService instance;

    private final Runnable reloadTask = new Runnable() {
        @Override
        public void run() {
            reloadNow();
        }
    };

    static boolean isEnabled(Context c) {
        try {
            // There is no public API to ask "is my listener enabled?" before Android 8.1, so read
            // the same colon-separated list of allowed listeners that the settings screen edits.
            // Entries may be written in full or short form, so check both.
            String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            if (flat == null) return false;
            String mine = new ComponentName(c, NotifService.class).flattenToString();
            String mineShort = new ComponentName(c, NotifService.class).flattenToShortString();
            for (String s : flat.split(":")) {
                if (s.equals(mine) || s.equals(mineShort)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        scheduleReload();
        // Media sessions are only readable while a notification listener is connected, so the music
        // controls start and stop with this service.
        WaterfallApp.self.media.start();
    }

    /** Overrides the API 24 callback; declared without @Override because we compile against API 23. */
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
        WaterfallApp.self.media.stop();
        WaterfallApp.self.notifs.clear();
    }

    @Override
    public void onDestroy() {
        if (instance == this) {
            instance = null;
            WaterfallApp.self.media.stop();
            WaterfallApp.self.notifs.clear();
        }
        WaterfallApp.self.main.removeCallbacks(reloadTask);
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        scheduleReload();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        scheduleReload();
    }

    /**
     * Reloads 120 ms after the last change, so a burst of updates (a chat app posting several
     * messages) costs one reload.
     */
    private void scheduleReload() {
        WaterfallApp.self.main.removeCallbacks(reloadTask);
        WaterfallApp.self.main.postDelayed(reloadTask, 120);
    }

    /**
     * Rebuilds the per-app notification lists. Skips ongoing notifications and group summaries that
     * have children, and keeps them newest first.
     */
    private void reloadNow() {
        if (instance != this) return;
        StatusBarNotification[] arr = null;
        try {
            arr = getActiveNotifications();
        } catch (Throwable ignored) {
        }
        HashMap<String, ArrayList<NotifStore.Item>> map = new HashMap<>();
        if (arr != null) {
            UserManager um = (UserManager) getSystemService(Context.USER_SERVICE);
            // Chat apps bundle messages into a group: one summary ("3 new messages") plus one
            // notification per message. Show the individual messages and skip the summary, unless
            // the summary is all there is. First pass: find the groups that have at least one real
            // child.
            HashSet<String> groupsWithChildren = new HashSet<>();
            for (StatusBarNotification sbn : arr) {
                try {
                    Notification n = sbn.getNotification();
                    if (n == null || n.getGroup() == null) continue;
                    if ((n.flags & Notification.FLAG_GROUP_SUMMARY) == 0) {
                        groupsWithChildren.add(sbn.getPackageName() + "|" + n.getGroup());
                    }
                } catch (Throwable ignored) {
                }
            }
            for (StatusBarNotification sbn : arr) {
                try {
                    Notification n = sbn.getNotification();
                    // Ongoing notifications (music players, downloads, "USB debugging connected")
                    // can't be swiped away and aren't messages, so they don't show under favorites.
                    if (n == null || !sbn.isClearable()) continue;
                    boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
                    if (summary && groupsWithChildren.contains(sbn.getPackageName() + "|" + n.getGroup())) {
                        continue;
                    }
                    Bundle ex = n.extras;
                    CharSequence title = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TITLE);
                    CharSequence text = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TEXT);
                    // Some apps only fill in the expanded text.
                    if (text == null && ex != null) text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
                    if ((title == null || title.length() == 0) && (text == null || text.length() == 0)) {
                        continue;
                    }
                    NotifStore.Item it = new NotifStore.Item();
                    it.key = sbn.getKey();
                    it.title = title == null ? null : title.toString();
                    it.text = text == null ? null : text.toString();
                    it.when = sbn.getPostTime();
                    it.intent = n.contentIntent;
                    it.autoCancel = (n.flags & Notification.FLAG_AUTO_CANCEL) != 0;
                    // Group by app and profile, so a work copy of an app shows its own
                    // notifications, not the personal copy's.
                    long serial = um.getSerialNumberForUser(sbn.getUser());
                    String k = NotifStore.appKey(sbn.getPackageName(), serial);
                    ArrayList<NotifStore.Item> list = map.get(k);
                    if (list == null) {
                        list = new ArrayList<>();
                        map.put(k, list);
                    }
                    list.add(it);
                } catch (Throwable ignored) {
                }
            }
            Comparator<NotifStore.Item> newestFirst = new Comparator<NotifStore.Item>() {
                @Override
                public int compare(NotifStore.Item a, NotifStore.Item b) {
                    return a.when == b.when ? 0 : (a.when > b.when ? -1 : 1);
                }
            };
            for (ArrayList<NotifStore.Item> list : map.values()) Collections.sort(list, newestFirst);
        }
        // Replace everything at once rather than patching: the full list is small, and a fresh
        // snapshot can never drift out of step with the system.
        WaterfallApp.self.notifs.set(map);
    }

    /** Opens a notification the way tapping it in the shade would. */
    static void open(NotifStore.Item it) {
        try {
            if (it.intent != null) it.intent.send();
        } catch (Throwable ignored) {
        }
        if (it.autoCancel) dismiss(it);
    }

    /** Clears a notification, as swiping it away in the shade would. */
    static void dismiss(NotifStore.Item it) {
        NotifService s = instance;
        if (s == null || it == null || it.key == null) return;
        try {
            s.cancelNotification(it.key);
        } catch (Throwable ignored) {
        }
    }
}
