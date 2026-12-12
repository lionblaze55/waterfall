/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Loads and tracks every launchable app across the user's profiles. */
final class AppRepo {

    /**
     * Told on the main thread whenever the list of apps, a label or the private-space state
     * changes.
     */
    interface Listener {
        void onAppsChanged();
    }

    final LauncherApps launcher;
    private final UserManager users;
    private final WaterfallApp app;
    private final ArrayList<Listener> listeners = new ArrayList<>();
    private final long mySerial;

    private List<AppEntry> all = new ArrayList<>();
    private HashMap<String, AppEntry> byKey = new HashMap<>();
    boolean loaded;
    private boolean reloadQueued;

    /** Private Space state from the last load; privateUser is null when there is none. */
    UserHandle privateUser;
    boolean privateLocked;

    AppRepo(WaterfallApp app) {
        this.app = app;
        launcher = (LauncherApps) app.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        users = (UserManager) app.getSystemService(Context.USER_SERVICE);
        long s = 0;
        try {
            s = users.getSerialNumberForUser(Process.myUserHandle());
        } catch (Throwable ignored) {
        }
        mySerial = s;
        try {
            // LauncherApps reports installs, updates and removals in every profile (the work
            // profile included), which a plain package broadcast would miss. Each one drops the
            // app's saved icons and reloads the list. A changed package (an update, or an icon pack
            // update) also clears the in-memory icons, because the change may be in the icon pack
            // being used.
            launcher.registerCallback(new LauncherApps.Callback() {
                @Override
                public void onPackageRemoved(String packageName, UserHandle user) {
                    AppRepo.this.app.icons.forgetPackage(packageName);
                    reload();
                }

                @Override
                public void onPackageAdded(String packageName, UserHandle user) {
                    AppRepo.this.app.icons.forgetPackage(packageName);
                    reload();
                }

                @Override
                public void onPackageChanged(String packageName, UserHandle user) {
                    AppRepo.this.app.icons.forgetPackage(packageName);
                    AppRepo.this.app.icons.clear();
                    reload();
                }

                @Override
                public void onPackagesAvailable(String[] packageNames, UserHandle user, boolean replacing) {
                    reload();
                }

                @Override
                public void onPackagesUnavailable(String[] packageNames, UserHandle user, boolean replacing) {
                    reload();
                }
            });
        } catch (Throwable ignored) {
        }
    }

    void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Every app, sorted, including hidden ones. Main thread only. */
    List<AppEntry> all() {
        return all;
    }

    /** Apps for the A-Z list: not hidden and not in the Private Space. */
    List<AppEntry> visible() {
        ArrayList<AppEntry> out = new ArrayList<>(all.size());
        for (AppEntry e : all) {
            if (!e.privateSpace && !app.prefs.hidden.contains(e.key)) out.add(e);
        }
        return out;
    }

    /** Apps in an unlocked Private Space (empty when locked or absent). */
    List<AppEntry> privateApps() {
        ArrayList<AppEntry> out = new ArrayList<>();
        for (AppEntry e : all) {
            if (e.privateSpace && !app.prefs.hidden.contains(e.key)) out.add(e);
        }
        return out;
    }

    /** Apps search may return: everything loaded, minus hidden apps unless the user opted in. */
    List<AppEntry> searchable() {
        boolean withHidden = app.prefs.b(Prefs.SEARCH_HIDDEN, false);
        ArrayList<AppEntry> out = new ArrayList<>(all.size());
        for (AppEntry e : all) {
            if (withHidden || !app.prefs.hidden.contains(e.key)) out.add(e);
        }
        return out;
    }

    /** The app with this key (see {@link AppEntry#key}), or null if it is no longer installed. */
    AppEntry find(String key) {
        return key == null ? null : byKey.get(key);
    }

    /** An app from this package, preferring the main profile over work or private profiles. */
    AppEntry findByPackage(String pkg) {
        if (pkg == null) return null;
        AppEntry other = null;
        for (AppEntry e : all) {
            if (pkg.equals(e.pkg)) {
                if (e.serial == mySerial) return e;
                if (other == null) other = e;
            }
        }
        return other;
    }

