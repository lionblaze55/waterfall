/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;

/**
 * What the gesture settings can do: open search or the app list, pull down notifications or quick
 * settings, lock the screen, open settings.
 */
final class HomeActions {
    private final HomeActivity home;

    HomeActions(HomeActivity home) {
        this.home = home;
    }

    /** Lock where Android can do it from a launcher (9+), otherwise nothing. */
    static String defaultDoubleTap() {
        return LockService.supported() ? "lock" : "none";
    }

    /** Action ids shared by every gesture setting. */
    static final String[] ACTION_IDS = {"search", "apps", "notifications", "quicksettings", "lock", "settings", "none"};
    static final String[] ACTION_LABELS = {"Search", "All apps", "Notifications", "Quick settings", "Lock screen",
            "Waterfall settings", "Nothing"};

    /** Runs one of {@link #ACTION_IDS}. Unknown ids (from an older backup) do nothing. */
    void runAction(String action, View from) {
        if ("search".equals(action)) {
            home.setMode(HomeActivity.MODE_SEARCH, true);
        } else if ("apps".equals(action)) {
            home.setMode(HomeActivity.MODE_DRAWER, true);
        } else if ("notifications".equals(action)) {
            expandNotifications();
        } else if ("quicksettings".equals(action)) {
            expandStatusBar("expandSettingsPanel");
        } else if ("lock".equals(action)) {
            lockScreen();
        } else if ("settings".equals(action)) {
            home.openSettings();
        }
    }

    /**
     * Locks the phone through the accessibility service, or explains how to turn that service on.
     */
    void lockScreen() {
        if (!LockService.supported()) {
            Ui.toast(home, "Locking from the home screen needs Android 9 or newer");
            return;
        }
        if (LockService.lockNow()) return;
        Sheet s = home.newSheet();
        s.title(new Glyph(Glyph.LOCK, home.look.cardText), "Double-tap to lock");
        s.text("To lock the screen, Waterfall needs its \u201cWaterfall screen lock\u201d accessibility service. "
                + "It is used only to lock the phone and reads nothing from other apps.\n\n"
                + "On Android 13 and newer, apps installed from a file must first be allowed: Settings \u2192 Apps "
                + "\u2192 Waterfall \u2192 \u22ee \u2192 Allow restricted settings.");
        s.action("Open accessibility settings", () -> {
            home.safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        s.action("Turn double-tap off", () -> {
            home.prefs.put(Prefs.DOUBLE_TAP, "none");
            home.markSynced();
        });
        s.show(null);
    }

    /** Asks Android to lock or unlock the private space; the system shows its own unlock prompt. */
    void togglePrivateSpace() {
        if (home.app.apps.privateUser == null) return;
        boolean lockedNow = home.app.apps.privateLocked;
        if (!Profiles.requestQuiet(home, home.app.apps.privateUser, !lockedNow)) {
            Ui.toast(home, "Couldn\u2019t change the private space");
        }
        // The system broadcasts the change; AppRepo reloads then.
    }

    /** Pulls down the notification shade (needs EXPAND_STATUS_BAR). */
    void expandNotifications() {
        expandStatusBar("expandNotificationsPanel");
    }

    /**
     * Calls a hidden StatusBarManager method by name ("expandNotificationsPanel" or
     * "expandSettingsPanel"). Android has no public way to do this, so it is called by
     * reflection. Harmless if a phone lacks it.
     */
    @SuppressLint("WrongConstant") // "statusbar" is as hidden as the methods
    void expandStatusBar(String method) {
        try {
            Object sbm = home.getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod(method).invoke(sbm);
        } catch (Throwable ignored) {
        }
    }
}
