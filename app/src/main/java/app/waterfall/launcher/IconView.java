/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.ImageView;

/** An app icon that can carry a small notification dot in its corner. */
final class IconView extends ImageView {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean dot;

    IconView(Context c) {
        super(c);
        setScaleType(ScaleType.FIT_CENTER);
    }

    void setDot(boolean show, int color) {
        if (dot == show && paint.getColor() == color) return;
        dot = show;
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!dot) return;
        float r = Math.max(getWidth(), 1) * 0.12f;
        canvas.drawCircle(getWidth() - r * 1.05f, r * 1.05f, r, paint);
    }
}