    /** Reloads in the background; coalesces bursts of package events. */
    void reload() {
        // Coalesce bursts: installing an app can fire several broadcasts in a row (added, changed,
        // profile updated). The very first load runs at once; after that each reload waits 250 ms
        // and any requests arriving meanwhile merge into it. Renames are copied on the main thread
        // because the background thread must not read Prefs while it may be changing.
        if (reloadQueued) return;
        reloadQueued = true;
        app.main.postDelayed(new Runnable() {
            @Override
            public void run() {
                reloadQueued = false;
                final HashMap<String, String> renames = new HashMap<>(app.prefs.renames);
                app.io.execute(new Runnable() {
                    @Override
                    public void run() {
                        final Object[] priv = new Object[2];
                        final List<AppEntry> list = load(renames, priv);
                        app.main.post(new Runnable() {
                            @Override
                            public void run() {
                                privateUser = (UserHandle) priv[0];
                                privateLocked = priv[1] == Boolean.TRUE;
                                publish(list);
                            }
                        });
                    }
                });
            }
        }, loaded ? 250 : 0);
    }

    /**
     * Reads every launchable activity in every profile. Background thread. Fills {@code priv} with
     * the private-space user and whether it is locked.
     */
    private List<AppEntry> load(HashMap<String, String> renames, Object[] priv) {
        ArrayList<AppEntry> list = new ArrayList<>();
        List<UserHandle> profiles = null;
        try {
            // Every profile that belongs to this person: the main one, a work profile, and on
            // Android 15 the Private Space. Each app key ends in the profile's serial number, so
            // the work copy of an app is a separate entry from the personal copy.
            profiles = users.getUserProfiles();
        } catch (Throwable ignored) {
        }
        if (profiles == null || profiles.isEmpty()) {
            profiles = new ArrayList<>();
            profiles.add(Process.myUserHandle());
        }
        for (UserHandle u : profiles) {
            try {
                long serial = users.getSerialNumberForUser(u);
                boolean isPrivate = Profiles.isPrivate(app, u);
                // A "quiet" profile is a paused work profile or a locked Private Space. Paused work
                // apps still list (faded, tap to resume); a locked Private Space hides its apps
                // completely, as Android intends.
                boolean quiet = !u.equals(Process.myUserHandle()) && Profiles.isQuiet(users, u);
                if (isPrivate) {
                    priv[0] = u;
                    priv[1] = Boolean.valueOf(quiet);
                    if (quiet) continue; // locked: its apps stay out of sight entirely
                }
                List<LauncherActivityInfo> infos = launcher.getActivityList(null, u);
                if (infos == null) continue;
                for (LauncherActivityInfo info : infos) {
                    try {
                        String key = info.getComponentName().flattenToString() + "#" + serial;
                        AppEntry e = new AppEntry(info, serial, renames.get(key));
                        e.privateSpace = isPrivate;
                        e.paused = quiet && !isPrivate;
                        list.add(e);
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        sort(list);
        return list;
    }

    /**
     * Sorts A to Z by first letter, then by locale-aware label; names that don't start with a
     * letter go last under "#".
     */
    static void sort(List<AppEntry> list) {
        final Collator collator = Collator.getInstance();
        // A Collator sorts the way people expect in their language (accents next to their base
        // letter, case ignored), unlike String.compareTo, which sorts by character code.
        collator.setStrength(Collator.SECONDARY);
        Collections.sort(list, new Comparator<AppEntry>() {
            @Override
            public int compare(AppEntry a, AppEntry b) {
                int ra = a.letter == '#' ? Character.MAX_VALUE : a.letter;
                int rb = b.letter == '#' ? Character.MAX_VALUE : b.letter;
                if (ra != rb) return ra < rb ? -1 : 1;
                int c = collator.compare(a.label, b.label);
                if (c != 0) return c;
                if (a.serial != b.serial) return a.serial < b.serial ? -1 : 1;
                return a.key.compareTo(b.key);
            }
        });
    }

    /** Swaps in a freshly loaded list on the main thread and tells the listeners. */
    private void publish(List<AppEntry> list) {
        HashMap<String, AppEntry> map = new HashMap<>();
        for (AppEntry e : list) map.put(e.key, e);
        all = list;
        byKey = map;
        loaded = true;
        app.icons.loadArcticons(); // picks up newly installed apps' line icons
        notifyChanged();
    }

    /** Applies a rename (or clears it with null) and re-sorts. */
    void rename(AppEntry e, String newLabel) {
        if (newLabel == null || newLabel.trim().length() == 0 || newLabel.trim().equals(e.rawLabel)) {
            app.prefs.renames.remove(e.key);
            e.setLabel(e.rawLabel);
        } else {
            app.prefs.renames.put(e.key, newLabel.trim());
            e.setLabel(newLabel.trim());
        }
        app.prefs.saveRenames();
        ArrayList<AppEntry> copy = new ArrayList<>(all);
        sort(copy);
        all = copy;
        notifyChanged();
    }

    /** Tells every listener that apps changed. Also used after icons or labels change. */
    void notifyChanged() {
        for (Listener l : new ArrayList<>(listeners)) l.onAppsChanged();
    }
}
