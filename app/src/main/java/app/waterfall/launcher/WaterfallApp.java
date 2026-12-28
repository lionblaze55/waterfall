/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The process-wide state shared by every screen: settings, installed apps, icons, notifications,
 * media and usage, plus the main-thread handler and the background thread pool.
 */
public class WaterfallApp extends Application {
    /** The one instance, for code with no other way to reach it. */
    static WaterfallApp self;

    final Handler main = new Handler(Looper.getMainLooper());
    /**
     * Background work (icons, app loading, backups) runs at background priority so it never
     * competes with scrolling and touch on phones with few, slow cores.
     */
    final ExecutorService io = Executors.newFixedThreadPool(
            Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() - 1)), background("waterfall-io"));

    /**
     * One background thread for saves that must happen in order, such as the launch counts in
     * {@link Usage}: tasks run one at a time, oldest first, so a newer save is never overwritten by
     * an older one.
     */
    final ExecutorService saves = Executors.newSingleThreadExecutor(background("waterfall-save"));

    /** Makes threads that run at background priority and don't keep the app alive. */
    static java.util.concurrent.ThreadFactory background(String name) {
        return new java.util.concurrent.ThreadFactory() {
            private int n;

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(() -> {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    r.run();
                }, name + "-" + (++n));
                t.setDaemon(true);
                return t;
            }
        };
    }

    /** Wallpaper brightness, cached: asking for it can take a long time on slow phones. */
    volatile Boolean wallpaperLight;

    Prefs prefs;
    IconCache icons;
    NotifStore notifs;
    MediaWatcher media;
    AppRepo apps;
    Usage usage;

    /** Held strongly: SharedPreferences only keeps a weak reference to its listeners. */
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener backupWatcher =
            new android.content.SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(android.content.SharedPreferences sp, String key) {
                    if (AutoBackup.worthBackingUp(key)) AutoBackup.changed(WaterfallApp.this, prefs);
                }
            };

    /** Runs once when Android starts Waterfall, before any screen. */
    @Override
    public void onCreate() {
        super.onCreate();
        self = this;
        // Order matters: everything below reads settings, and the app list (last) needs the icon
        // cache, notification store and usage counts to exist before the first screen asks for
        // them.
        prefs = new Prefs(this);
        icons = new IconCache(this);
        notifs = new NotifStore();
        media = new MediaWatcher(this);
        usage = new Usage(prefs.sp, saves);
        // Schedules an automatic backup when something worth saving changes.
        prefs.sp.registerOnSharedPreferenceChangeListener(backupWatcher);
        io.execute(() -> {
            AutoBackup.schedule(this, prefs);
            SearchExtras.warmUp(this); // so the first search doesn't wait on the system
        });
        try {
            registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    wallpaperLight = null;
                    prefs.version++; // let the home screen re-pick its text colour
                }
            }, new IntentFilter(Intent.ACTION_WALLPAPER_CHANGED));
        } catch (Throwable ignored) {
        }
        apps = new AppRepo(this);
        apps.reload();
        // Work profile paused/resumed, Private Space locked/unlocked, profiles added/removed.
        IntentFilter f = new IntentFilter();
        for (String a : Profiles.CHANGE_ACTIONS) f.addAction(a);
        try {
            registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    apps.reload();
                }
            }, f);
        } catch (Throwable ignored) {
        }
    }

    /** Animation-free mode defaults to on for low-RAM phones and when system animations are off. */
    boolean lite() {
        return prefs.b(Prefs.LITE, liteByDefault());
    }

    private Boolean liteDefault;

    /**
     * True on phones that report low RAM or a memory class of 128 MB or less, or when system
     * animations are turned off. Worked out once.
     */
    boolean liteByDefault() {
        if (liteDefault == null) {
            boolean low = false;
            try {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                low = am.isLowRamDevice() || am.getMemoryClass() <= 128;
            } catch (Throwable ignored) {
            }
            try {
                float scale = Settings.Global.getFloat(getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
                if (scale == 0f) low = true;
            } catch (Throwable ignored) {
            }
            liteDefault = Boolean.valueOf(low);
        }
        return liteDefault.booleanValue();
    }

    /** Android is short of memory: gives some back, so Waterfall isn't stopped. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (icons != null) icons.trim(level);
    }

    /**
     * Stops Waterfall and starts it again from scratch, for when something seems stuck: every
     * cache, listener and background thread starts fresh. Saved settings are flushed first, and the
     * home screen is scheduled to open half a second later (Android also reopens the home app by
     * itself when it stops).
     */
    @SuppressLint("ApplySharedPref") // has to finish before Waterfall stops
    void restart() {
        try {
            prefs.sp.edit().commit(); // waits for earlier saves to reach the disk
        } catch (Throwable ignored) {
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setPackage(getPackageName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            PendingIntent pi = PendingIntent.getActivity(this, 0, home,
                    PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            am.set(AlarmManager.RTC, System.currentTimeMillis() + 500, pi);
        } catch (Throwable ignored) {
        }
        Process.killProcess(Process.myPid());
    }
}
