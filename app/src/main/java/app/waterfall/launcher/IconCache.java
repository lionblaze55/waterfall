/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;
import android.widget.ImageView;

import java.lang.reflect.Method;

/** Renders app icons to bitmaps off the main thread and keeps them in memory. */
final class IconCache {

    /** Receives a finished icon on the main thread. */
    interface Callback {
        void onIcon(String key, Bitmap bmp);
    }

    static final String STYLE_ORIGINAL = "original", STYLE_GRAY = "gray", STYLE_THEMED = "themed";

    private final WaterfallApp app;
    private final LruCache<String, Bitmap> cache;
    private int px;
    private String style = STYLE_ORIGINAL;
    private String packName = "";
    private int tint = 0xFFFFFFFF;
    private volatile IconPack pack;
    private volatile ArcticonsPack arc;
    private volatile boolean arcGenerate = true;
    private boolean arcLoading, packLoadingNow;
    private volatile int gen;
    private int day = -1;
    private boolean lite;
    final IconDiskCache disk;
    /** Icons being made right now, with everyone waiting for them, so each is made only once. */
    private final java.util.HashMap<String, java.util.ArrayList<Callback>> inFlight = new java.util.HashMap<>();

    /** Memory cache sizes in bytes, normally and in animation-free mode. */
    private final int fullBytes, liteBytes;

    IconCache(WaterfallApp app) {
        this.app = app;
        this.px = Ui.dp(app, 46); // rendered once at the largest icon size; smaller sizes scale down
        disk = new IconDiskCache(app);
        int allowanceMb = 128;
        try {
            allowanceMb = ((ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryClass();
        } catch (Throwable ignored) {
        }
        fullBytes = cacheMb(allowanceMb) * 1024 * 1024;
        liteBytes = Math.min(6 * 1024 * 1024, fullBytes); // animation-free mode: about 50 icons
        cache = new LruCache<String, Bitmap>(fullBytes) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    /** Animation-free mode also means a small cache: about 50 icons instead of 300+. */
    void setLite(boolean on) {
        if (on == lite) return;
        lite = on;
        cache.resize(on ? liteBytes : fullBytes);
    }

    /**
     * The memory cache size, in MB, for a phone that allows Waterfall {@code allowanceMb} of
     * memory (ActivityManager.getMemoryClass). 32 MB holds roughly 250 to 400 icons, a whole app
     * list, but it is never more than an eighth of the allowance, so a phone with little memory
     * doesn't spend most of it on icons. At least 8 MB (about 60 icons).
     */
    static int cacheMb(int allowanceMb) {
        return Math.min(32, Math.max(8, allowanceMb / 8));
    }

    /**
     * Gives memory back when Android asks (Application.onTrimMemory). A launcher is always running,
     * so on a phone short of memory this keeps it small enough not to be killed; being killed means
     * rebuilding the whole home screen next time Home is pressed. Icons on screen stay; anything
     * dropped reloads from the disk cache.
     */
    void trim(int level) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            // Waterfall is in the background, where Android kills apps to free memory: keep nothing.
            cache.evictAll();
        } else if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            // Waterfall is on screen but the phone is running out: keep the most recent quarter.
            cache.trimToSize(cache.maxSize() / 4);
        }
        // Anything milder (the screen was just left, or memory is only getting tight): keep it all.
    }

    /** Calendar icons from icon packs change daily; call when the screen comes back. */
    boolean checkDay() {
        int d = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        boolean changed = day != -1 && d != day;
        day = d;
        IconPack p = pack;
        if (changed && p != null && p.hasCalendars()) {
            clear();
            return true;
        }
        return false;
    }

    /** Paused work apps are drawn faded, so they get their own cache slot. */
    static String keyOf(AppEntry e) {
        return e.paused ? e.key + "#paused" : e.key;
    }

