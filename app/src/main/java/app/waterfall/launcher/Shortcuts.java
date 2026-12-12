/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.UserHandle;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * App shortcuts (API 25+). Reached through reflection because the fully free toolchain this
 * project builds with only ships the API 23 platform jar.
 */
final class Shortcuts {
    private Shortcuts() {}

    /** One app shortcut ("New message", "Scan QR code") as offered in an app's menu. */
    static final class Sc {
        String id;
        String pkg;
        UserHandle user;
        CharSequence label;
        Drawable icon;
        int rank;
        boolean manifest;
    }

    /**
     * The app's static and dynamic shortcuts, static first then by the app's own rank. Empty unless
     * Waterfall is the default home screen (Android only lets the active launcher read them).
     */
    static List<Sc> query(Context c, AppEntry e, int max, boolean icons) {
        ArrayList<Sc> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 25) return out;
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            // Shortcuts arrived in Android 7.1 (API 25), newer than the API 23 jar this compiles
            // against, so every call goes through reflection. Android only lets the current default
            // launcher read them; for any other app this check fails and the list stays empty.
            Method has = LauncherApps.class.getMethod("hasShortcutHostPermission");
            if (!((Boolean) has.invoke(la)).booleanValue()) return out;

            Class<?> qc = Class.forName("android.content.pm.LauncherApps$ShortcutQuery");
            Object q = qc.getConstructor().newInstance();
            // FLAG_MATCH_DYNAMIC (1) | FLAG_MATCH_MANIFEST (8)
            qc.getMethod("setQueryFlags", int.class).invoke(q, 1 | 8);
            qc.getMethod("setPackage", String.class).invoke(q, e.pkg);
            Object res = LauncherApps.class.getMethod("getShortcuts", qc, UserHandle.class).invoke(la, q, e.user);
            if (!(res instanceof List)) return out;

            Class<?> si = Class.forName("android.content.pm.ShortcutInfo");
            Method getId = si.getMethod("getId");
            Method getShort = si.getMethod("getShortLabel");
            Method getLong = si.getMethod("getLongLabel");
            Method getRank = si.getMethod("getRank");
            Method isEnabled = si.getMethod("isEnabled");
            Method isManifest = si.getMethod("isDeclaredInManifest");
            Method getIcon = LauncherApps.class.getMethod("getShortcutIconDrawable", si, int.class);
            int dpi = c.getResources().getDisplayMetrics().densityDpi;

            for (Object o : (List<?>) res) {
                // Skip shortcuts the app has disabled (for example, one pointing at a deleted
                // chat), and prefer the short label, which fits a menu row.
                if (o == null || !((Boolean) isEnabled.invoke(o)).booleanValue()) continue;
                Sc s = new Sc();
                s.id = (String) getId.invoke(o);
                s.pkg = e.pkg;
                s.user = e.user;
                CharSequence l = (CharSequence) getShort.invoke(o);
                if (l == null || l.length() == 0) l = (CharSequence) getLong.invoke(o);
                if (l == null || l.length() == 0) continue;
                s.label = l;
                s.rank = ((Integer) getRank.invoke(o)).intValue();
                s.manifest = ((Boolean) isManifest.invoke(o)).booleanValue();
                if (icons) try {
                    s.icon = (Drawable) getIcon.invoke(la, o, dpi);
                } catch (Throwable ignored) {
                }
                out.add(s);
            }
            Collections.sort(out, new Comparator<Sc>() {
                @Override
                public int compare(Sc a, Sc b) {
                    // Fixed shortcuts from the app's manifest first ("New message"), then dynamic
                    // ones ("Chat with Sam"), each in the app's own order (rank).
                    if (a.manifest != b.manifest) return a.manifest ? -1 : 1;
                    return a.rank < b.rank ? -1 : (a.rank == b.rank ? 0 : 1);
                }
            });
            while (out.size() > max) out.remove(out.size() - 1);
        } catch (Throwable t) {
            out.clear();
        }
        return out;
    }

    /** Starts a shortcut; false if the app no longer offers it. */
    static boolean start(Context c, Sc s, Rect bounds) {
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            LauncherApps.class.getMethod("startShortcut", String.class, String.class, Rect.class, Bundle.class,
                    UserHandle.class).invoke(la, s.pkg, s.id, bounds, null, s.user);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
