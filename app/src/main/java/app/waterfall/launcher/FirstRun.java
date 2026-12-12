/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;

import android.content.Context;

import android.content.Intent;

import android.content.pm.PackageManager;

import android.content.pm.ResolveInfo;

import android.net.Uri;

import android.os.Build;

import android.provider.MediaStore;

import android.provider.Settings;

/** First launch and the "make Waterfall your home screen" helpers shared with settings. */
final class FirstRun {
    private final HomeActivity home;

    FirstRun(HomeActivity home) {
        this.home = home;
    }

    /**
     * Runs once, the first time apps have loaded with the home screen in front: seeds favorites and
     * shows the welcome card.
     */
    void maybeFirstRun() {
        if (!home.resumed || home.prefs.b(Prefs.SETUP_DONE, false) || !home.app.apps.loaded
                || home.sheet != null) {
            return;
        }
        home.prefs.put(Prefs.SETUP_DONE, true);
        if (home.prefs.favs.isEmpty()) seedFavorites();
        home.rebuildHome();
        home.root.post(new Runnable() {
            @Override
            public void run() {
                showWelcome();
            }
        });
    }

    /** Starts the favorites list with the user's default phone, messages, browser and camera apps. */
    void seedFavorites() {
        PackageManager pm = home.getPackageManager();
        Intent[] probes = {
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")),
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                new Intent(Settings.ACTION_SETTINGS),
        };
        for (Intent probe : probes) {
            try {
                ResolveInfo ri = pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY);
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if ("android".equals(pkg) || home.getPackageName().equals(pkg)) continue;
                AppEntry e = home.app.apps.findByPackage(pkg);
                if (e != null) home.prefs.addFavorite(e.key);
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * A short card explaining the gestures, with buttons to set Waterfall as home and allow
     * notification access.
     */
    void showWelcome() {
        if (home.isFinishing() || home.sheet != null) return;
        Sheet s = home.newSheet();
        s.title(null, "Welcome to Waterfall");
        s.text("• Your favorites live here. Tap to open, swipe sideways for shortcuts and notifications, "
                + "long-press for options, then drag to reorder.\n"
                + "• Slide a thumb along the letters at the edge to reach every app. Keep sliding inward to "
                + "pick one and let go to open it.\n"
                + "• Swipe up to search. Swipe down for notifications.\n"
                + "• Long-press empty space for widgets, wallpaper and settings.");
        if (!isDefaultHome(home)) {
            s.action("Make Waterfall my home screen", new Runnable() {
                @Override
                public void run() {
                    requestDefaultHome(home);
                }
            });
        }
        if (!NotifService.isEnabled(home)) {
            s.action("Show notification previews…", new Runnable() {
                @Override
                public void run() {
                    openNotificationAccess(home);
                }
            });
        }
        s.action("Got it", new Runnable() {
            @Override
            public void run() {
            }
        });
        s.show(null);
    }

    static boolean isDefaultHome(Context c) {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && c.getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Uses the system role dialog on Android 10+, otherwise the default-apps settings page. */
    static void requestDefaultHome(Activity a) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Object rm = a.getSystemService("role");
                Intent i = (Intent) rm.getClass().getMethod("createRequestRoleIntent", String.class)
                        .invoke(rm, "android.app.role.HOME");
                a.startActivityForResult(i, HomeActivity.REQ_ROLE);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    /** Opens the system page where the user allows Waterfall to read notifications. */
    static void openNotificationAccess(Activity a) {
        try {
            a.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Throwable t) {
            Ui.toast(a, "Open Settings → Notifications → Notification access");
        }
    }
}
