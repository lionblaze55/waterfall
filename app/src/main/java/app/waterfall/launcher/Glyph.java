/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Tiny canvas-drawn icons so the app ships no bitmap or third-party icon assets. */
final class Glyph extends Drawable {
    static final int PLAY = 0, PAUSE = 1, NEXT = 2, PREV = 3, SEARCH = 4, CLOSE = 5, FOLDER = 6, EQUALS = 7,
            TIMER = 8, PHONE = 9, LINK = 10, GEAR = 11, LOCK = 12, UNLOCK = 13,
            HEART = 14, HEART_ON = 15, BOOKMARK = 16, BOOKMARK_ON = 17;

    private final int type;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    /**
     * @param type one of the constants above
     * @param color the fill or line colour
     */
    Glyph(int type, int color) {
        this.type = type;
        paint.setColor(color);
    }

    /** Draws the glyph in the middle of its bounds. */
    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        // All glyphs are drawn relative to the centre (cx, cy) and the size s of the square they
        // sit in, so the coordinates below read as fractions of the icon: s * 0.25f is a quarter of
        // its width. That keeps every glyph sharp at any size without image files. To add one: add
        // a constant, a case here, and use it with new Glyph(TYPE, colour).
        float s = Math.min(b.width(), b.height());
        float cx = b.exactCenterX(), cy = b.exactCenterY();
        paint.setStyle(Paint.Style.FILL);
        path.reset();
        switch (type) {
            case PLAY:
                path.moveTo(cx - s * 0.16f, cy - s * 0.26f);
                path.lineTo(cx + s * 0.27f, cy);
                path.lineTo(cx - s * 0.16f, cy + s * 0.26f);
                path.close();
                c.drawPath(path, paint);
                break;
            case PAUSE:
                rect.set(cx - s * 0.20f, cy - s * 0.24f, cx - s * 0.06f, cy + s * 0.24f);
                c.drawRoundRect(rect, s * 0.03f, s * 0.03f, paint);
                rect.set(cx + s * 0.06f, cy - s * 0.24f, cx + s * 0.20f, cy + s * 0.24f);
                c.drawRoundRect(rect, s * 0.03f, s * 0.03f, paint);
                break;
            case NEXT:
            case PREV: {
                float d = type == NEXT ? 1f : -1f;
                path.moveTo(cx - d * s * 0.22f, cy - s * 0.20f);
                path.lineTo(cx + d * s * 0.10f, cy);
                path.lineTo(cx - d * s * 0.22f, cy + s * 0.20f);
                path.close();
                c.drawPath(path, paint);
                float x1 = cx + d * s * 0.14f, x2 = cx + d * s * 0.22f;
                rect.set(Math.min(x1, x2), cy - s * 0.20f, Math.max(x1, x2), cy + s * 0.20f);
                c.drawRoundRect(rect, s * 0.02f, s * 0.02f, paint);
                break;
            }
            case SEARCH:
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(s * 0.075f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                c.drawCircle(cx - s * 0.06f, cy - s * 0.06f, s * 0.19f, paint);
                c.drawLine(cx + s * 0.09f, cy + s * 0.09f, cx + s * 0.26f, cy + s * 0.26f, paint);
                break;
            case CLOSE:
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(s * 0.075f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(cx - s * 0.17f, cy - s * 0.17f, cx + s * 0.17f, cy + s * 0.17f, paint);
                c.drawLine(cx + s * 0.17f, cy - s * 0.17f, cx - s * 0.17f, cy + s * 0.17f, paint);
                break;
            case EQUALS:
                rect.set(cx - s * 0.22f, cy - s * 0.13f, cx + s * 0.22f, cy - s * 0.05f);
                c.drawRoundRect(rect, s * 0.03f, s * 0.03f, paint);
                rect.set(cx - s * 0.22f, cy + s * 0.05f, cx + s * 0.22f, cy + s * 0.13f);
                c.drawRoundRect(rect, s * 0.03f, s * 0.03f, paint);
                break;
            case TIMER:
                stroke(s);
                c.drawCircle(cx, cy + s * 0.03f, s * 0.22f, paint);
                c.drawLine(cx, cy + s * 0.03f, cx, cy - s * 0.10f, paint);
                c.drawLine(cx - s * 0.07f, cy - s * 0.29f, cx + s * 0.07f, cy - s * 0.29f, paint);
                break;
            case PHONE:
                stroke(s);
                paint.setStrokeWidth(s * 0.11f);
                path.moveTo(cx - s * 0.20f, cy - s * 0.22f);
                path.quadTo(cx - s * 0.26f, cy + s * 0.06f, cx + s * 0.20f, cy + s * 0.22f);
                c.drawPath(path, paint);
                break;
            case LINK:
                stroke(s);
                rect.set(cx - s * 0.30f, cy - s * 0.10f, cx + s * 0.02f, cy + s * 0.10f);
                c.drawRoundRect(rect, s * 0.10f, s * 0.10f, paint);
                rect.set(cx - s * 0.02f, cy - s * 0.10f, cx + s * 0.30f, cy + s * 0.10f);
                c.drawRoundRect(rect, s * 0.10f, s * 0.10f, paint);
                break;
            case GEAR:
                stroke(s);
                c.drawCircle(cx, cy, s * 0.17f, paint);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
                    c.drawLine(cx + cs * s * 0.20f, cy + sn * s * 0.20f,
                            cx + cs * s * 0.28f, cy + sn * s * 0.28f, paint);
                }
                break;
            case LOCK:
            case UNLOCK:
                rect.set(cx - s * 0.20f, cy - s * 0.04f, cx + s * 0.20f, cy + s * 0.26f);
                c.drawRoundRect(rect, s * 0.05f, s * 0.05f, paint);
                stroke(s);
                rect.set(cx - s * 0.13f, cy - s * 0.28f, cx + s * 0.13f, cy + s * 0.02f);
                if (type == LOCK) {
                    c.drawArc(rect, 180, 180, false, paint);
                    c.drawLine(cx - s * 0.13f, cy - s * 0.13f, cx - s * 0.13f, cy - s * 0.04f, paint);
                    c.drawLine(cx + s * 0.13f, cy - s * 0.13f, cx + s * 0.13f, cy - s * 0.04f, paint);
                } else {
                    rect.offset(s * 0.16f, -s * 0.04f);
                    c.drawArc(rect, 180, 180, false, paint);
                    c.drawLine(cx + s * 0.29f, cy - s * 0.17f, cx + s * 0.29f, cy - s * 0.10f, paint);
                }
                break;
            case HEART:
            case HEART_ON: {
                if (type == HEART) stroke(s);
                path.moveTo(cx, cy + s * 0.24f);
                path.cubicTo(cx - s * 0.36f, cy + s * 0.02f, cx - s * 0.26f, cy - s * 0.30f, cx, cy - s * 0.12f);
                path.cubicTo(cx + s * 0.26f, cy - s * 0.30f, cx + s * 0.36f, cy + s * 0.02f, cx, cy + s * 0.24f);
                path.close();
                c.drawPath(path, paint);
                break;
            }
            case BOOKMARK:
            case BOOKMARK_ON: {
                if (type == BOOKMARK) stroke(s);
                path.moveTo(cx - s * 0.17f, cy - s * 0.25f);
                path.lineTo(cx + s * 0.17f, cy - s * 0.25f);
                path.lineTo(cx + s * 0.17f, cy + s * 0.27f);
                path.lineTo(cx, cy + s * 0.13f);
                path.lineTo(cx - s * 0.17f, cy + s * 0.27f);
                path.close();
                c.drawPath(path, paint);
                break;
            }
            case FOLDER:
            default:
                rect.set(cx - s * 0.28f, cy - s * 0.16f, cx + s * 0.28f, cy + s * 0.24f);
                c.drawRoundRect(rect, s * 0.05f, s * 0.05f, paint);
                rect.set(cx - s * 0.28f, cy - s * 0.26f, cx - s * 0.02f, cy - s * 0.06f);
                c.drawRoundRect(rect, s * 0.05f, s * 0.05f, paint);
                break;
        }
    }

    /** Switches the paint to round-capped lines about 7% of the glyph size wide. */
    private void stroke(float s) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.07f);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        paint.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
