/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.appwidget.AppWidgetHostView;

import android.appwidget.AppWidgetManager;

import android.appwidget.AppWidgetProviderInfo;

import android.content.Intent;

import android.view.View;

import android.view.ViewGroup;

import android.widget.FrameLayout;

import android.widget.LinearLayout;

import java.util.ArrayList;

/**
 * The blocks at the top of the home screen: the built-in ones (clock, date, glance, media) and app
 * widgets, in the user's order, with the long-press menu to move them and the flow for adding
 * widgets.
 */
final class HomeBlocks {
    private final HomeActivity home;

    HomeBlocks(HomeActivity home) {
        this.home = home;
    }

    /** A block whose content is hidden (switched off, nothing playing...) takes no space. */
    void syncBlocks() {
        if (home.widgetBox == null) return;
        boolean first = true;
        for (int i = 0; i < home.widgetBox.getChildCount(); i++) {
            View f = home.widgetBox.getChildAt(i);
            // Each block sits in a WidgetFrame (for the long-press menu). The frame follows its
            // content: if the clock is switched off or nothing is playing, the frame disappears
            // too, so it leaves no gap.
            View inner = f instanceof ViewGroup && ((ViewGroup) f).getChildCount() > 0
                    ? ((ViewGroup) f).getChildAt(0) : null;
            boolean show = inner != null && inner.getVisibility() != View.GONE;
            f.setVisibility(show ? View.VISIBLE : View.GONE);
            if (!show) continue;
            // Text blocks sit close together; anything next to a widget gets more room.
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) f.getLayoutParams();
            String id = (String) f.getTag();
            int gap;
            if (first) gap = 0;
            else if (isTextBlock(id) && isTextBlock(prevVisibleTag(i))) gap = HeaderWidget.MEDIA.equals(id) ? 16 : 4;
            else gap = 16;
            int px = Ui.dp(home, gap);
            if (lp.topMargin != px) {
                lp.topMargin = px;
                f.setLayoutParams(lp);
            }
            first = false;
        }
    }

    /** The id of the nearest visible block above position {@code i}, or null. */
    String prevVisibleTag(int i) {
        for (int j = i - 1; j >= 0; j--) {
            View v = home.widgetBox.getChildAt(j);
            if (v.getVisibility() == View.VISIBLE) return (String) v.getTag();
        }
        return null;
    }

    /** True for the built-in blocks drawn as text (everything except widgets). */
    static boolean isTextBlock(String id) {
        return id != null && !id.startsWith("w:");
    }

    /** Rebuilds every block; kept as the name older code calls. */
    void rebuildWidgets() {
        rebuildBlocks();
    }

    /** Lays out the built-in blocks and widgets in the saved order, each long-pressable. */
    void rebuildBlocks() {
        home.widgetBox.removeAllViews();
        int rowPad = Ui.dp(home, 10);
        boolean pruned = false;
        // First drop widgets whose app was uninstalled: Android no longer knows their id, and
        // showing them would leave an empty box. Iterates over a copy because it removes from the
        // list.
        for (Prefs.Widget w : new ArrayList<>(home.prefs.widgets)) {
            AppWidgetProviderInfo info = null;
            try {
                info = home.widgetMgr.getAppWidgetInfo(w.id);
            } catch (Throwable ignored) {
            }
            if (info == null) {
                // The providing app is gone.
                try {
                    home.widgetHost.deleteAppWidgetId(w.id);
                } catch (Throwable ignored) {
                }
                home.prefs.widgets.remove(w);
                pruned = true;
            }
        }
        if (pruned) home.prefs.saveWidgets();

        // Then lay out every block in the saved order (Prefs.layout() fills in any built-in block
        // missing from the saved order, and appends new widgets at the end). Built-in blocks are
        // existing HeaderWidget views moved into a fresh frame; widgets get a new host view each
        // time.
        for (final String id : home.prefs.layout()) {
            final WidgetFrame frame = new WidgetFrame(home);
            frame.setTag(id);
            int height = ViewGroup.LayoutParams.WRAP_CONTENT;
            View inner = home.header.view(id);
            if (inner != null) {
                if (inner.getParent() instanceof ViewGroup) ((ViewGroup) inner.getParent()).removeView(inner);
                frame.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                final Prefs.Widget w = widgetFor(id);
                if (w == null) continue;
                try {
                    AppWidgetProviderInfo info = home.widgetMgr.getAppWidgetInfo(w.id);
                    AppWidgetHostView hv = home.widgetHost.createView(home.getApplicationContext(), w.id, info);
                    hv.setAppWidget(w.id, info);
                    frame.addView(hv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                    // Tell the widget the size it actually has, so it can pick a suitable layout:
                    // the screen width minus the side margins and alphabet strip, and the height
                    // the person chose.
                    int widthDp = Math.max(120, home.getResources().getConfiguration().screenWidthDp - 100);
                    hv.updateAppWidgetSize(null, widthDp, w.heightDp, widthDp, w.heightDp);
                    height = Ui.dp(home, w.heightDp);
                } catch (Throwable t) {
                    continue;
                }
            }
            frame.onLongPress = new Runnable() {
                @Override
                public void run() {
                    showBlockMenu(id, frame);
                }
            };
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
            lp.setMargins(rowPad, 0, rowPad, 0);
            home.widgetBox.addView(frame, lp);
        }
        syncBlocks();
        home.markSynced();
    }

    /** The saved widget for a layout key such as "w:42", or null for built-in blocks. */
    Prefs.Widget widgetFor(String key) {
        for (Prefs.Widget w : home.prefs.widgets) {
            if (Prefs.widgetKey(w.id).equals(key)) return w;
        }
        return null;
    }

    /** Whether a block currently shows on screen; hidden blocks are skipped when moving. */
    boolean blockShown(String id) {
        for (int i = 0; i < home.widgetBox.getChildCount(); i++) {
            View v = home.widgetBox.getChildAt(i);
            if (id.equals(v.getTag())) return v.getVisibility() == View.VISIBLE;
        }
        return false;
    }

    /** Moves a block one visible place up or down. Returns false at the end of the list. */
    boolean moveBlock(String id, boolean up) {
        ArrayList<String> order = home.prefs.layout();
        int i = order.indexOf(id);
        if (i < 0) return false;
        int j = i;
        do {
            j += up ? -1 : 1;
        // Skip blocks that are switched off or empty: moving past something invisible would look
        // like nothing happened.
        } while (j >= 0 && j < order.size() && !blockShown(order.get(j)));
        if (j < 0 || j >= order.size()) return false;
        order.remove(i);
        order.add(j, id);
        home.prefs.saveLayout(order);
        rebuildBlocks();
        return true;
    }

    /**
     * Long-press menu for any home block. Built-in blocks can only be moved here: they are turned
     * on and off in settings. Widgets can also be resized or removed.
     */
    void showBlockMenu(final String id, View anchor) {
        final Prefs.Widget w = widgetFor(id);
        Sheet s = home.newSheet();
        s.title(null, w != null ? widgetName(w) : HeaderWidget.label(id));
        s.action("Move up", new Runnable() {
            @Override
            public void run() {
                if (!moveBlock(id, true)) Ui.toast(home, "Already at the top");
            }
        });
        s.action("Move down", new Runnable() {
            @Override
            public void run() {
                if (!moveBlock(id, false)) Ui.toast(home, "Already at the bottom");
            }
        });
        if (w != null) {
            s.action("Make taller", new Runnable() {
                @Override
                public void run() {
                    w.heightDp = Math.min(480, w.heightDp + 32); // 32 dp steps, up to 480 dp
                    home.prefs.saveWidgets();
                    rebuildBlocks();
                }
            });
            s.action("Make shorter", new Runnable() {
                @Override
                public void run() {
                    w.heightDp = Math.max(56, w.heightDp - 32); // down to 56 dp, about one row
                    home.prefs.saveWidgets();
                    rebuildBlocks();
                }
            });
            s.action("Remove widget", new Runnable() {
                @Override
                public void run() {
                    try {
                        home.widgetHost.deleteAppWidgetId(w.id);
                    } catch (Throwable ignored) {
                    }
                    home.prefs.widgets.remove(w);
                    home.prefs.saveWidgets();
                    rebuildBlocks();
                }
            });
        } else {
            s.action("Turn on or off in settings", new Runnable() {
                @Override
                public void run() {
                    home.openSettings();
                }
            });
        }
        s.show(anchor);
    }

    /** The widget's own label, for its menu title. */
    String widgetName(Prefs.Widget w) {
        try {
            AppWidgetProviderInfo info = home.widgetMgr.getAppWidgetInfo(w.id);
            if (info != null) {
                String l = info.loadLabel(home.getPackageManager());
                if (l != null && l.length() > 0) return l;
            }
        } catch (Throwable ignored) {
        }
        return "Widget";
    }

    /** Opens the full-screen picker with live previews; the choice comes back in onActivityResult. */
    void showWidgetPicker() {
        try {
            home.startActivityForResult(new Intent(home, WidgetPickerActivity.class), HomeActivity.REQ_PICK_WIDGET);
            if (home.look.lite) home.overridePendingTransition(0, 0);
        } catch (Throwable t) {
            Ui.toast(home, "Couldn\u2019t open the widget list");
        }
    }

    /**
     * Starts adding a widget: binds it directly if allowed, otherwise asks the user for permission
     * first.
     */
    void beginAddWidget(AppWidgetProviderInfo info) {
        int id;
        try {
            id = home.widgetHost.allocateAppWidgetId();
        } catch (Throwable t) {
            Ui.toast(home, "Couldn’t add that widget");
            return;
        }
        boolean bound = false;
        try {
            // Allowed without asking only if the person has already ticked "always allow" for
            // Waterfall in Android's prompt. Otherwise the prompt is shown, and the id is
            // remembered in case the activity is recreated before it returns.
            bound = home.widgetMgr.bindAppWidgetIdIfAllowed(id, info.provider);
        } catch (Throwable ignored) {
        }
        if (bound) {
            configureOrAddWidget(id);
            return;
        }
        home.prefs.put(Prefs.PENDING_WIDGET, id);
        try {
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
            home.startActivityForResult(i, HomeActivity.REQ_BIND_WIDGET);
        } catch (Throwable t) {
            dropWidgetId(id);
            Ui.toast(home, "Couldn’t add that widget");
        }
    }

    /**
     * After binding: opens the widget's own setup screen if it has one, otherwise adds it straight
     * away.
     */
    void configureOrAddWidget(int id) {
        AppWidgetProviderInfo info = null;
        try {
            info = home.widgetMgr.getAppWidgetInfo(id);
        } catch (Throwable ignored) {
        }
        if (info == null) {
            dropWidgetId(id);
            Ui.toast(home, "Couldn’t add that widget");
            return;
        }
        if (info.configure != null) {
            home.prefs.put(Prefs.PENDING_WIDGET, id);
            try {
                home.widgetHost.startAppWidgetConfigureActivityForResult(home, id, 0,
                        HomeActivity.REQ_CONFIG_WIDGET, null);
                return;
            } catch (Throwable ignored) {
                // Fall through and add it unconfigured.
            }
        }
        addWidget(id, info);
    }

    /**
     * Saves a bound widget at its natural height (64 to 320 dp) and shows it at the bottom of the
     * blocks.
     */
    void addWidget(int id, AppWidgetProviderInfo info) {
        float density = home.getResources().getDisplayMetrics().density;
        Prefs.Widget w = new Prefs.Widget();
        w.id = id;
        // minHeight is in pixels; convert to dp and keep it between 64 and 320 dp. The person can
        // resize it afterwards from the block menu.
        w.heightDp = Math.max(64, Math.min(320, Math.round(info.minHeight / density)));
        home.prefs.widgets.add(w);
        home.prefs.put(Prefs.PENDING_WIDGET, -1);
        home.prefs.saveWidgets();
        rebuildWidgets();
    }

    /** Releases a widget id after the user backed out of binding or setup. */
    void dropWidgetId(int id) {
        try {
            home.widgetHost.deleteAppWidgetId(id);
        } catch (Throwable ignored) {
        }
        home.prefs.put(Prefs.PENDING_WIDGET, -1);
        home.markSynced();
    }
}
