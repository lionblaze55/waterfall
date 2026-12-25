/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.view.HapticFeedbackConstants;
import android.view.View;

/**
 * Picking an app with the thumb: after scrubbing the alphabet strip, sliding inward highlights the
 * app under the thumb (list or grid), scrolls near the edges, and opens it on release.
 */
final class ThumbPicker {
    private final HomeActivity home;

    ThumbPicker(HomeActivity home) {
        this.home = home;
    }

    /** How far from the screen edge the thumb must move to start picking apps. */
    static final float ENTER_DP = 92;
    /** Moving back closer than this to the edge returns to letter scrubbing. */
    static final float LEAVE_DP = 60;
    /** Within this distance of the list's top or bottom edge, the list keeps scrolling. */
    static final float EDGE_ZONE_DP = 64;
    /** How far the list scrolls per frame while the thumb rests in an edge zone. */
    static final float EDGE_STEP_DP = 9;

    /** True while the thumb has moved off the letters into the list to choose an app. */
    boolean active() {
        return picking;
    }

    /** Drops the picking state without touching any views (used while the screen is rebuilt). */
    void forget() {
        picking = false;
    }

    /** Ends any pick in progress and clears the highlight (a new scrub is starting). */
    void reset() {
        picking = false;
        setHighlight(-1);
    }

    /**
     * Follows the thumb while it is on the alphabet strip. Once it moves {@link #ENTER_DP} inward
     * from the screen edge it starts picking apps in the list; moving back within
     * {@link #LEAVE_DP} returns to letter scrubbing. The gap between the two stops the mode from
     * flickering when the thumb rests near the boundary.
     *
     * @param inward distance of the thumb from the screen edge, in pixels
     * @return true while picking, so the strip holds its wave still
     */
    boolean move(float inward, float rawX, float rawY) {
        boolean was = picking;
        if (!picking && inward > Ui.dpf(home, ENTER_DP)) {
            picking = true;
        } else if (picking && inward < Ui.dpf(home, LEAVE_DP)) {
            picking = false;
            setHighlight(-1);
        }
        if (picking) {
            pickRawX = rawX;
            pickRawY = rawY;
            updatePick();
            // Start the edge-scroll loop when picking begins or the thumb enters an edge zone;
            // removing first makes sure only one loop ever runs.
            if (!was || scrollZone() != 0) {
                home.appList.list.removeCallbacks(edgeScroll);
                home.appList.list.postOnAnimation(edgeScroll);
            }
        }
        return picking;
    }

    /** The thumb lifted: opens the highlighted app if it was picking, unless the touch was cancelled. */
    void end(boolean cancelled) {
        DrawerAdapter adapter = home.appList.adapter;
        int pos = adapter.highlight;
        // Only a real lift while picking opens something. A cancelled touch (a call coming in, the
        // system taking the gesture) or a lift while still on the letters just clears the
        // highlight.
        boolean go = picking && !cancelled && pos >= 0;
        picking = false;
        home.appList.list.removeCallbacks(edgeScroll);
        if (go) {
            int cell = adapter.highlightCell;
            AppEntry e = DrawerAdapter.appOf(adapter.itemAt(pos, cell));
            View child = childFor(pos);
            View from = child;
            // Launch from the icon rather than the whole row, so the opening animation grows out of
            // the icon.
            if (child instanceof DrawerAdapter.Row) from = ((DrawerAdapter.Row) child).icon;
            else if (child instanceof DrawerAdapter.GridRowView && cell >= 0) {
                from = ((DrawerAdapter.GridRowView) child).cells[cell].icon;
            }
            setHighlight(-1);
            if (e != null) home.launch(e, from);
        } else {
            setHighlight(-1);
        }
    }

    private boolean picking;

    private float pickRawX, pickRawY;

    /** While picking with the thumb near the top or bottom of the list, keeps scrolling it. */
    private final Runnable edgeScroll = new Runnable() {
        @Override
        public void run() {
            if (!picking || home.appList == null) return;
            updatePick(); // the list may have just been laid out after a letter jump
            if (scrollAtEdge()) home.appList.list.postOnAnimation(this);
        }
    };

