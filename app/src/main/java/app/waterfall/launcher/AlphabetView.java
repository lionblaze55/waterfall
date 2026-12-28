/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.Collections;
import java.util.List;

/**
 * The alphabet strip along the screen edge. While a finger rests on it the letters bulge away
 * from the edge in a wave centred on the finger, so the thumb never covers the letter it is on.
 */
final class AlphabetView extends View {

    /** Receives the strip's scrubbing events. Implemented by the home screen. */
    interface Host {
        /** A finger landed on the strip. */
        void onScrubStart();

        /** The finger is now on letter number {@code index}. */
        void onScrubLetter(int index);

        /** @return true while the host is in "pick an app" mode and the wave should hold still */
        boolean onScrubMove(float inward, float rawX, float rawY);

        /** The finger lifted, or Android took the touch away ({@code cancelled}). */
        void onScrubEnd(boolean cancelled);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float edge, amp, sigma, baseSize, column, maxStep, margin;
    private char[] letters = new char[0];
    private Host host;
    private boolean mirrored, lite;
    private int color = 0xFFFFFFFF, accent = 0xFF6EC6FF;
    private Typeface face = Typeface.DEFAULT, faceBold = Typeface.DEFAULT_BOLD; // bold = the medium weight
    private int padTop, padBottom;

    /** True while a finger is on the strip. */
    private boolean active;
    private float touchY;
    /** How far the wave is out: 0 at rest, 1 fully. */
    private float progress;
    /** The letter under the finger, as a position in {@link #letters}, or -1. */
    private int selected = -1;
    private ValueAnimator anim;

    AlphabetView(Context c) {
        super(c);
        edge = Ui.dpf(c, 46);     // touch zone width; also kept clear of the system back gesture
        amp = Ui.dpf(c, 60);      // how far the letter under the finger moves away from the edge
        sigma = Ui.dpf(c, 50);    // width of the wave: letters about this far away move ~60% as much
        baseSize = Ui.sp(c, 11.5f); // letter size at rest; follows the system font size
        column = Ui.dpf(c, 20);   // distance of the resting letters from the screen edge
        maxStep = Ui.dpf(c, 25);  // letter spacing on tall screens with few letters
        margin = Ui.dpf(c, 28);   // space kept free above the first and below the last letter
        paint.setTextAlign(Paint.Align.CENTER);
    }

    void setHost(Host h) {
        host = h;
    }

    /** Takes colours, fonts and the side of the screen from the current look. */
    void setLook(Look look) {
        mirrored = look.mirrored;
        lite = look.lite;
        color = look.text;
        accent = look.accent;
        face = look.face;
        faceBold = look.faceMedium;
        if (look.lightText && !look.lite) {
            paint.setShadowLayer(Ui.dpf(getContext(), 3), 0, Ui.dpf(getContext(), 1), 0x59000000);
        } else {
            paint.clearShadowLayer();
        }
        invalidate();
    }

    /** The letters to show: only those some app starts with. */
    void setLetters(List<Character> list) {
        char[] n = new char[list.size()];
        for (int i = 0; i < n.length; i++) n[i] = list.get(i).charValue();
        letters = n;
        if (selected >= n.length) selected = -1;
        invalidate();
    }

    /** Space to keep clear for the status bar and navigation bar, in pixels. */
    void setInsets(int top, int bottom) {
        padTop = top;
        padBottom = bottom;
        invalidate();
    }

    /** Vertical distance between letters: as large as fits, capped at {@link #maxStep}. */
    private float step() {
        int n = letters.length;
        if (n <= 1) return maxStep;
        float avail = getHeight() - padTop - padBottom - 2 * margin;
        return Math.max(1f, Math.min(maxStep, avail / (n - 1)));
    }

    /** Y of the first letter, so the column is centred between the system bars. */
    private float firstY() {
        float mid = (padTop + (getHeight() - padBottom)) / 2f;
        return mid - step() * (letters.length - 1) / 2f;
    }

