/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.widget.TextView;

/** Every colour, size and typeface the home screen uses, resolved once from the settings. */
final class Look {
    static final String[] FONT_VALUES = {"sans-serif", "sans-serif-light", "sans-serif-medium",
            "sans-serif-condensed", "serif", "monospace"};
    static final String[] FONT_LABELS = {"Default", "Light", "Medium", "Condensed", "Serif", "Monospace"};

    static final String[] ACCENT_VALUES = {"auto", "#6EC6FF", "#5FD4C4", "#8BD67A", "#FFC857", "#FF8A7A",
            "#FF8FC7", "#B79CFF", "#FFFFFF"};
    static final String[] ACCENT_LABELS = {"Match wallpaper", "Water blue", "Teal", "Green", "Amber", "Coral",
            "Pink", "Violet", "Plain"};

    boolean lightText, mirrored, hideIcons, night, lite;
    int text, sub, faint, accent, scrim;
    int iconPx;
    /*
     * One small type scale, after Fokus and Niagara: a single big clock, one shared style for
     * everything in the header (date, battery, alarm, event, now playing), large app labels, and
     * one caption size for secondary text. Two weights only: regular and medium.
     */
    static final float CLOCK_SP = 64f;
    static final float HEADER_SP = 17f;
    static final float CAPTION_SP = 14f;
    static final float SEARCH_SP = 16f;
    /** Home screen app labels; the app list uses {@link #listSp}, a step smaller. */
    float labelSp, listSp;
    Typeface face, faceMedium, faceSemibold;
    int cardBg, cardText, cardSub, cardLine, cardPress;
    int sideNear, sideFar;

    private float shadowR, shadowDy;

    /**
     * Resolves the current settings and wallpaper into concrete colours, sizes and fonts. Cheap;
     * called on every resume to detect changes.
     */
    static Look from(Context c, Prefs p) {
        Look k = new Look();
        int dim = Math.max(0, Math.min(90, p.i(Prefs.DIM, 20)));
        String mode = p.s(Prefs.TEXT_MODE, "auto");
        if ("light".equals(mode)) {
            k.lightText = true;
        } else if ("dark".equals(mode)) {
            k.lightText = false;
        } else {
            // Automatic text colour: dark text only on a light wallpaper that is barely dimmed.
            // Above 25% dim the dark scrim makes even a light wallpaper dark enough for white text.
            k.lightText = !(dim <= 25 && wallpaperLight(c));
        }
        k.text = k.lightText ? 0xFFFFFFFF : 0xFF101418;
        k.sub = Ui.withAlpha(k.text, k.lightText ? 0.78f : 0.72f);
        k.faint = Ui.withAlpha(k.text, 0.55f);
        int scrimBase = k.lightText ? 0x000000 : 0xFFFFFF;
        // The dim is a translucent layer over the wallpaper: black under light text, white under
        // dark text, so it always increases contrast. dim is a percentage; 2.55 turns it into an
        // alpha byte (0 to 255).
        k.scrim = (Math.round(dim * 2.55f) << 24) | scrimBase;

        k.accent = accent(c, p.s(Prefs.ACCENT, "auto"), k.lightText);

        String size = p.s(Prefs.ICON_SIZE, "m");
        k.iconPx = Ui.dp(c, "s".equals(size) ? 38 : ("l".equals(size) ? 54 : 46));
        String ts = p.s(Prefs.TEXT_SIZE, "m");
        k.labelSp = "s".equals(ts) ? 20f : ("l".equals(ts) ? 26f : 23f);
        k.listSp = k.labelSp - 3f; // the app list uses slightly smaller text than favorites

        String family = p.s(Prefs.FONT, "sans-serif");
        k.face = Typeface.create(family, Typeface.NORMAL);
        k.faceMedium = medium(family, k.face);
        k.faceSemibold = weight(k.face, 600, k.faceMedium);

        k.lite = WaterfallApp.self.lite();
        Ui.lite = k.lite;
        k.mirrored = p.b(Prefs.MIRROR, false);
        k.hideIcons = p.b(Prefs.HIDE_ICONS, false);
        k.night = Ui.isNight(c);
        // Pop-up cards follow the system's dark mode rather than the wallpaper: they sit on a solid
        // background of their own, so readability doesn't depend on what's behind them.
        k.cardBg = k.night ? 0xF51D2126 : 0xFAFFFFFF;
        k.cardText = k.night ? 0xFFF1F3F6 : 0xFF14171A;
        k.cardSub = k.night ? 0xB3F1F3F6 : 0x99101418;
        k.cardLine = k.night ? 0x1FFFFFFF : 0x1A000000;
        k.cardPress = k.night ? 0x33FFFFFF : 0x22000000;

        // Side margins: wider on the side the alphabet strip is on, so text never runs under the
        // letters.
        k.sideNear = Ui.dp(c, p.b(Prefs.ALPHABET, true) ? 52 : 28);
        k.sideFar = Ui.dp(c, 28);
        k.shadowR = Ui.dpf(c, 4);
        k.shadowDy = Ui.dpf(c, 1);
        return k;
    }

