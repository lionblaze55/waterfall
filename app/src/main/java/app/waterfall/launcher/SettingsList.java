/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Arrays;
import java.util.function.IntConsumer;

/**
 * A scrolling list of settings rows, built in code so the project carries no layout XML. This class
 * knows how rows look and work; {@link SettingsActivity} says which rows there are.
 *
 * <p>The whole list is rebuilt from the stored values after every change ({@link #build}), which
 * keeps each row's summary correct with no bookkeeping. It is fast enough because rows are plain
 * views.
 */
abstract class SettingsList extends Activity {
    WaterfallApp app;
    Prefs prefs;
    private ScrollView scroll;
    private LinearLayout col;
    private int textPrimary, textSecondary, accent;

    /** Adds every section and row, top to bottom, with the methods below. */
    abstract void addSections();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (WaterfallApp) getApplication();
        prefs = app.prefs;
        setTitle("Waterfall settings");
        textPrimary = attrColor(android.R.attr.textColorPrimary, 0xFF202020);
        textSecondary = attrColor(android.R.attr.textColorSecondary, 0xFF707070);
        accent = attrColor(android.R.attr.colorAccent, 0xFF2A7FB8);
        scroll = new ScrollView(this);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    /** A colour from the current theme, so settings match light and dark mode. */
    private int attrColor(int attr, int fallback) {
        try {
            TypedArray a = obtainStyledAttributes(new int[]{attr});
            int c = a.getColor(0, fallback);
            a.recycle();
            return c;
        } catch (Throwable t) {
            return fallback;
        }
    }

    /**
     * Rebuilds the whole list from the stored values, keeping the scroll position so the screen
     * doesn't jump. Called on resume and after each change.
     */
    void build() {
        int y = scroll.getScrollY();
        col.removeAllViews();
        col.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 32));
        addSections();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // ---- rows -------------------------------------------------------------------------------------

    /** A row that opens a web page in the browser. */
    void link(String title, String summary, String url) {
        row(title, summary, () ->
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(url)), "No browser found"));
    }

    /** A coloured section heading. */
    void section(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(13.5f);
        tv.setTextColor(accent);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(Ui.dp(this, 20), Ui.dp(this, 22), Ui.dp(this, 20), Ui.dp(this, 6));
        col.addView(tv);
    }

    /** A row with a title and an optional grey summary line; the other row helpers build on it. */
    private LinearLayout baseRow(String title, String summary) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 60));
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16.5f);
        t.setTextColor(textPrimary);
        text.addView(t);
        if (summary != null && summary.length() > 0) {
            TextView s = new TextView(this);
            s.setText(summary);
            s.setTextSize(13.5f);
            s.setTextColor(textSecondary);
            s.setPadding(0, Ui.dp(this, 2), 0, 0);
            text.addView(s);
        }
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** Gives a row the theme's standard pressed highlight. */
    void makeClickable(View row) {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true) && tv.resourceId != 0) {
            row.setBackgroundResource(tv.resourceId);
        }
    }

    /** A plain row; with a null action it is just text. */
    void row(String title, String summary, Runnable action) {
        LinearLayout row = baseRow(title, summary);
        if (action == null) return;
        makeClickable(row);
        row.setOnClickListener(v -> action.run());
    }

    /** Receives a switch's new state. */
    interface Toggle {
        void set(boolean on);
    }

    /** A row with a switch; tapping anywhere on the row flips it. */
    void switchRow(String title, String summary, boolean checked, Toggle toggle) {
        LinearLayout row = baseRow(title, summary);
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setClickable(false);
        sw.setFocusable(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        row.addView(sw, lp);
        makeClickable(row);
        row.setOnClickListener(v -> {
            boolean on = !sw.isChecked();
            sw.setChecked(on);
            toggle.set(on);
        });
    }

    /** A switch row bound directly to a boolean setting. */
    void toggle(String key, boolean def, String title, String summary) {
        switchRow(title, summary, prefs.b(key, def), on -> prefs.put(key, on));
    }

    /**
     * A row showing the current choice; tapping opens a single-choice list. {@code labels} and
     * {@code values} match by position.
     */
    void choice(String key, String def, String title, String[] labels, String[] values) {
        int current = Math.max(0, Arrays.asList(values).indexOf(prefs.s(key, def)));
        choiceRow(title, labels, current, which -> prefs.put(key, values[which]));
    }

    /** Like {@link #choice}, for whole-number settings. */
    void intChoice(String key, int def, String title, String[] labels, int[] values) {
        int stored = prefs.i(key, def), current = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == stored) current = i;
        }
        choiceRow(title, labels, current, which -> prefs.put(key, values[which]));
    }

    /** Shared by the two kinds of choice: the row and its list. */
    private void choiceRow(String title, String[] labels, int current, IntConsumer save) {
        row(title, labels[current], () -> new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(labels, current, (dialog, which) -> {
                    save.accept(which);
                    dialog.dismiss();
                    build();
                }).setNegativeButton(android.R.string.cancel, null).show());
    }

    // ---- dialogs and other screens ----------------------------------------------------------------

    /** A pop-up with some text and an OK button. */
    void message(String title, String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    /** Opens another screen, or says {@code failed} if the phone has nothing that can. */
    void open(Intent intent, String failed) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            Ui.toast(this, failed);
        }
    }

    /** Like {@link #open}, for screens that answer through onActivityResult. */
    void openForResult(Intent intent, int request, String failed) {
        try {
            startActivityForResult(intent, request);
        } catch (RuntimeException e) {
            Ui.toast(this, failed);
        }
    }
}
