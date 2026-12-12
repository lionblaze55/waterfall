/*
 * Waterfall Launcher
 * Copyright (C) 2026 Waterfall contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.Toast;

/** Small stateless view helpers. */
final class Ui {
    private Ui() {}

    /** Animation-free mode: flat pressed states instead of ripples. Set from {@link Look}. */
    static boolean lite;

    /** Density-independent pixels to whole pixels. */
    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static float dpf(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    /** Scaled pixels (follow the user's font size setting) to pixels. */
    static float sp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().scaledDensity;
    }

    /** The colour with its opacity multiplied by {@code a} (0 to 1). */
    static int withAlpha(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(Color.alpha(color) * a)));
        return (color & 0x00FFFFFF) | (al << 24);
    }

    /** A filled rounded rectangle. */
    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Transparent background that ripples inside a rounded rect when pressed. */
    static Drawable pressable(int rippleColor, float radiusPx) {
        if (lite) return flat(0, rippleColor, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, round(0xFFFFFFFF, radiusPx));
    }

    /** Like {@link #pressable(int, float)} with a solid background colour. */
    static Drawable pressable(int bgColor, int rippleColor, float radiusPx) {
        if (lite) return flat(bgColor, rippleColor, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), round(bgColor, radiusPx),
                round(0xFFFFFFFF, radiusPx));
    }

    /** A static pressed highlight: no animation, nothing redrawn after the finger lifts. */
    private static Drawable flat(int bgColor, int pressColor, float radiusPx) {
        StateListDrawable s = new StateListDrawable();
        s.setExitFadeDuration(0);
        s.setEnterFadeDuration(0);
        int pressed = bgColor == 0 ? pressColor : blend(bgColor, pressColor);
        s.addState(new int[]{android.R.attr.state_pressed}, round(pressed, radiusPx));
        if (bgColor != 0) s.addState(new int[0], round(bgColor, radiusPx));
        return s;
    }

    /** Paints a translucent colour over an opaque one. */
    private static int blend(int base, int over) {
        float a = Color.alpha(over) / 255f;
        return Color.argb(Color.alpha(base),
                Math.round(Color.red(base) * (1 - a) + Color.red(over) * a),
                Math.round(Color.green(base) * (1 - a) + Color.green(over) * a),
                Math.round(Color.blue(base) * (1 - a) + Color.blue(over) * a));
    }

    /** Whether the system is in dark mode. */
    static boolean isNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** A short toast, safe to call with any context. */
    static void toast(Context c, CharSequence s) {
        Toast.makeText(c.getApplicationContext(), s, Toast.LENGTH_SHORT).show();
    }

    /** A haptic tick, unless the user turned vibration feedback off. */
    static void haptic(View v, int kind) {
        if (v == null) return;
        if (!WaterfallApp.self.prefs.b(Prefs.HAPTICS, true)) return;
        try {
            v.performHapticFeedback(kind);
        } catch (Throwable ignored) {
        }
    }

    /** Multiplies the red, green and blue channels by {@code f}. */
    static int darken(int color, float f) {
        return Color.argb(Color.alpha(color), Math.round(Color.red(color) * f),
                Math.round(Color.green(color) * f), Math.round(Color.blue(color) * f));
    }
}
