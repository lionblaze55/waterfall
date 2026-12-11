/*
 * Waterfall Launcher
 *
 * Screen lock through an accessibility service, as done by KISS Launcher's
 * utils/LockAccessibilityService (GPL-3.0-or-later) and Fokus Launcher's
 * accessibility/LockScreenAccessibilityService.kt and utils/LockScreenHelper.kt
 * (https://github.com/luantak/fokuslauncher, Copyright (C) Paul Scheduikat and Fokus
 * contributors, GPL-3.0-only).
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * Exists only so the home screen can lock the phone (Android 9+). It asks for no window content
 * and only listens to Waterfall's own package, so it never sees what other apps show.
 */
public class LockService extends AccessibilityService {
    private static final int GLOBAL_ACTION_LOCK_SCREEN = 8;
    private static volatile LockService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    /** Locking through accessibility needs Android 9 (GLOBAL_ACTION_LOCK_SCREEN). */
    static boolean supported() {
        return Build.VERSION.SDK_INT >= 28;
    }

    static boolean isEnabled(Context c) {
        try {
            String flat = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (flat == null) return false;
            ComponentName cn = new ComponentName(c, LockService.class);
            for (String s : flat.split(":")) {
                String t = s.trim();
                if (t.equalsIgnoreCase(cn.flattenToString()) || t.equalsIgnoreCase(cn.flattenToShortString())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** @return true if the screen was locked */
    static boolean lockNow() {
        LockService s = instance;
        if (s == null || !supported()) return false;
        try {
            return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        } catch (Throwable t) {
            return false;
        }
    }
}
