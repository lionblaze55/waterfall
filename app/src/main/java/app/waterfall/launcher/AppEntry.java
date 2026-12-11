/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.os.UserHandle;

import java.text.Normalizer;
import java.util.Locale;

/** One launchable activity for one user profile. */
final class AppEntry {
    final LauncherActivityInfo info;
    final ComponentName cn;
    final UserHandle user;
    final long serial;
    final String pkg;
    final String key;
    final String rawLabel;

    /** Belongs to a paused work profile: launching asks to resume it. */
    boolean paused;
    /** Belongs to an (unlocked) Android 15 Private Space. */
    boolean privateSpace;

    String label;
    String sortKey;
    /** The label folded for search matching, computed once instead of on every keystroke. */
    String folded;
    char letter;

    /**
     * @param serial the profile's serial number (0 for the main profile)
     * @param rename the user's own name for this app, or null
     */
    AppEntry(LauncherActivityInfo info, long serial, String rename) {
        this.info = info;
        this.cn = info.getComponentName();
        this.user = info.getUser();
        this.serial = serial;
        this.pkg = cn.getPackageName();
        this.key = cn.flattenToString() + "#" + serial;
        CharSequence l = null;
        try {
            l = info.getLabel();
        } catch (Throwable ignored) {
        }
        this.rawLabel = l == null || l.length() == 0 ? pkg : l.toString();
        setLabel(rename != null && rename.length() > 0 ? rename : rawLabel);
    }

    void setLabel(String l) {
        label = l;
        sortKey = norm(l);
        folded = FuzzyScore.fold(l);
        char c = sortKey.length() > 0 ? sortKey.charAt(0) : '#';
        letter = Character.isLetter(c) ? c : '#';
    }

    /** True for apps preinstalled as part of the system, which usually can only be disabled. */
    boolean isSystem() {
        try {
            ApplicationInfo ai = info.getApplicationInfo();
            return ai != null && (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Upper-cased, accent-stripped form used for sorting, sectioning and search. */
    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (Character.getType(ch) != Character.NON_SPACING_MARK) b.append(ch);
        }
        return b.toString().trim().toUpperCase(Locale.ROOT);
    }
}