    /** Left padding for content: wide on the side the alphabet strip is on, narrow on the other. */
    int padLeft() {
        return mirrored ? sideNear : sideFar;
    }

    /** Right padding for content; the mirror of {@link #padLeft}. */
    int padRight() {
        return mirrored ? sideFar : sideNear;
    }

    /**
     * {@code base} at a numeric weight (500 medium, 600 semi-bold) on Android 9+, where
     * Typeface.create(Typeface, int, boolean) exists; {@code fallback} on older versions.
     */
    private static Typeface weight(Typeface base, int weight, Typeface fallback) {
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(base, weight, false) : fallback;
    }

    /** A weight-500 version of the chosen font: real medium where Android offers it. */
    private static Typeface medium(String family, Typeface base) {
        Typeface w = weight(base, 500, null);
        if (w != null) return w;
        if ("sans-serif".equals(family)) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        if ("sans-serif-condensed".equals(family)) {
            return Typeface.create("sans-serif-condensed-medium", Typeface.NORMAL);
        }
        return Typeface.create(family, Typeface.BOLD);
    }

    /** Applies font, size, colour and (over dark wallpapers) a soft legibility shadow. */
    void style(TextView t, float sp, int color, boolean medium) {
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(medium ? faceMedium : face);
        // Text shadows are skipped in animation-free mode: they are costly to draw.
        if (lightText && !lite) t.setShadowLayer(shadowR, 0, shadowDy, 0x59000000);
    }

    /**
     * Whether a screen built with {@code o} would look the same (wallpaper or night mode may have
     * changed).
     */
    boolean sameAs(Look o) {
        return o != null && o.lightText == lightText && o.accent == accent && o.night == night
                && o.scrim == scrim && o.lite == lite;
    }

    /**
     * The accent colour: Material You's on Android 12+ when set to "auto", otherwise the chosen
     * colour, darkened for use on light wallpapers.
     */
    private static int accent(Context c, String value, boolean lightText) {
        int color = 0xFF6EC6FF;
        boolean resolved = false;
        if ("auto".equals(value)) {
            if (Build.VERSION.SDK_INT >= 31) {
                color = c.getColor(lightText ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
                resolved = true;
            }
        } else {
            try {
                color = Color.parseColor(value);
            } catch (Throwable ignored) {
            }
        }
        if (!resolved && !lightText) color = Ui.darken(color, 0.55f);
        return color | 0xFF000000;
    }

    /** Cached until the wallpaper changes. */
    private static boolean wallpaperLight(Context c) {
        WaterfallApp app = WaterfallApp.self;
        Boolean v = app.wallpaperLight;
        if (v == null) {
            v = wallpaperSupportsDarkText(c);
            app.wallpaperLight = v;
        }
        return v;
    }

    /**
     * The system's own verdict on the wallpaper, public since Android 12. Android 8.1 to 11 have the
     * same method but hide it, so there it is called by name; null if a phone doesn't allow that.
     */
    @TargetApi(27) // the only caller checks for Android 8.1 first
    private static Integer colorHints(WallpaperColors colors) {
        if (Build.VERSION.SDK_INT >= 31) return colors.getColorHints();
        try {
            return (Integer) WallpaperColors.class.getMethod("getColorHints").invoke(colors);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** Asks the system whether the wallpaper is bright enough for dark text (Android 8.1+). */
    @SuppressLint("InlinedApi") // the constant is copied into the app, so older versions have it too
    private static boolean wallpaperSupportsDarkText(Context c) {
        if (Build.VERSION.SDK_INT < 27) return false;
        try {
            WallpaperColors colors = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            if (colors == null) return false;
            Integer hints = colorHints(colors);
            if (hints != null) return (hints & WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0;
            // No hint: judge the main colour's brightness instead.
            int argb = colors.getPrimaryColor().toArgb();
            float lum = (0.299f * Color.red(argb) + 0.587f * Color.green(argb) + 0.114f * Color.blue(argb)) / 255f;
            return lum > 0.72f;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
