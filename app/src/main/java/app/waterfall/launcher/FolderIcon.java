/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** A rounded tile showing up to four member icons in a 2x2 grid. */
final class FolderIcon extends Drawable {
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] icons = new Bitmap[4];
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();

    /** @param bgColor colour of the rounded tile behind the four app icons */
    FolderIcon(int bgColor) {
        bg.setColor(bgColor);
    }

    /** Puts an app's icon in one of the four places, 0 to 3. */
    void set(int slot, Bitmap bmp) {
        if (slot < 0 || slot >= icons.length) return;
        icons[slot] = bmp;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float s = Math.min(b.width(), b.height());
        rect.set(b.left, b.top, b.left + s, b.top + s);
        c.drawRoundRect(rect, s * 0.26f, s * 0.26f, bg);
        // Everything is a fraction of the tile's size, so it looks the same at any icon size.
        float pad = s * 0.14f, gap = s * 0.08f;
        float cell = (s - 2 * pad - gap) / 2f;
        for (int i = 0; i < 4; i++) {
            Bitmap bmp = icons[i];
            if (bmp == null || bmp.isRecycled()) continue;
            float x = b.left + pad + (i % 2) * (cell + gap);
            float y = b.top + pad + (i / 2) * (cell + gap);
            dst.set(x, y, x + cell, y + cell);
            c.drawBitmap(bmp, null, dst, bmpPaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        bmpPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        bmpPaint.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
