/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.view.MotionEvent;
import android.view.View;

/**
 * Lets a scrolling view report "pulled past its edge" as a swipe gesture. Scrolling views tell
 * their parents not to intercept once a drag starts, so {@link GestureRoot} never sees these.
 * Only pulls that begin while the view already rests on that edge count, so an ordinary scroll
 * that happens to reach the top or bottom never triggers a gesture.
 */
final class EdgePull implements View.OnTouchListener {
    private final GestureRoot.Host host;
    private final float threshold;
    /** fired: this touch has already triggered a gesture, so it can't trigger another. */
    private boolean tracking, fired, atTop, atBottom;
    private float startY;

    EdgePull(View v, GestureRoot.Host host) {
        this.host = host;
        threshold = Ui.dpf(v.getContext(), 56); // same as a one-finger swipe in GestureRoot
    }

    /** Starts tracking a touch and records whether the view already rests at its top or bottom. */
    private void begin(View v, MotionEvent e) {
        tracking = true;
        fired = false;
        startY = e.getRawY();
        atTop = !v.canScrollVertically(-1);
        atBottom = !v.canScrollVertically(1);
    }

    /** Returns true (keeping the touch from the view) only once a pull has triggered its gesture. */
    @Override
    public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(v, e);
                return false;
            case MotionEvent.ACTION_MOVE: {
                if (!tracking) begin(v, e);
                if (fired) return true;
                float dy = e.getRawY() - startY;
                if (Math.abs(dy) > threshold) {
                    boolean up = dy < 0;
                    if ((up ? atBottom : atTop) && host.canSwipe(up)) {
                        fired = true;
                        host.onSwipe(up);
                        return true;
                    }
                }
                return false;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean was = fired;
                tracking = false;
                fired = false;
                return was && e.getActionMasked() == MotionEvent.ACTION_CANCEL;
            }
            default:
                return fired;
        }
    }
}
