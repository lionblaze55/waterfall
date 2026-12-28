/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * One row of the home list: an app or a folder, with an optional notification preview. Handles
 * tap, long-press, swipe-to-open and drag-to-reorder itself.
 */
final class FavRow extends LinearLayout {

    /** What a row asks the home screen to do: open, show menus, reorder, open a notification. */
    interface Host {
        void onRowTap(FavRow r);

        /** Swiped sideways or held: open its menu. */
        void onRowMenu(FavRow r);

        void onRowDragStart(FavRow r);

        /** @param dy how far the finger is from where the drag began, in pixels, down is positive */
        void onRowDragMove(FavRow r, float dy);

        void onRowDragEnd(FavRow r);

        /** The preview line was tapped. */
        void onRowNotification(FavRow r, NotifStore.Item item);
    }

    // Touch state machine. A touch starts PENDING (might be a tap). Moving sideways toward the
    // screen middle makes it a SWIPE (opens the menu if it goes far enough). Holding still makes it
    // a MENU (the long-press menu opens), and moving after that starts a DRAG to reorder. Moving
    // any other way makes it DEAD: the touch is ignored until the finger lifts, so scrolling the
    // home screen never opens an app.
    private static final int IDLE = 0, PENDING = 1, SWIPE = 2, MENU = 3, DRAG = 4, DEAD = 5;

    final IconView icon;
    final TextView label;
    final TextView preview;

    AppEntry app;
    Prefs.Fav fav;
    boolean draggable = true;

    private final Look look;
    private final Host host;
    private final int slop;
    private final float openDistance;
    private int state = IDLE;
    // Finger positions on the screen: where the touch began (rx0, ry0), where it is now (lastRx,
    // lastRy), where it was when the menu opened (menuRx, menuRy) and when the drag began (dragY0).
    private float rx0, ry0, dragY0, lastRx, lastRy, menuRx, menuRy;
    /** The notification in the preview line, or null. */
    private NotifStore.Item shown;
    private FolderIcon folderIcon;

    private final Runnable longPress = this::onLongPress;

