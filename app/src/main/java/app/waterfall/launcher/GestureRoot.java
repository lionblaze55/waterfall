/*
 * Waterfall Launcher
 *
 * The two-finger swipe test is translated from Fokus Launcher's ui/home/TwoFingerSwipe.kt
 * (https://github.com/luantak/fokuslauncher), Copyright (C) Paul Scheduikat and Fokus
 * contributors, GPL-3.0-only.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/** Root container that turns decisive vertical swipes (one or two fingers) into gestures. */
final class GestureRoot extends FrameLayout {

    /** Decides whether a swipe counts right now and what it does. */
    interface Host {
        /**
         * @return true if a one-finger swipe in this direction should be taken over by the home
         * screen
         */
        boolean canSwipe(boolean up);

        void onSwipe(boolean up);

        /** @return true if a two-finger swipe in this direction does something */
        boolean onTwoFingerSwipe(boolean up);
    }

    private final Host host;
    private final float threshold, twoThreshold;
    private float x0, y0;
    private boolean down, fired;

    // Two-finger tracking.
    private int idA = -1, idB = -1;
    private float ax0, ay0, bx0, by0;
    private boolean twoFired;

    GestureRoot(Context c, Host host) {
        super(c);
        this.host = host;
        threshold = Ui.dpf(c, 56);    // one-finger swipe distance, about one list row
        twoThreshold = Ui.dpf(c, 72); // longer for two fingers, so a sloppy pinch doesn't count
    }

    @Override
    // Android asks a parent view about each touch before its children get it. Returning false lets
    // the touch through to the rows, the list or widgets as normal; returning true (a swipe was
    // recognised) cancels it for them and sends the rest of the gesture to onTouchEvent here. That
    // is how a swipe can start on top of an app without opening it.
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return track(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        return true;
    }

    /**
     * Watches every touch; returns true once a swipe is recognised, which steals the touch from the
     * child views underneath.
     */
    private boolean track(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getX();
                y0 = e.getY();
                down = true;
                fired = false;
                idA = idB = -1;
                twoFired = false;
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2 && !fired) {
                    idA = e.getPointerId(0);
                    idB = e.getPointerId(1);
                    ax0 = e.getX(0);
                    ay0 = e.getY(0);
                    bx0 = e.getX(1);
                    by0 = e.getY(1);
                } else {
                    idA = idB = -1; // three fingers or more: not ours
                }
                return twoFired;
            case MotionEvent.ACTION_POINTER_UP:
                return twoFired;
            case MotionEvent.ACTION_MOVE: {
                if (idA >= 0 && e.getPointerCount() == 2) return trackTwo(e);
                if (twoFired) return true;
                if (!down || fired || e.getPointerCount() > 1) return false;
                float dx = e.getX() - x0, dy = e.getY() - y0;
                // Mostly vertical: within about 30 degrees of straight up or down.
                if (Math.abs(dy) > threshold && Math.abs(dy) > 1.8f * Math.abs(dx)) {
                    boolean up = dy < 0;
                    // The host can refuse: for example, swiping down in the app list should scroll
                    // the list unless it is already at the top.
                    if (host.canSwipe(up)) {
                        fired = true;
                        host.onSwipe(up);
                        return true;
                    }
                }
                return false;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                down = false;
                idA = idB = -1;
                return twoFired;
            default:
                return false;
        }
    }

    /** Both fingers must travel together the same way; pinches and spreads don't count. */
    private boolean trackTwo(MotionEvent e) {
        if (twoFired) return true;
        int ia = e.findPointerIndex(idA), ib = e.findPointerIndex(idB);
        if (ia < 0 || ib < 0) return false;
        float adx = e.getX(ia) - ax0, ady = e.getY(ia) - ay0;
        float bdx = e.getX(ib) - bx0, bdy = e.getY(ib) - by0;
        float mx = (adx + bdx) / 2f, my = (ady + bdy) / 2f;
        if (Math.abs(mx) >= Math.abs(my)) return false;      // only vertical swipes are used
        if (Math.abs(my) < twoThreshold) return false;
        if (ady * bdy <= 0f) return false;                    // opposite directions: a pinch
        if (Math.abs(ady) < twoThreshold / 2f || Math.abs(bdy) < twoThreshold / 2f) return false;
        if (Math.abs(adx - bdx) > twoThreshold) return false; // fingers drifting apart sideways
        if (host.onTwoFingerSwipe(my < 0)) {
            twoFired = true;
            fired = true;
            return true;
        }
        return false;
    }
}