    /** The letter nearest to a vertical touch position, clamped to the first and last letter. */
    private int indexAt(float y) {
        int n = letters.length;
        if (n == 0) return -1;
        int i = Math.round((y - firstY()) / step());
        return Math.max(0, Math.min(n - 1, i));
    }

    @SuppressLint("DrawAllocation") // only runs when the strip changes size, not while drawing
    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // Keep the system back gesture from stealing drags that start on the strip (Android 10+).
        if (Build.VERSION.SDK_INT >= 29) {
            int w = getWidth(), h = getHeight();
            int e = Math.round(edge);
            Rect strip = mirrored ? new Rect(0, 0, e, h) : new Rect(w - e, 0, w, h);
            setSystemGestureExclusionRects(Collections.singletonList(strip));
        }
    }

    /**
     * Draws each letter, moved out and enlarged by how close it is to the finger. The wave is a bell curve
     * (a Gaussian): g is 1 at the finger and falls towards 0 further away.
     */
    @Override
    protected void onDraw(Canvas canvas) {
        int n = letters.length;
        if (n == 0) return;
        float step = step(), y0 = firstY();
        int w = getWidth();
        for (int i = 0; i < n; i++) {
            float y = y0 + i * step;
            float g = 0f;
            if (progress > 0f) {
                float d = (y - touchY) / sigma;
                g = (float) Math.exp(-0.5f * d * d) * progress;
            }
            boolean sel = i == selected && progress > 0.05f;
            // Animation-free: no wave. Only the current letter jumps out beside the thumb.
            if (lite) g = sel ? 1f : 0f;
            float x = mirrored ? column + amp * g : w - column - amp * g;
            float size = baseSize * (1f + 0.9f * g);
            paint.setTextSize(size);
            paint.setTypeface(sel ? faceBold : face);
            int base = sel ? accent : color;
            float alpha = sel ? 1f : 0.6f + 0.4f * g;
            paint.setColor(Ui.withAlpha(base | 0xFF000000, alpha));
            // Text is placed by its baseline; 0.36 of the size below the middle centres a capital.
            canvas.drawText(letters, i, 1, x, y + size * 0.36f, paint);
        }
    }

    /** Animates the wave in (target 1) or out (target 0); instant in animation-free mode. */
    private void animateTo(float target) {
        if (anim != null) anim.cancel();
        if (lite) {
            progress = target;
            if (target == 0f && !active) selected = -1;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(progress, target);
        anim.setDuration(target > progress ? 140 : 260); // grow quickly, settle back slowly
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            progress = ((Float) a.getAnimatedValue()).floatValue();
            if (progress <= 0.001f && !active) selected = -1;
            invalidate();
        });
        anim.start();
    }

    /** Selects a letter and tells the host, but only when it changes, so each letter ticks once. */
    private void select(int index) {
        if (index < 0 || index == selected) return;
        selected = index;
        if (host != null) host.onScrubLetter(index);
    }

    /** Follows a finger that starts in the edge zone, from landing to lifting. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // inward: how far the finger is from the screen edge the strip sits on (left edge in
        // left-handed mode).
        float inward = mirrored ? e.getX() : getWidth() - e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // Only a touch that starts in the narrow edge zone belongs to the strip; anything
                // further in falls through to the list or home screen underneath. Once claimed, the
                // parent may not steal the gesture (no list scrolling while scrubbing).
                if (inward > edge || letters.length == 0 || host == null) return false;
                active = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                touchY = e.getY();
                selected = -1;
                animateTo(1f);
                host.onScrubStart();
                select(indexAt(touchY));
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!active) return false;
                // The host gets first say: once the finger has moved inward far enough it is
                // picking an app (ThumbPicker) and returns true, and the letters stop following the
                // finger.
                if (!host.onScrubMove(inward, e.getRawX(), e.getRawY())) {
                    touchY = e.getY();
                    select(indexAt(touchY));
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!active) return false;
                active = false;
                host.onScrubEnd(e.getActionMasked() == MotionEvent.ACTION_CANCEL);
                animateTo(0f);
                return true;
            default:
                return active;
        }
    }
}
