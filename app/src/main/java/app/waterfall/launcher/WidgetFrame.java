/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Wraps a hosted app widget so a long-press anywhere on it opens Waterfall's widget menu. */
final class WidgetFrame extends FrameLayout {
    Runnable onLongPress;

    private final int slop;
    private float x0, y0;
    private boolean fired;
    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            fired = true;
            Ui.haptic(WidgetFrame.this, HapticFeedbackConstants.LONG_PRESS);
            if (onLongPress != null) onLongPress.run();
        }
    };

    WidgetFrame(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        track(e);
        return fired;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        return true;
    }

    /**
     * Arms the long-press timer on touch down and cancels it if the finger moves past the touch
     * slop or lifts.
     */
    private void track(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                fired = false;
                x0 = e.getX();
                y0 = e.getY();
                removeCallbacks(check);
                postDelayed(check, ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getX() - x0) > slop || Math.abs(e.getY() - y0) > slop) removeCallbacks(check);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(check);
                break;
            default:
                break;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(check);
        super.onDetachedFromWindow();
    }
}