    /**
     * Highlights the app under the thumb: in list mode the nearest app row (never a letter
     * header), in grid mode also the cell under the thumb's horizontal position.
     */
    void updatePick() {
        int[] loc = new int[2];
        home.appList.list.getLocationOnScreen(loc);
        // Work in the list's own coordinates. Raw (screen) coordinates are used because the touch
        // belongs to the alphabet view, not the list.
        int y = Math.round(pickRawY - loc[1]);
        int best = -1, bestDist = Integer.MAX_VALUE;
        int first = home.appList.list.getFirstVisiblePosition();
        for (int i = 0; i < home.appList.list.getChildCount(); i++) {
            View c = home.appList.list.getChildAt(i);
            int pos = first + i;
            Object o = home.appList.adapter.getItem(pos);
            if (DrawerAdapter.appOf(o) == null && !(o instanceof DrawerAdapter.GridRow)) continue;
            // Distance from the thumb to this row (0 if the thumb is inside it). The nearest app
            // row wins, so the highlight never lands on a letter header and never jumps to nothing
            // between rows.
            int d = y < c.getTop() ? c.getTop() - y : (y > c.getBottom() ? y - c.getBottom() : 0);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
            }
        }
        int cell = -1;
        View row = childFor(best);
        if (row instanceof DrawerAdapter.GridRowView) {
            DrawerAdapter.GridRowView g = (DrawerAdapter.GridRowView) row;
            int[] rl = new int[2];
            g.getLocationOnScreen(rl);
            cell = g.cellAt(pickRawX - rl[0]);
            // a short last row: snap to its last app
            while (cell > 0 && home.appList.adapter.itemAt(best, cell) == null) cell--;
        }
        if (best >= 0 && (best != home.appList.adapter.highlight || cell != home.appList.adapter.highlightCell)) {
            setHighlight(best, cell);
            Ui.haptic(home.alphabet, HapticFeedbackConstants.CLOCK_TICK); // a light tick each time the highlight moves
        }
    }

    /** -1 near the top of the list, 1 near the bottom, else 0. */
    int scrollZone() {
        int[] loc = new int[2];
        home.appList.list.getLocationOnScreen(loc);
        float y = pickRawY - loc[1];
        float zone = Ui.dpf(home, EDGE_ZONE_DP);
        if (y < zone) return -1;
        // The bottom zone is measured from above the list's bottom padding (navigation bar,
        // keyboard), i.e. from the last row you can actually see.
        if (y > home.appList.list.getHeight() - home.appList.list.getPaddingBottom() - zone) return 1;
        return 0;
    }

    /** Scrolls one step if the thumb is in an edge zone and the list can still move that way. */
    boolean scrollAtEdge() {
        int dir = scrollZone();
        if (dir == 0 || !home.appList.list.canScrollVertically(dir)) return false;
        home.appList.list.scrollListBy(dir * Ui.dp(home, EDGE_STEP_DP));
        return true;
    }

    /** The on-screen row for a list position, or null if it is scrolled out of view. */
    View childFor(int position) {
        if (position < 0) return null;
        int i = position - home.appList.list.getFirstVisiblePosition();
        return i >= 0 && i < home.appList.list.getChildCount() ? home.appList.list.getChildAt(i) : null;
    }

    void setHighlight(int position) {
        setHighlight(position, -1);
    }

    /** Moves the highlight to a row (and, in grid mode, a cell within it); -1 clears it. */
    void setHighlight(int position, int cell) {
        if (home.appList.adapter.highlight == position && home.appList.adapter.highlightCell == cell) return;
        // Repaint only the two rows involved instead of refreshing the whole list: picking runs on
        // every finger movement and must stay cheap. The adapter also remembers the highlight, so
        // rows scrolled into view are drawn correctly by getView().
        paintHighlight(home.appList.adapter.highlight, home.appList.adapter.highlightCell, false);
        home.appList.adapter.highlight = position;
        home.appList.adapter.highlightCell = cell;
        paintHighlight(position, cell, true);
    }

    /** Draws or clears the highlight on one row, or one grid cell, if it is on screen. */
    void paintHighlight(int position, int cell, boolean on) {
        View v = childFor(position);
        if (v instanceof DrawerAdapter.Row) {
            ((DrawerAdapter.Row) v).setHighlighted(on);
        } else if (v instanceof DrawerAdapter.GridRowView && cell >= 0) {
            DrawerAdapter.GridRowView g = (DrawerAdapter.GridRowView) v;
            if (cell < g.cells.length) g.cells[cell].setHighlighted(on);
        }
    }
}
