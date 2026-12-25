/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** App shortcuts such as "New message" or "Scan QR code", for an app's menu. */
final class Shortcuts {
    private Shortcuts() {}

    /** One app shortcut as offered in an app's menu. */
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
        try {
            LauncherApps la = c.getSystemService(LauncherApps.class);
            if (!la.hasShortcutHostPermission()) return out;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
            q.setPackage(e.pkg);
            List<ShortcutInfo> found = la.getShortcuts(q, e.user);
            if (found == null) return out;
            int dpi = c.getResources().getDisplayMetrics().densityDpi;

            for (ShortcutInfo info : found) {
                // Skip shortcuts the app has disabled (for example, one pointing at a deleted
                // chat), and prefer the short label, which fits a menu row.
                if (!info.isEnabled()) continue;
                Sc s = new Sc();
                s.id = info.getId();
                s.pkg = e.pkg;
                s.user = e.user;
                s.label = info.getShortLabel();
                if (s.label == null || s.label.length() == 0) s.label = info.getLongLabel();
                if (s.label == null || s.label.length() == 0) continue;
                s.rank = info.getRank();
                s.manifest = info.isDeclaredInManifest();
                if (icons) s.icon = icon(la, info, dpi);
                out.add(s);
            }
            // Fixed shortcuts from the app's manifest first ("New message"), then dynamic ones
            // ("Chat with Sam"), each in the app's own order (rank).
            Collections.sort(out, (a, b) -> {
                if (a.manifest != b.manifest) return a.manifest ? -1 : 1;
                return Integer.compare(a.rank, b.rank);
            });
            while (out.size() > max) out.remove(out.size() - 1);
        } catch (RuntimeException ex) {
            // The profile was locked or the app was uninstalled in the meantime.
            out.clear();
        }
        return out;
    }

    /** A shortcut's icon, or null if the app's icon can't be read. */
    private static Drawable icon(LauncherApps la, ShortcutInfo info, int dpi) {
        try {
            return la.getShortcutIconDrawable(info, dpi);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Starts a shortcut; false if the app no longer offers it. */
    static boolean start(Context c, Sc s, Rect bounds) {
        try {
            c.getSystemService(LauncherApps.class).startShortcut(s.pkg, s.id, bounds, null, s.user);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