    /** An empty row: icon, then a column with the name and the notification preview. */
    FavRow(Context c, Look look, Host host) {
        super(c);
        this.look = look;
        this.host = host;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        openDistance = Ui.dpf(c, 56); // sideways swipe needed to open the app's menu (one row height)

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        // Clickable rows ignore pressed state handed down by their parents.
        setClickable(true);
        int padV = Ui.dp(c, 9), padH = Ui.dp(c, 10);
        setPadding(padH, padV, padH, padV);
        setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.16f), Ui.dpf(c, 16)));
        setMinimumHeight(look.iconPx + padV * 2);

        icon = new IconView(c);
        LayoutParams ilp = new LayoutParams(look.iconPx, look.iconPx);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        col.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
        LayoutParams clp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        int gap = look.hideIcons ? 0 : Ui.dp(c, 16);
        if (look.mirrored) clp.rightMargin = gap;
        else clp.leftMargin = gap;

        label = new TextView(c);
        look.style(label, look.labelSp, look.text, false);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setIncludeFontPadding(false);
        label.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
        col.addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        preview = new TextView(c);
        look.style(preview, Look.CAPTION_SP, look.sub, false);
        preview.setSingleLine(true);
        scrolling(preview);
        preview.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
        preview.setPadding(0, Ui.dp(c, 3), 0, 0);
        preview.setVisibility(GONE);
        preview.setOnClickListener(v -> {
            if (shown != null) host.onRowNotification(this, shown);
        });
        col.addView(preview, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // The left-handed layout puts the icon on the right.
        if (look.mirrored) {
            addView(col, clp);
            if (!look.hideIcons) addView(icon, ilp);
        } else {
            if (!look.hideIcons) addView(icon, ilp);
            addView(col, clp);
        }
    }

    /** The finger has been held still long enough: opens the row's menu. */
    private void onLongPress() {
        if (state != PENDING) return;
        state = MENU;
        menuRx = lastRx;
        menuRy = lastRy;
        setPressed(false);
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        Ui.haptic(this, HapticFeedbackConstants.LONG_PRESS);
        host.onRowMenu(this);
    }

    /**
     * Text too long for the row pans slowly across (after a short pause, then loops) so the whole
     * notification or track name can be read. Animation-free mode keeps a plain "…" instead.
     */
    private void scrolling(TextView t) {
        if (look.lite) {
            t.setEllipsize(TextUtils.TruncateAt.END);
            return;
        }
        t.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        t.setMarqueeRepeatLimit(-1);
        t.setHorizontalFadingEdgeEnabled(true);
        t.setFadingEdgeLength(Ui.dp(getContext(), 18));
        t.setSelected(true); // a marquee only runs on a selected (or focused) view
    }

    /** Re-setting the same text would restart the pan from the beginning on every update. */
    private static void setIfChanged(TextView t, CharSequence text) {
        if (!TextUtils.equals(t.getText(), text)) t.setText(text);
    }

    /** @param f the favorites entry this row represents, or null for a temporary row */
    void bindApp(AppEntry e, Prefs.Fav f) {
        app = e;
        fav = f;
        draggable = f != null;
        label.setText(e.label);
        setContentDescription(e.label);
        if (!look.hideIcons) WaterfallApp.self.icons.bind(icon, e);
    }

    /** Shows a folder: its name and a 2 by 2 preview of its first four apps. */
    void bindFolder(Prefs.Fav f, List<AppEntry> members) {
        app = null;
        fav = f;
        label.setText(f.name);
        setContentDescription(f.name);
        if (look.hideIcons) return;
        folderIcon = new FolderIcon(Ui.withAlpha(look.text, 0.16f));
        icon.setImageDrawable(folderIcon);
        int n = Math.min(4, members.size());
        for (int i = 0; i < n; i++) {
            int slot = i;
            FolderIcon target = folderIcon;
            WaterfallApp.self.icons.load(members.get(i), (key, bmp) -> target.set(slot, bmp));
        }
    }

    /** Shows the newest notification under the label, or clears it. */
    void setNotification(NotifStore.Item item, boolean showPreview, String prefix) {
        shown = item;
        boolean has = item != null;
        if (look.hideIcons) {
            CharSequence base = app != null ? app.label : (fav != null ? fav.name : "");
            label.setText(has ? base + "  •" : base);
        } else {
            icon.setDot(has, look.accent);
        }
        if (has && showPreview) {
            CharSequence line = item.line();
            setIfChanged(preview, prefix == null ? line : prefix + " \u00b7 " + line);
            preview.setVisibility(VISIBLE);
        } else {
            preview.setVisibility(GONE);
        }
    }

    // ---- touch ----------------------------------------------------------------------------

    /** The state machine described above: decides whether a touch is a tap, swipe, menu or drag. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float dir = look.mirrored ? -1f : 1f;
        lastRx = e.getRawX();
        lastRy = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                rx0 = e.getRawX();
                ry0 = e.getRawY();
                state = PENDING;
                drawableHotspotChanged(e.getX(), e.getY());
                setPressed(true);
                removeCallbacks(longPress);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - rx0, dy = e.getRawY() - ry0;
                if (state == PENDING) {
                    // Sideways and toward the inside of the screen (dir flips it for the
                    // left-handed layout), clearly more horizontal than vertical: a swipe. From
                    // here the row owns the touch, so the scroll view can't steal it.
                    if (dx * dir > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        state = SWIPE;
                        removeCallbacks(longPress);
                        setPressed(false);
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    } else if (Math.abs(dx) > slop * 3 || Math.abs(dy) > slop * 3 || e.getX() < -slop
                            || e.getY() < -slop || e.getX() > getWidth() + slop
                            || e.getY() > getHeight() + slop) {
                        // Small jitter still counts as a tap; a real slide abandons it.
                        state = DEAD;
                        removeCallbacks(longPress);
                        setPressed(false);
                    }
                } else if (state == MENU) {
                    // Moving after the long-press menu appeared turns it into a drag. Distance is
                    // measured from where the finger was when the menu opened, not where the touch
                    // began.
                    if (draggable && Math.hypot(lastRx - menuRx, lastRy - menuRy) > slop * 1.5f) {
                        state = DRAG;
                        dragY0 = e.getRawY();
                        host.onRowDragStart(this);
                    }
                }
                if (state == SWIPE) {
                    // The row follows the finger at 60% speed and stops a little short of the
                    // finger at the threshold, so it feels like it resists.
                    float t = Math.max(0f, Math.min(openDistance * 1.6f, dx * dir)) * 0.6f;
                    setTranslationX(t * dir);
                } else if (state == DRAG) {
                    host.onRowDragMove(this, e.getRawY() - dragY0);
                }
                return true;
            }

            case MotionEvent.ACTION_UP: {
                int was = state;
                finish();
                if (was == PENDING) {
                    host.onRowTap(this);
                } else if (was == SWIPE) {
                    // Let go far enough out: open the menu. Short swipes just spring back.
                    if ((e.getRawX() - rx0) * dir > openDistance) {
                        Ui.haptic(this, HapticFeedbackConstants.VIRTUAL_KEY);
                        host.onRowMenu(this);
                    }
                } else if (was == DRAG) {
                    host.onRowDragEnd(this);
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL: {
                int was = state;
                finish();
                if (was == DRAG) host.onRowDragEnd(this);
                return true;
            }

            default:
                return true;
        }
    }

    /** Ends any touch gesture: cancels the long-press timer and springs a swiped row back. */
    private void finish() {
        state = IDLE;
        removeCallbacks(longPress);
        setPressed(false);
        if (getTranslationX() != 0f) {
            if (look.lite) setTranslationX(0f);
            else animate().translationX(0f).setDuration(160).start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(longPress);
        super.onDetachedFromWindow();
    }
}