    /** Sets how icons are rendered; drops the cache when anything changed. */
    void configure(int px, String style, String packName, int tint) {
        if (packName == null) packName = "";
        boolean samePack = packName.equals(this.packName);
        // The tint (text colour) only affects icons drawn in it: themed icons and the built-in
        // Arcticons. For other styles a tint change (say, a new wallpaper flipping the text colour)
        // is no reason to redraw everything.
        boolean tinted = STYLE_THEMED.equals(style) || ArcticonsPack.ID.equals(packName);
        if (px == this.px && style.equals(this.style) && samePack && (tint == this.tint || !tinted)) {
            return;
        }
        this.px = px;
        this.style = style;
        this.tint = tint;
        if (!samePack) {
            this.packName = packName;
            this.pack = null;
            this.arc = null;
            if (ArcticonsPack.ID.equals(packName)) {
                loadArcticons();
            } else if (packName.length() > 0) {
                final String name = packName;
                // Reading another app's appfilter.xml is slow, so it happens in the background. If
                // the person switched packs again before it finished, the result is thrown away
                // (the name check below).
                packLoadingNow = true;
                app.io.execute(new Runnable() {
                    @Override
                    public void run() {
                        final IconPack p = IconPack.load(app, name);
                        app.main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (name.equals(IconCache.this.packName)) {
                                    packLoadingNow = false;
                                    pack = p;
                                    clear();
                                    app.apps.notifyChanged();
                                }
                            }
                        });
                    }
                });
            }
        }
        clear();
    }

    /**
     * Forgets every icon in memory and switches the disk cache to the current setup. Pending loads
     * are discarded when they finish.
     */
    void clear() {
        // gen is a generation counter: a load that started before this clear() sees a different gen
        // when it finishes and doesn't put its now-outdated bitmap in the memory cache.
        gen++;
        cache.evictAll();
        inFlight.clear();
        final String config = configKey();
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                disk.use(config);
            }
        });
    }

    /** Everything that changes how an icon looks; part of the disk cache folder name. */
    private String configKey() {
        if (appVersion < 0) {
            try {
                appVersion = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionCode;
            } catch (Throwable t) {
                appVersion = 0;
            }
        }
        // Waterfall's own versionCode is included so an update that changes how icons are drawn
        // never shows icons saved by an older version.
        return appVersion + "|" + px + "|" + style + "|" + packName + "|" + Integer.toHexString(tint) + "|"
                + arcGenerate + "|" + lite;
    }

    private int appVersion = -1;

    /** An app was installed, updated, changed or removed: its saved icons are out of date. */
    void forgetPackage(final String pkg) {
        final boolean isPack = pkg != null && pkg.equals(packName);
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                if (isPack) disk.clearAll(); // the icon pack itself changed
                else disk.forgetPackage(pkg);
            }
        });
    }

    /** Whether apps missing from the built-in Arcticons get a generated line icon. */
    void setArcticonsGenerate(boolean on) {
        if (on == arcGenerate) return;
        arcGenerate = on;
        if (ArcticonsPack.ID.equals(packName)) clear();
    }

    /** Loads the built-in pack, or rescans it when new apps were installed. Main thread. */
    void loadArcticons() {
        if (!ArcticonsPack.ID.equals(packName) || arcLoading) return;
        final ArcticonsPack current = arc;
        final java.util.ArrayList<AppEntry> apps = new java.util.ArrayList<>(app.apps.all());
        // Already loaded and every installed app already looked up: nothing to do. Otherwise either
        // load the pack for the first time or rescan its mapping for newly installed apps (the icon
        // data itself is already mapped).
        if (current != null && !current.needsScan(apps)) return;
        arcLoading = true;
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                final ArcticonsPack p;
                if (current != null) {
                    current.scan(app, apps);
                    p = current;
                } else {
                    p = ArcticonsPack.load(app, apps);
                }
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        arcLoading = false;
                        if (!ArcticonsPack.ID.equals(packName)) return;
                        arc = p;
                        clear();
                        app.apps.notifyChanged();
                        if (p != null) loadArcticons(); // apps installed while this was loading
                    }
                });
            }
        });
    }

    /** The icon if it is already in memory; never starts a load. */
    Bitmap peek(AppEntry e) {
        return cache.get(keyOf(e));
    }

    /** Delivers the icon on the main thread, synchronously when it is already cached. */
    void load(final AppEntry e, final Callback cb) {
        final String ck = keyOf(e);
        Bitmap hit = cache.get(ck);
        if (hit != null) {
            cb.onIcon(ck, hit);
            return;
        }
        // Capture the current setup now: the background job must draw with the settings that were
        // in force when it was asked, even if they change before it runs.
        final int g = gen;
        final int size = px;
        final String st = style;
        final int tn = tint;
        final IconPack pk = pack;
        final ArcticonsPack ap = arc;
        final boolean lines = ArcticonsPack.ID.equals(packName) && ap != null;
        final boolean genMissing = arcGenerate;
        final boolean liteNow = lite;
        // While an icon pack is still loading, saved icons from last time can be shown at once,
        // but nothing new is drawn or saved until the pack is ready.
        final boolean packLoading = ArcticonsPack.ID.equals(packName) ? ap == null && arcLoading
                : packName.length() > 0 && pk == null && packLoadingNow;
        final boolean ready = !packLoading && (!ArcticonsPack.ID.equals(packName) || ap != null || !arcLoading);
        final boolean canSave = packName.length() == 0 || (ArcticonsPack.ID.equals(packName) ? ap != null : pk != null);
        // The same icon is often asked for several times at once (a favorite also visible in a
        // folder, a list scrolling back and forth). Only the first request does the work; the rest
        // wait on its list of callbacks.
        java.util.ArrayList<Callback> waiting = inFlight.get(ck);
        if (waiting != null) {
            waiting.add(cb);
            return;
        }
        waiting = new java.util.ArrayList<>();
        waiting.add(cb);
        inFlight.put(ck, waiting);
        final java.util.ArrayList<Callback> listeners = waiting;
        // Calendar icons change every day, so they are never saved to disk.
        final boolean dynamic = (pk != null && pk.isCalendar(e.cn)) || (lines && ap.isCalendar(e.cn));
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                // Background thread: disk first, then draw (only once any pack has finished
                // loading), then save the drawn icon for next time. Results go back to the main
                // thread, where they are cached in memory (unless a clear() happened meanwhile) and
                // handed to every waiting callback.
                Bitmap bmp = dynamic ? null : disk.get(ck);
                if (bmp == null && ready) {
                    try {
                        bmp = lines ? renderLines(e, size, tn, ap, genMissing, liteNow)
                                : render(e, size, st, tn, pk, liteNow);
                    } catch (Throwable ignored) {
                    }
                    if (bmp != null && !dynamic && canSave) disk.put(ck, bmp);
                }
                final Bitmap out = bmp;
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (inFlight.get(ck) == listeners) inFlight.remove(ck);
                        if (out == null) return;
                        if (g == gen) cache.put(ck, out);
                        for (Callback c : listeners) c.onIcon(ck, out);
                    }
                });
            }
        });
    }

    /** Binds an icon to a view, ignoring results that arrive after the view was reused. */
    void bind(final ImageView v, final AppEntry e) {
        // List rows are recycled while scrolling, so by the time an icon arrives the view may show
        // a different app. The tag records which icon this view wants now; late results for
        // anything else are ignored.
        String key = keyOf(e);
        Object shown = v.getTag();
        v.setTag(key);
        Bitmap hit = cache.get(key);
        if (hit != null) {
            v.setImageBitmap(hit);
            return;
        }
        // Blank the view only when it was showing a different app. When the same icon is being
        // reloaded (after the cache was cleared, or a refresh), the old picture stays until the new
        // one arrives, so icons don't flicker.
        if (!key.equals(shown)) v.setImageDrawable(null);
        load(e, new Callback() {
            @Override
            public void onIcon(String key, Bitmap bmp) {
                if (key.equals(v.getTag())) v.setImageBitmap(bmp);
            }
        });
    }

    /**
     * Draws one icon: from an installed icon pack, as a themed monochrome icon (Android 13+), or
     * the app's own icon, optionally in grey, then faded if its work profile is paused. Background
     * thread.
     */
    private Bitmap render(AppEntry e, int size, String st, int tn, IconPack pk, boolean liteNow) {
        // Animation-free mode decodes icons at the screen's own density instead of one step sharper.
        int screenDpi = app.getResources().getDisplayMetrics().densityDpi;
        int dpi = liteNow ? screenDpi : Math.min(640, screenDpi * 3 / 2);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        // Where the icon comes from, in order: the icon pack's own drawing; the pack's generated
        // version of the app's icon (its background, mask and scale) if the pack offers that; the
        // app's themed monochrome layer (themed style, Android 13+); the app's icon with the
        // system's work badge; the plain icon; Android's default icon.
        Drawable d = pk != null ? pk.iconFor(e.cn, dpi) : null;
        boolean fromPack = d != null;
        boolean generate = !fromPack && pk != null && pk.canGenerate();

        if (!fromPack && !generate && STYLE_THEMED.equals(st) && Build.VERSION.SDK_INT >= 33) {
            try {
                Drawable base = e.info.getIcon(dpi);
                if (base != null
                        && "android.graphics.drawable.AdaptiveIconDrawable".equals(base.getClass().getName())) {
                    Method m = base.getClass().getMethod("getMonochrome");
                    Drawable mono = (Drawable) m.invoke(base);
                    if (mono != null) {
                        mono = mono.mutate();
                        mono.setTint(tn);
                        // Adaptive layers are 108dp with a 72dp visible window: scale by 1.5.
                        int o = size / 4;
                        mono.setBounds(-o, -o, size + o, size + o);
                        mono.draw(canvas);
                        return e.paused ? faded(bmp) : bmp;
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (d == null) {
            try {
                d = e.info.getBadgedIcon(dpi); // adds the briefcase badge to work-profile apps
            } catch (Throwable ignored) {
            }
        }
        if (d == null) {
            try {
                d = e.info.getIcon(dpi);
            } catch (Throwable ignored) {
            }
        }
        if (d == null) d = app.getPackageManager().getDefaultActivityIcon();
        d.setBounds(0, 0, size, size);
        d.draw(canvas);

        if (generate) {
            Bitmap g = pk.generate(bmp, e.key, dpi);
            bmp.recycle();
            bmp = g;
            fromPack = true;
        }
        // Paused work apps are faded and returned as they are, so they never also go grey.
        // Greyscale only applies to the apps' own icons, never to icons an icon pack drew.
        if (e.paused) return faded(bmp);
        if (!fromPack && !STYLE_ORIGINAL.equals(st)) {
            Bitmap gray = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0f);
            p.setColorFilter(new ColorMatrixColorFilter(cm));
            new Canvas(gray).drawBitmap(bmp, 0, 0, p);
            bmp.recycle();
            return gray;
        }
        return bmp;
    }

    /**
     * Built-in Arcticons: the pack's line icon, or a generated one in the same style, or (when
     * generating is off) the app's own icon in grey so it doesn't clash with the line icons.
     */
    private Bitmap renderLines(AppEntry e, int size, int tint, ArcticonsPack ap, boolean generate, boolean liteNow) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        boolean done = ap.draw(canvas, e.cn, size, tint);
        if (!done && generate) {
            ArcticonsPack.generate(app, e, canvas, size, tint, liteNow);
            done = true;
        }
        if (!done) {
            bmp.recycle();
            return render(e, size, STYLE_GRAY, tint, null, liteNow);
        }
        return e.paused ? faded(bmp) : bmp;
    }

    /** Greyed out and half transparent, the usual look for a paused work app. */
    private static Bitmap faded(Bitmap src) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0f);
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        p.setAlpha(130); // about half opacity, as the system shows paused work apps
        new Canvas(out).drawBitmap(src, 0, 0, p);
        src.recycle();
        return out;
    }
}
