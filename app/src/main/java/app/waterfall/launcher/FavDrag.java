/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.view.HapticFeedbackConstants;
import android.view.View;

/** Dragging a favorite up or down the home screen to reorder it. */
final class FavDrag {
    private final HomeActivity home;
    /** The row being dragged, or null. */
    private FavRow row;
    /** Where the row started and where it would land now, as positions in the favorites. */
    private int dragFrom, dragTo;
    private int[] tops, heights;

    FavDrag(HomeActivity home) {
        this.home = home;
    }

    boolean active() {
        return row != null;
    }

    /** Drops a drag in progress without saving, because the rows are being rebuilt. */
    void forget() {
        row = null;
    }

    /** Lifts the row and notes where every row sits, so moving it is only arithmetic. */
    void start(FavRow r) {
        home.dismissSheet(false);
        int n = home.favBox.getChildCount();
        int from = home.favBox.indexOfChild(r);
        if (from < 0 || n != home.shownFavs.size()) return;
        row = r;
        dragFrom = from;
        dragTo = from;
        tops = new int[n];
        heights = new int[n];
        for (int i = 0; i < n; i++) {
            View c = home.favBox.getChildAt(i);
            tops[i] = c.getTop();
            heights[i] = c.getHeight();
        }
        r.setBackground(Ui.round(Ui.withAlpha(home.look.text, 0.18f), Ui.dpf(home, 16)));
        if (!home.look.lite) {
            r.setTranslationZ(Ui.dpf(home, 3));
            r.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
        }
    }

    /** Follows the finger; the other rows slide aside to show where it would land. */
    void move(FavRow r, float dy) {
        if (row != r) return;
        r.setTranslationY(dy);
        int n = tops.length;
        float center = tops[dragFrom] + heights[dragFrom] / 2f + dy;
        int to = dragFrom;
        for (int j = dragFrom + 1; j < n; j++) {
            if (center > tops[j] + heights[j] / 2f) to = j;
            else break;
        }
        if (to == dragFrom) {
            for (int j = dragFrom - 1; j >= 0; j--) {
                if (center < tops[j] + heights[j] / 2f) to = j;
                else break;
            }
        }
        if (to == dragTo) return;
        dragTo = to;
        Ui.haptic(r, HapticFeedbackConstants.CLOCK_TICK);
        for (int j = 0; j < n; j++) {
            if (j == dragFrom) continue;
            float t = 0f;
            if (dragFrom < j && j <= to) t = -heights[dragFrom];
            else if (to <= j && j < dragFrom) t = heights[dragFrom];
            if (home.look.lite) home.favBox.getChildAt(j).setTranslationY(t);
            else home.favBox.getChildAt(j).animate().translationY(t).setDuration(150).start();
        }
    }

    /** Drops the row: saves the new order if it changed. */
    void end(FavRow r) {
        if (row != r) return;
        row = null;
        if (dragTo != dragFrom && dragFrom < home.shownFavs.size() && dragTo < home.shownFavs.size()) {
            home.prefs.moveFav(home.shownFavs.get(dragFrom), home.shownFavs.get(dragTo), dragTo > dragFrom);
        }
        home.rebuildHome();
    }
}
