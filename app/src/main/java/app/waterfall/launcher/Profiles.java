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
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

/**
 * Work profiles and Android 15 Private Space. Both are "quiet mode" profiles: quiet means paused
 * (work) or locked (private). Every call is safe on older Android versions. The framework calls
 * are made through reflection because the free toolchain compiles against API 23.
 */
final class Profiles {
    private Profiles() {}

    static final String TYPE_PRIVATE = "android.os.usertype.profile.PRIVATE";

    /** True if {@code user} is the Android 15+ Private Space profile. */
    static boolean isPrivate(Context c, UserHandle user) {
        if (Build.VERSION.SDK_INT < 35 || user == null || user.equals(Process.myUserHandle())) return false;
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            Object info = LauncherApps.class.getMethod("getLauncherUserInfo", UserHandle.class).invoke(la, user);
            if (info == null) return false;
            Object type = info.getClass().getMethod("getUserType").invoke(info);
            return TYPE_PRIVATE.equals(type);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Quiet mode: a paused work profile or a locked private space (Android 7+). */
    static boolean isQuiet(UserManager um, UserHandle user) {
        if (Build.VERSION.SDK_INT < 24 || user == null) return false;
        try {
            return ((Boolean) UserManager.class.getMethod("isQuietModeEnabled", UserHandle.class)
                    .invoke(um, user)).booleanValue();
        } catch (Throwable t) {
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
            UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
            UserManager.class.getMethod("requestQuietModeEnabled", boolean.class, UserHandle.class)
                    .invoke(um, quiet, user);
            return true;
        } catch (Throwable t) {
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
