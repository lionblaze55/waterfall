/*
 * Waterfall Launcher
 *
 * Translated to Java from Fokus Launcher's utils/PrivateSpaceManager.kt and
 * utils/ProfileHeuristics.kt (https://github.com/luantak/fokuslauncher),
 * Copyright (C) Paul Scheduikat and Fokus contributors, GPL-3.0-only.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherUserInfo;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

/**
 * Work profiles and Android 15 Private Space. Both are "quiet mode" profiles: quiet means paused
 * (work) or locked (private). Every call is safe on older Android versions.
 */
final class Profiles {
    private Profiles() {}

    /** True if {@code user} is the Android 15+ Private Space profile. */
    static boolean isPrivate(Context c, UserHandle user) {
        if (Build.VERSION.SDK_INT < 35 || user == null || user.equals(Process.myUserHandle())) return false;
        try {
            LauncherUserInfo info = c.getSystemService(LauncherApps.class).getLauncherUserInfo(user);
            return info != null && UserManager.USER_TYPE_PROFILE_PRIVATE.equals(info.getUserType());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Quiet mode: a paused work profile or a locked private space. */
    static boolean isQuiet(UserManager um, UserHandle user) {
        if (user == null) return false;
        try {
            return um.isQuietModeEnabled(user);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Turns quiet mode on or off (Android 9+). Turning it off for a private space shows the
     * system unlock prompt; for a work profile it un-pauses it.
     */
    static boolean requestQuiet(Context c, UserHandle user, boolean quiet) {
        if (Build.VERSION.SDK_INT < 28 || user == null) return false;
        try {
            c.getSystemService(UserManager.class).requestQuietModeEnabled(quiet, user);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Actions that announce a profile was added, removed, paused, resumed, locked or unlocked. */
    static final String[] CHANGE_ACTIONS = {
            "android.intent.action.MANAGED_PROFILE_ADDED",
            "android.intent.action.MANAGED_PROFILE_REMOVED",
            "android.intent.action.MANAGED_PROFILE_AVAILABLE",
            "android.intent.action.MANAGED_PROFILE_UNAVAILABLE",
            "android.intent.action.MANAGED_PROFILE_UNLOCKED",
            "android.intent.action.PROFILE_ADDED",
            "android.intent.action.PROFILE_REMOVED",
            "android.intent.action.PROFILE_AVAILABLE",
            "android.intent.action.PROFILE_UNAVAILABLE",
    };
}
