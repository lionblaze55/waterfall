/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A floating card shown inside the home screen: app pop-ups, folders, menus and pickers.
 * Built as a plain view (not a window) so a long-press can flow straight into a drag.
 */
final class Sheet {
    final HomeActivity host;
    final Look look;
    final FrameLayout scrim;
    final ScrollView scroll;
    final LinearLayout box;
    Runnable onDismiss;
    private boolean gone;

    /** Creates an empty card; add rows with the builder methods, then {@link #show}. */
    Sheet(HomeActivity host) {
        this.host = host;
        this.look = host.look;
        scrim = new FrameLayout(host);
        scrim.setBackgroundColor(0x40000000);
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss(true);
            }
        });
        scrim.setSoundEffectsEnabled(false);
        scroll = new ScrollView(host);
        scroll.setBackground(Ui.round(look.cardBg, Ui.dpf(host, 24)));
        scroll.setClipToOutline(true);
        if (!look.lite) scroll.setElevation(Ui.dpf(host, 10));
        scroll.setClickable(true);
        scroll.setVerticalScrollBarEnabled(false);
        box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(host, 8);
        box.setPadding(p, p, p, p);
        scroll.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // ---- content builders -------------------------------------------------------------------

    /** A bold title row, with an optional 30 dp icon. */
    Sheet title(Drawable icon, CharSequence text) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(host, 12), Ui.dp(host, 10), Ui.dp(host, 12), Ui.dp(host, 8));
        if (icon != null) {
            ImageView iv = new ImageView(host);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(host, 30), Ui.dp(host, 30));
            lp.rightMargin = Ui.dp(host, 12);
            row.addView(iv, lp);
        }
        TextView tv = new TextView(host);
        tv.setText(text);
        tv.setTextSize(17f);
        tv.setTextColor(look.cardText);
        tv.setTypeface(look.faceMedium);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(row);
        return this;
    }

    /** A paragraph of explanatory text. */
    Sheet text(CharSequence text) {
        TextView tv = new TextView(host);
        tv.setText(text);
        tv.setTextSize(15f);
        tv.setTextColor(look.cardText);
        tv.setTypeface(look.face);
        tv.setLineSpacing(Ui.dpf(host, 3), 1f);
        tv.setPadding(Ui.dp(host, 12), Ui.dp(host, 4), Ui.dp(host, 12), Ui.dp(host, 10));
        box.addView(tv);
        return this;
    }

    /** A thin line between groups of rows. */
    Sheet divider() {
        View v = new View(host);
        v.setBackgroundColor(look.cardLine);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Ui.dp(host, 1)));
        lp.setMargins(Ui.dp(host, 12), Ui.dp(host, 6), Ui.dp(host, 12), Ui.dp(host, 6));
        box.addView(v, lp);
        return this;
    }

    /** A plain text action. The sheet closes before the action runs. */
    Sheet action(CharSequence text, Runnable run) {
        return action(text, run, true);
    }

    /** A tappable row. With {@code closes} true the card closes before {@code run} runs. */
    Sheet action(CharSequence text, final Runnable run, final boolean closes) {
        TextView tv = new TextView(host);
        tv.setText(text);
        tv.setTextSize(16f);
        tv.setTextColor(look.cardText);
        tv.setTypeface(look.face);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setMinHeight(Ui.dp(host, 46));
        tv.setPadding(Ui.dp(host, 12), 0, Ui.dp(host, 12), 0);
        tv.setBackground(Ui.pressable(look.cardPress, Ui.dpf(host, 14)));
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (gone) return;
                if (closes) dismiss(true);
                run.run();
            }
        });
        box.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    /**
     * A row with an optional icon, a title, an optional second line and an optional trailing
     * button (used for "dismiss notification"). Returns the icon view so callers can bind into it.
     */
    ImageView row(Drawable icon, boolean iconSlot, CharSequence title, CharSequence sub, final Runnable onClick,
                  final Runnable onLongClick, final Runnable onTrailing) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(host, 50));
        row.setPadding(Ui.dp(host, 12), Ui.dp(host, 6), Ui.dp(host, 6), Ui.dp(host, 6));
        row.setBackground(Ui.pressable(look.cardPress, Ui.dpf(host, 14)));
        ImageView iv = null;
        if (iconSlot) {
            iv = new IconView(host);
            if (icon != null) iv.setImageDrawable(icon);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(host, 30), Ui.dp(host, 30));
            lp.rightMargin = Ui.dp(host, 14);
            row.addView(iv, lp);
        }
        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(host);
        t.setText(title);
        t.setTextSize(16f);
        t.setTextColor(look.cardText);
        t.setTypeface(look.face);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);
        if (sub != null && sub.length() > 0) {
            TextView s = new TextView(host);
            s.setText(sub);
            s.setTextSize(14f);
            s.setTextColor(look.cardSub);
            s.setTypeface(look.face);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(s);
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.dp(host, 6);
        row.addView(col, clp);
        if (onTrailing != null) {
            ImageView x = new ImageView(host);
            x.setImageDrawable(new Glyph(Glyph.CLOSE, look.cardSub));
            x.setBackground(Ui.pressable(look.cardPress, Ui.dpf(host, 18)));
            x.setContentDescription("Dismiss");
            x.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (gone) return;
                    onTrailing.run();
                }
            });
            row.addView(x, new LinearLayout.LayoutParams(Ui.dp(host, 38), Ui.dp(host, 38)));
        }
        if (onClick != null) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (gone) return;
                    dismiss(true);
                    onClick.run();
                }
            });
        }
        if (onLongClick != null) {
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    if (gone) return true;
                    onLongClick.run();
                    return true;
                }
            });
        }
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return iv;
    }

    // ---- show / dismiss -----------------------------------------------------------------------

    /** Places the card next to {@code anchor}, or centred when there is no anchor. */
    void show(View anchor) {
        FrameLayout root = host.root;
        int rootW = root.getWidth(), rootH = root.getHeight();
        if (rootW == 0 || rootH == 0) {
            rootW = host.getResources().getDisplayMetrics().widthPixels;
            rootH = host.getResources().getDisplayMetrics().heightPixels;
        }
        int margin = Ui.dp(host, 16);
        // Placement: at most 340 dp wide, never under the status or navigation bar. Measure the
        // card first to know its height, then put it just below the thing that was long-pressed; if
        // that would run off the bottom, just above it; if neither fits, as low as it can go. With
        // no anchor it is centred. The card scrolls if its content is taller than the screen.
        int w = Math.min(rootW - 2 * margin, Ui.dp(host, 340));
        int topLimit = host.insetTop + margin;
        int bottomLimit = rootH - host.insetBottom - margin;
        int maxH = Math.max(Ui.dp(host, 160), bottomLimit - topLimit);
        scroll.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int h = Math.min(maxH, scroll.getMeasuredHeight());

        int left, top;
        boolean above = false;
        if (anchor != null && anchor.isAttachedToWindow()) {
            int[] a = new int[2], r = new int[2];
            anchor.getLocationInWindow(a);
            root.getLocationInWindow(r);
            int aTop = a[1] - r[1], aBottom = aTop + anchor.getHeight();
            left = look.mirrored ? rootW - w - margin : margin;
            top = aBottom + Ui.dp(host, 4);
            if (top + h > bottomLimit) {
                int up = aTop - h - Ui.dp(host, 4);
                if (up >= topLimit) {
                    top = up;
                    above = true;
                } else {
                    top = Math.max(topLimit, bottomLimit - h);
                }
            }
        } else {
            left = (rootW - w) / 2;
            top = Math.max(topLimit, topLimit + (bottomLimit - topLimit - h) / 2);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = left;
        lp.topMargin = top;
        scrim.addView(scroll, lp);
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        if (look.lite) return;
        // Grow out of the corner nearest the anchor (top when below it, bottom when above), so the
        // card visibly comes from what was pressed.
        scroll.setPivotX(anchor == null ? w / 2f : (look.mirrored ? w : 0));
        scroll.setPivotY(anchor == null ? h / 2f : (above ? h : 0));
        scroll.setAlpha(0f);
        scroll.setScaleX(0.92f);
        scroll.setScaleY(0.92f);
        scroll.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).withLayer()
                .setInterpolator(new DecelerateInterpolator(1.8f)).start();
        scrim.setAlpha(1f);
    }

    /**
     * Closes the card (a quick fade unless {@code animated} is false or in animation-free mode) and
     * runs {@link #onDismiss}. Safe to call twice.
     */
    void dismiss(boolean animated) {
        if (gone) return;
        gone = true;
        host.onSheetDismissed(this);
        final ViewGroup parent = (ViewGroup) scrim.getParent();
        scrim.setClickable(false);
        if (parent == null) {
            if (onDismiss != null) onDismiss.run();
            return;
        }
        if (!animated || look.lite) {
            parent.removeView(scrim);
        } else {
            scrim.animate().alpha(0f).setDuration(120).withEndAction(new Runnable() {
                @Override
                public void run() {
                    ViewGroup p = (ViewGroup) scrim.getParent();
                    if (p != null) p.removeView(scrim);
                }
            }).start();
        }
        if (onDismiss != null) onDismiss.run();
    }
}
