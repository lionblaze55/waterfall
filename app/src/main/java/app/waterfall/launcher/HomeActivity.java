/*
 * Waterfall Launcher
 * Copyright (C) 2026 Waterfall contributors
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of
 * the GNU General Public License as published by the Free Software Foundation, either version 3
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;

import android.app.ActivityOptions;

import android.app.AlarmManager;

import android.appwidget.AppWidgetHost;

import android.appwidget.AppWidgetManager;

import android.appwidget.AppWidgetProviderInfo;

import android.content.BroadcastReceiver;

import android.content.ComponentName;

import android.content.Context;

import android.content.Intent;
import android.content.SharedPreferences;

import android.content.IntentFilter;

import android.graphics.Rect;

import android.os.Build;

import android.os.Bundle;

import android.text.Editable;

import android.text.InputType;

import android.text.TextWatcher;

import android.view.Gravity;

import android.view.HapticFeedbackConstants;

import android.view.KeyEvent;

import android.view.View;

import android.view.ViewGroup;

import android.view.Window;

import android.view.WindowInsets;

import android.view.WindowManager;

import android.view.inputmethod.EditorInfo;

import android.view.inputmethod.InputMethodManager;

import android.widget.AdapterView;

import android.widget.EditText;

import android.widget.FrameLayout;

import android.widget.ImageView;

import android.widget.LinearLayout;

import android.widget.ListView;

import android.widget.ScrollView;

import android.widget.Space;

import android.widget.TextView;

import java.util.ArrayList;

import java.util.List;

/** The home screen: favorites, the alphabet wave, the all-apps list, search and widgets. */
public class HomeActivity extends Activity implements AppRepo.Listener, NotifStore.Listener,
        MediaWatcher.Listener, FavRow.Host, AlphabetView.Host, GestureRoot.Host, HeaderWidget.Host {

    // The screen is always in one of three modes: HOME (favorites showing), DRAWER (the app list,
    // no keyboard: reached from the alphabet or after scrolling search results) and SEARCH (the app
    // list with the search box focused and the keyboard up).
    static final int MODE_HOME = 0, MODE_DRAWER = 1, MODE_SEARCH = 2;
    static final int REQ_BIND_WIDGET = 11, REQ_CONFIG_WIDGET = 12, REQ_ROLE = 13, REQ_PICK_WIDGET = 14;
    static final int WIDGET_HOST_ID = 0x57A7;

    WaterfallApp app;
    Prefs prefs;
    Look look;
    GestureRoot root;
    int insetTop, insetBottom;

    View scrimView;
    ScrollView homeScroll;
    LinearLayout homeCol, widgetBox, favBox;
    HeaderWidget header;
    LinearLayout drawer;
    EditText searchEdit;
    ListView list;
    DrawerAdapter adapter;
    AlphabetView alphabet;

    int mode = MODE_HOME;
    Sheet sheet;
    int seenPrefs = -1;
    boolean receiverOn;

    /**
     * Refreshes the header when a weather app sends new weather. Held in a field because
     * SharedPreferences keeps its listeners only weakly.
     */
    private final SharedPreferences.OnSharedPreferenceChangeListener weatherWatcher =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
                    if (Prefs.WEATHER.equals(key) && header != null) refreshHeader();
                }
            };
    boolean resumed;

    AppWidgetHost widgetHost;
    AppWidgetManager widgetMgr;

    FavRow dragRow;
    int dragFrom, dragTo;
    int[] dragTops, dragHeights;
    private final ArrayList<Prefs.Fav> shownFavs = new ArrayList<>();

    // Helpers that each own one part of the home screen (see ARCHITECTURE.md).
    final HomeMenus menus = new HomeMenus(this);
    final HomeBlocks blocks = new HomeBlocks(this);
    final FirstRun firstRun = new FirstRun(this);
    final HomeActions actions = new HomeActions(this);
    final ThumbPicker picker = new ThumbPicker(this);

    final BroadcastReceiver tickReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (header != null) refreshHeader();
        }
    };

    // ---- lifecycle -----------------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (WaterfallApp) getApplication();
        prefs = app.prefs;
        widgetMgr = AppWidgetManager.getInstance(this);
        widgetHost = new AppWidgetHost(getApplicationContext(), WIDGET_HOST_ID);
        setupWindow();
        buildUi();
        app.apps.addListener(this);
    }

    @Override
    protected void onDestroy() {
        app.apps.removeListener(this);
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            widgetHost.startListening();
        } catch (Throwable ignored) {
        }
        app.notifs.addListener(this);
        app.media.addListener(this);
        prefs.sp.registerOnSharedPreferenceChangeListener(weatherWatcher);
        if (NotifService.isEnabled(this)) app.media.start();
        try {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_BATTERY_CHANGED);
            f.addAction(Intent.ACTION_POWER_CONNECTED);
            f.addAction(Intent.ACTION_POWER_DISCONNECTED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            f.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
            registerReceiver(tickReceiver, f);
            receiverOn = true;
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Look fresh = Look.from(this, prefs);
        boolean newDay = app.icons.checkDay();
        if (seenPrefs != prefs.version || !fresh.sameAs(look) || newDay) {
            buildUi();
        } else {
            refreshHeader();
            syncNotifs();
            syncMedia();
        }
        firstRun.maybeFirstRun();
        Updates.checkIfDue(this);
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    /**
     * Records that the screen already reflects the stored settings. Only trusted while we are
     * in front, because that is the only time nothing else can be changing them.
     */
    void markSynced() {
        if (resumed) seenPrefs = prefs.version;
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (receiverOn) {
            try {
                unregisterReceiver(tickReceiver);
            } catch (Throwable ignored) {
            }
            receiverOn = false;
        }
        app.notifs.removeListener(this);
        app.media.removeListener(this);
        prefs.sp.unregisterOnSharedPreferenceChangeListener(weatherWatcher);
        try {
            widgetHost.stopListening();
        } catch (Throwable ignored) {
        }
        dismissSheet(false);
        setMode(MODE_HOME, false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_HOME)) {
            dismissSheet(true);
            setMode(MODE_HOME, true);
            if (homeScroll != null) homeScroll.smoothScrollTo(0, 0);
        }
    }

    @Override
    public void onBackPressed() {
        if (sheet != null) {
            dismissSheet(true);
        } else if (mode != MODE_HOME) {
            setMode(MODE_HOME, true);
        }
        // A launcher never finishes on back.
    }

    // ---- window --------------------------------------------------------------------------------

    /**
     * Transparent status and navigation bars, drawing into the camera cutout (Android 9+) and no
     * grey contrast scrim behind the bars (Android 10+).
     */
    void setupWindow() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                WindowManager.LayoutParams lp = w.getAttributes();
                // LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(lp, 1);
                w.setAttributes(lp);
            } catch (Throwable ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Window.class.getMethod("setNavigationBarContrastEnforced", boolean.class).invoke(w, false);
                Window.class.getMethod("setStatusBarContrastEnforced", boolean.class).invoke(w, false);
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Lets the home screen draw behind transparent system bars, with dark bar icons over light
     * wallpapers.
     */
    void applySystemBars() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        // SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        if (!look.lightText) flags |= 0x2000 | 0x10;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    /**
     * Height of the on-screen keyboard on Android 11+, so the app list can sit above it; 0 on older
     * versions.
     */
    static int imeBottom(WindowInsets in) {
        if (Build.VERSION.SDK_INT < 30) return 0;
        try {
            Class<?> type = Class.forName("android.view.WindowInsets$Type");
            int ime = ((Integer) type.getMethod("ime").invoke(null)).intValue();
            Object insets = WindowInsets.class.getMethod("getInsets", int.class).invoke(in, ime);
            return insets.getClass().getField("bottom").getInt(insets);
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---- building the screen -------------------------------------------------------------------

    /**
     * Builds the whole screen from scratch. Runs on start and whenever a setting that changes
     * the look has been modified (see {@link #onResume}). Three layers are stacked in
     * {@link #root}: the home column, the app list (drawer) and the alphabet strip on top.
     */
    void buildUi() {
        // Settings that affect icons are pushed to the shared icon cache first, so the rows built
        // below ask for icons that already match the new setup.
        look = Look.from(this, prefs);
        app.icons.setLite(look.lite);
        app.icons.setArcticonsGenerate(prefs.b(Prefs.ARC_GENERATE, true));
        app.icons.configure(look.iconPx, prefs.s(Prefs.ICON_STYLE, IconCache.STYLE_ORIGINAL),
                prefs.s(Prefs.ICON_PACK, ""), look.text);
        if (sheet != null) dismissSheet(false);
        dragRow = null;
        picker.forget(); // the old list is about to be thrown away
        mode = MODE_HOME;

        root = new GestureRoot(this, this);
        root.setFocusableInTouchMode(true);

        // A full-screen tint costs a layer of overdraw, so it only exists when dimming is on.
        scrimView = new View(this);
        scrimView.setBackgroundColor(look.scrim);
        if ((look.scrim >>> 24) != 0) {
            root.addView(scrimView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }

        int rowPad = Ui.dp(this, 10);

        buildHomeColumn(rowPad);
        buildDrawer(rowPad);
        buildAlphabet();

        // The window draws behind the status bar, navigation bar and keyboard (see
        // applySystemBars), so the layers pad themselves by the system's insets. The keyboard
        // counts as bottom inset, which keeps the app list above it.
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                applyInsets(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(),
                        Math.max(in.getSystemWindowInsetBottom(), imeBottom(in)));
                return in;
            }
        });
        applyInsets(0, insetTop, 0, insetBottom);
        setContentView(root);
        applySystemBars();
        root.requestApplyInsets();
        root.requestFocus();

        blocks.rebuildWidgets();
        rebuildHome();
        refreshDrawer();
        refreshHeader();
        seenPrefs = prefs.version;
    }

    /** The home column: built-in blocks and widgets at the top, favorites near the thumb. */
    private void buildHomeColumn(int rowPad) {
        homeScroll = new ScrollView(this);
        homeScroll.setFillViewport(true);
        homeScroll.setVerticalScrollBarEnabled(false);
        homeScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        homeScroll.setClipToPadding(false);
        homeScroll.setOnTouchListener(new EdgePull(homeScroll, this));
        homeCol = new LinearLayout(this) {
            // Tapping or long-pressing empty space presses this column. By default Android
            // passes that pressed state on to every row inside, lighting up all the apps at
            // once; the empty space has nothing to show, so pass nothing on.
            @Override
            protected void dispatchSetPressed(boolean pressed) {
            }
        };
        homeCol.setOrientation(LinearLayout.VERTICAL);
        homeCol.setSoundEffectsEnabled(false);
        homeCol.setOnClickListener(new View.OnClickListener() {
            private long last;

            @Override
            public void onClick(View v) {
                long now = android.os.SystemClock.uptimeMillis();
                // Double-tap on empty space, detected from two clicks close together. The extra 80
                // ms makes it a little more forgiving than the system default, because each click
                // is only reported once the finger lifts.
                if (now - last < android.view.ViewConfiguration.getDoubleTapTimeout() + 80) {
                    last = 0;
                    if (mode == MODE_HOME && sheet == null) {
                        actions.runAction(prefs.s(Prefs.DOUBLE_TAP, HomeActions.defaultDoubleTap()), v);
                    }
                } else {
                    last = now;
                }
            }
        });
        homeCol.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (mode != MODE_HOME || sheet != null) return false;
                menus.showHomeMenu();
                return true;
            }
        });

        // Built-in blocks (clock, date, glance, media) and widgets, in the user's order.
        header = new HeaderWidget(this, look, prefs, this);
        widgetBox = new LinearLayout(this);
        widgetBox.setOrientation(LinearLayout.VERTICAL);
        homeCol.addView(widgetBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // Two flexible spaces, weighted 1 above the favorites and 0.8 below, push the favorites
        // into the lower middle of the screen where the thumb rests. With many favorites both
        // shrink to nothing and the column scrolls.
        homeCol.addView(new Space(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        favBox = new LinearLayout(this);
        favBox.setOrientation(LinearLayout.VERTICAL);
        favBox.setClipChildren(false);
        homeCol.addView(favBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        homeCol.addView(new Space(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.8f));
        homeCol.setClipChildren(false);
        homeScroll.addView(homeCol, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(homeScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** The app list layer: search box over a list (or grid) of every app, hidden until opened. */
    private void buildDrawer(int rowPad) {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setVisibility(View.INVISIBLE);
        drawer.setAlpha(0f);

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Ui.round(Ui.withAlpha(look.text, 0.13f), Ui.dpf(this, 24)));
        searchBox.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 4), 0);
        ImageView mag = new ImageView(this);
        mag.setImageDrawable(new Glyph(Glyph.SEARCH, look.sub));
        searchBox.addView(mag, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        searchEdit = new EditText(this);
        searchEdit.setBackground(null);
        searchEdit.setHint("Search apps");
        look.style(searchEdit, Look.SEARCH_SP, look.text, false);
        searchEdit.setHintTextColor(look.faint);
        searchEdit.setSingleLine(true);
        searchEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchEdit.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchEdit.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 6), 0);
        searchBox.addView(searchEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        ImageView clear = new ImageView(this);
        clear.setImageDrawable(new Glyph(Glyph.CLOSE, look.sub));
        clear.setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.2f), Ui.dpf(this, 20)));
        clear.setContentDescription("Close search");
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (searchEdit.length() > 0) searchEdit.setText("");
                else setMode(MODE_HOME, true);
            }
        });
        searchBox.addView(clear, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 48));
        sblp.setMargins(rowPad, 0, rowPad, Ui.dp(this, 4));
        drawer.addView(searchBox, sblp);

        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                onQueryChanged(s.toString());
            }
        });
        searchEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                // Some keyboards send the Go key as a key-down and key-up pair: act on the down
                // only.
                if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
                if (adapter.searching()) openResult(adapter.firstAction(), null);
                return true;
            }
        });
        searchEdit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                // Tapping the box while browsing the list switches to search.
                if (hasFocus && mode == MODE_DRAWER) mode = MODE_SEARCH;
            }
        });

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setVerticalScrollBarEnabled(false);
        list.setClipToPadding(false);
        // Must be a state-aware drawable: a plain shape would stay painted wherever the list was
        // last touched, which looked like a second, misplaced selection.
        list.setSelector(Ui.pressable(Ui.withAlpha(look.text, 0.14f), Ui.dpf(this, 16)));
        list.setCacheColorHint(0);
        list.setOnTouchListener(new EdgePull(list, this));
        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(android.widget.AbsListView view, int state) {
                // Scrolling the results by finger puts the keyboard away so the whole list shows.
                // The query stays; tapping the search box brings the keyboard back.
                if (state == SCROLL_STATE_TOUCH_SCROLL && mode == MODE_SEARCH
                        && prefs.b(Prefs.SCROLL_HIDES_KEYBOARD, true)) {
                    hideKeyboard();
                    searchEdit.clearFocus();
                    root.requestFocus();
                    mode = MODE_DRAWER;
                }
            }

            @Override
            public void onScroll(android.widget.AbsListView view, int first, int visible, int total) {
            }
        });
        if (look.lite) list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        adapter = new DrawerAdapter(this, look);
        adapter.cellHost = new DrawerAdapter.CellHost() {
            @Override
            public void onCellClick(Object item, View icon) {
                openResult(item, icon);
            }

            @Override
            public void onCellLongClick(Object item, View cell) {
                AppEntry e = DrawerAdapter.appOf(item);
                if (e == null) return;
                hideKeyboard();
                menus.showAppSheet(e, cell, null);
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                openResult(adapter.getItem(position), view);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                AppEntry e = DrawerAdapter.appOf(adapter.getItem(position));
                if (e == null) return false;
                hideKeyboard();
                menus.showAppSheet(e, view, null);
                return true;
            }
        });
        drawer.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(drawer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** The letter strip along the screen edge, above both other layers. */
    private void buildAlphabet() {
        alphabet = new AlphabetView(this);
        alphabet.setLook(look);
        alphabet.setHost(this);
        alphabet.setVisibility(prefs.b(Prefs.ALPHABET, true) ? View.VISIBLE : View.GONE);
        // The strip's view is 124 dp wide so the wave has room to bulge out over the list, but it
        // only takes touches in its narrow edge zone (AlphabetView decides).
        root.addView(alphabet, new FrameLayout.LayoutParams(Ui.dp(this, 124), ViewGroup.LayoutParams.MATCH_PARENT,
                look.mirrored ? Gravity.LEFT : Gravity.RIGHT));
    }

    /**
     * Pads every layer so nothing sits under the status bar, navigation bar, keyboard or alphabet
     * strip.
     */
    void applyInsets(int left, int top, int right, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        int rowPad = Ui.dp(this, 10);
        // Rows carry their own 10 dp padding (rowPad) so their pressed highlight has a margin; the
        // column pads by that much less so text still lines up with the layout's side margins.
        int l = look.padLeft() + left - rowPad, r = look.padRight() + right - rowPad;
        homeCol.setPadding(l, top + Ui.dp(this, 30), r, bottom + Ui.dp(this, 20));
        drawer.setPadding(l, top + Ui.dp(this, 10), r, 0);
        list.setPadding(0, 0, 0, bottom + Ui.dp(this, 16));
        alphabet.setInsets(top, bottom);
    }

    // ---- home list -------------------------------------------------------------------------------

    /** The installed apps in a folder, in order; apps that were uninstalled are skipped. */
    List<AppEntry> membersOf(Prefs.Fav folder) {
        ArrayList<AppEntry> out = new ArrayList<>();
        for (String k : folder.apps) {
            AppEntry e = app.apps.find(k);
            if (e != null) out.add(e);
        }
        return out;
    }

    /**
     * Recreates the favorites rows from the saved list, then refreshes their notification previews.
     */
    void rebuildHome() {
        dragRow = null;
        favBox.removeAllViews();
        shownFavs.clear();
        for (Prefs.Fav f : prefs.favs) {
            FavRow row = new FavRow(this, look, this);
            if (f.isFolder()) {
                row.bindFolder(f, membersOf(f));
            } else {
                AppEntry e = app.apps.find(f.app);
                if (e == null) continue;
                row.bindApp(e, f);
            }
            shownFavs.add(f);
            favBox.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // Only show the "No favorites yet" hint once the app list has loaded; before that, an empty
        // list just means "not read yet".
        if (shownFavs.isEmpty() && app.apps.loaded) {
            TextView hint = new TextView(this);
            look.style(hint, Look.CAPTION_SP + 1f, look.sub, false);
            hint.setLineSpacing(Ui.dpf(this, 4), 1f);
            hint.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
            hint.setText("No favorites yet.\nSlide along the letters at the edge to see your apps, "
                    + "then long-press one and choose “Add to favorites”.");
            int p = Ui.dp(this, 10);
            hint.setPadding(p, p, p, p);
            favBox.addView(hint);
        }
        syncNotifs();
        syncMedia();
        markSynced();
    }

    /** Rebuilds the app list and the letters on the alphabet strip. */
    void refreshDrawer() {
        adapter.refresh();
        alphabet.setLetters(adapter.letters);
    }

    /** Rebuilds both favorites and the app list, after apps were installed, removed or renamed. */
    void refreshAll() {
        rebuildHome();
        refreshDrawer();
    }

    /**
     * Puts each favorite's newest notification under it, and for a folder the newest across its
     * apps. Cheap: runs on every notification change.
     */
    void syncNotifs() {
        if (favBox == null) return;
        boolean preview = prefs.b(Prefs.NOTIF_PREVIEW, true);
        for (int i = 0; i < favBox.getChildCount(); i++) {
            View v = favBox.getChildAt(i);
            if (!(v instanceof FavRow)) continue;
            FavRow row = (FavRow) v;
            if (row.app != null) {
                List<NotifStore.Item> l = app.notifs.get(row.app);
                row.setNotification(l.isEmpty() ? null : l.get(0), preview, null);
            } else if (row.fav != null) {
                NotifStore.Item newest = null;
                String from = null;
                for (AppEntry e : membersOf(row.fav)) {
                    List<NotifStore.Item> l = app.notifs.get(e);
                    if (!l.isEmpty() && (newest == null || l.get(0).when > newest.when)) {
                        newest = l.get(0);
                        from = e.label;
                    }
                }
                row.setNotification(newest, preview, from);
            }
        }
        if (drawer.getVisibility() == View.VISIBLE) adapter.notifyDataSetChanged();
    }

    /** Media controls live in the header, under the date, like the other built-in widgets. */
    void syncMedia() {
        if (header == null) return;
        header.media.bind(app.media, prefs.b(Prefs.MEDIA, true));
        blocks.syncBlocks();
    }

    /** Updates the clock, date, battery, alarm and event blocks and the media controls. */
    void refreshHeader() {
        header.refresh();
        syncMedia();
    }

    @Override
    public void onAppsChanged() {
        if (favBox == null) return;
        refreshAll();
        firstRun.maybeFirstRun();
    }

    @Override
    public void onNotifsChanged() {
        syncNotifs();
    }

    @Override
    public void onMediaChanged() {
        syncMedia();
    }

    // ---- favorites rows ----------------------------------------------------------------------------

    @Override
    public void onRowTap(FavRow r) {
        if (r.app != null) {
            launch(r.app, look.hideIcons ? r : r.icon);
        } else if (r.fav != null) {
            menus.showFolderSheet(r.fav, r);
        }
    }

    @Override
    public void onRowMenu(FavRow r) {
        if (r.app != null) {
            menus.showAppSheet(r.app, r, null);
        } else if (r.fav != null) {
            menus.showFolderSheet(r.fav, r);
        }
    }

    @Override
    public void onRowNotification(FavRow r, NotifStore.Item item) {
        NotifService.open(item);
    }

    @Override
    public void onRowDragStart(FavRow r) {
        dismissSheet(false);
        int n = favBox.getChildCount();
        int from = favBox.indexOfChild(r);
        if (from < 0 || n != shownFavs.size()) return;
        dragRow = r;
        dragFrom = from;
        dragTo = from;
        dragTops = new int[n];
        dragHeights = new int[n];
        for (int i = 0; i < n; i++) {
            View c = favBox.getChildAt(i);
            dragTops[i] = c.getTop();
            dragHeights[i] = c.getHeight();
        }
        r.setBackground(Ui.round(Ui.withAlpha(look.text, 0.18f), Ui.dpf(this, 16)));
        if (!look.lite) {
            r.setTranslationZ(Ui.dpf(this, 3));
            r.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
        }
    }

    @Override
    public void onRowDragMove(FavRow r, float dy) {
        if (dragRow != r) return;
        r.setTranslationY(dy);
        int n = dragTops.length;
        float center = dragTops[dragFrom] + dragHeights[dragFrom] / 2f + dy;
        int to = dragFrom;
        for (int j = dragFrom + 1; j < n; j++) {
            if (center > dragTops[j] + dragHeights[j] / 2f) to = j;
            else break;
        }
        if (to == dragFrom) {
            for (int j = dragFrom - 1; j >= 0; j--) {
                if (center < dragTops[j] + dragHeights[j] / 2f) to = j;
                else break;
            }
        }
        if (to == dragTo) return;
        dragTo = to;
        Ui.haptic(r, HapticFeedbackConstants.CLOCK_TICK);
        for (int j = 0; j < n; j++) {
            if (j == dragFrom) continue;
            float t = 0f;
            if (dragFrom < j && j <= to) t = -dragHeights[dragFrom];
            else if (to <= j && j < dragFrom) t = dragHeights[dragFrom];
            if (look.lite) favBox.getChildAt(j).setTranslationY(t);
            else favBox.getChildAt(j).animate().translationY(t).setDuration(150).start();
        }
    }

    @Override
    public void onRowDragEnd(FavRow r) {
        if (dragRow != r) return;
        dragRow = null;
        if (dragTo != dragFrom && dragFrom < shownFavs.size() && dragTo < shownFavs.size()) {
            prefs.moveFav(shownFavs.get(dragFrom), shownFavs.get(dragTo), dragTo > dragFrom);
        }
        rebuildHome();
    }

    // ---- alphabet ----------------------------------------------------------------------------------

    @Override
    public void onScrubStart() {
        dismissSheet(false);
        picker.reset();
        if (mode == MODE_SEARCH) {
            hideKeyboard();
            if (searchEdit.length() > 0) searchEdit.setText("");
            searchEdit.clearFocus();
            root.requestFocus();
            mode = MODE_DRAWER;
        } else if (mode != MODE_DRAWER) {
            setMode(MODE_DRAWER, true);
        }
    }

    @Override
    public void onScrubLetter(int index) {
        if (index < 0 || index >= adapter.letterPos.size()) return;
        list.setSelection(adapter.letterPos.get(index).intValue());
        Ui.haptic(alphabet, HapticFeedbackConstants.CLOCK_TICK);
    }

    @Override
    public boolean onScrubMove(float inward, float rawX, float rawY) {
        return picker.move(inward, rawX, rawY);
    }

    @Override
    public void onScrubEnd(boolean cancelled) {
        picker.end(cancelled);
    }

    // ---- gestures and modes ------------------------------------------------------------------------

    @Override
    public boolean canSwipe(boolean up) {
        if (sheet != null || dragRow != null || picker.active()) return false;
        if (mode == MODE_HOME) {
            String action = prefs.s(up ? Prefs.SWIPE_UP : Prefs.SWIPE_DOWN, up ? "search" : "notifications");
            if ("none".equals(action)) return false;
            return !homeScroll.canScrollVertically(up ? 1 : -1);
        }
        return !up && !list.canScrollVertically(-1);
    }

    @Override
    public void onSwipe(boolean up) {
        if (mode != MODE_HOME) {
            setMode(MODE_HOME, true);
            return;
        }
        actions.runAction(prefs.s(up ? Prefs.SWIPE_UP : Prefs.SWIPE_DOWN, up ? "search" : "notifications"), root);
    }

    @Override
    public boolean onTwoFingerSwipe(boolean up) {
        if (sheet != null || dragRow != null || picker.active() || mode != MODE_HOME) return false;
        String action = prefs.s(up ? Prefs.TWO_UP : Prefs.TWO_DOWN, up ? "none" : "quicksettings");
        if ("none".equals(action)) return false;
        actions.runAction(action, root);
        return true;
    }

    /** Opens Waterfall settings, without a transition in animation-free mode. */
    void openSettings() {
        safeStart(new Intent(HomeActivity.this, SettingsActivity.class));
        if (look.lite) overridePendingTransition(0, 0);
    }

    /** Handles a tap on anything in the app list or search results. */
    void openResult(Object o, View view) {
        if (o == null) return;
        AppEntry e = DrawerAdapter.appOf(o);
        if (e != null) {
            launch(e, view instanceof DrawerAdapter.Row ? ((DrawerAdapter.Row) view).icon : view);
        } else if (o == DrawerAdapter.PRIVATE_TOGGLE) {
            actions.togglePrivateSpace();
        } else if (o instanceof SearchExtras.Item) {
            SearchExtras.Item it = (SearchExtras.Item) o;
            SearchExtras.run(this, it);
            if (it.intent != null) setMode(MODE_HOME, false);
        }
    }

    /**
     * Switches between the home screen and the app list. In animation-free mode, or with {@code
     * animate} false, the switch is instant.
     */
    void setMode(int m, boolean animate) {
        if (drawer == null) return;
        // Calling with the current mode only re-raises the keyboard if needed. Any pending
        // animation is cancelled first so a fast open-close-open never leaves a layer half faded.
        if (look.lite) animate = false;
        if (m == mode) {
            if (m == MODE_SEARCH) showKeyboard();
            return;
        }
        mode = m;
        homeScroll.animate().cancel();
        drawer.animate().cancel();
        // Vertical, like the swipe that usually triggers it: opening, the home screen drifts up
        // and the app list rises into place from just below; closing reverses both.
        float shift = Ui.dpf(this, 18);
        if (m == MODE_HOME) {
            hideKeyboard();
            if (searchEdit.length() > 0) searchEdit.setText("");
            searchEdit.clearFocus();
            root.requestFocus();
            picker.setHighlight(-1);
            homeScroll.setVisibility(View.VISIBLE);
            if (animate) {
                homeScroll.animate().alpha(1f).translationY(0f).setDuration(200).withLayer().start();
                drawer.animate().alpha(0f).translationY(shift).setDuration(130).withLayer()
                        .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (mode == MODE_HOME) {
                            drawer.setVisibility(View.INVISIBLE);
                            list.setSelection(0);
                        }
                    }
                }).start();
            } else {
                homeScroll.setAlpha(1f);
                homeScroll.setTranslationY(0f);
                drawer.setAlpha(0f);
                drawer.setTranslationY(0f);
                drawer.setVisibility(View.INVISIBLE);
                list.setSelection(0);
            }
        } else {
            drawer.setVisibility(View.VISIBLE);
            adapter.notifyDataSetChanged();
            if (animate) {
                // If the list was already partly visible (an interrupted close), it continues from
                // where it is instead of jumping down first.
                if (drawer.getAlpha() == 0f) drawer.setTranslationY(shift); // start just below
                drawer.animate().alpha(1f).translationY(0f).setDuration(150).withLayer().start();
                homeScroll.animate().alpha(0f).translationY(-shift).setDuration(150).withLayer()
                        .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (mode != MODE_HOME) homeScroll.setVisibility(View.INVISIBLE);
                    }
                }).start();
            } else {
                drawer.setAlpha(1f);
                drawer.setTranslationY(0f);
                homeScroll.setAlpha(0f);
                homeScroll.setTranslationY(0f);
                homeScroll.setVisibility(View.INVISIBLE);
            }
            if (m == MODE_SEARCH) showKeyboard();
        }
    }

    /**
     * Focuses the search box and raises the keyboard. Delayed slightly: the keyboard ignores
     * requests made during a layout pass.
     */
    void showKeyboard() {
        searchEdit.requestFocus();
        searchEdit.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (mode != MODE_SEARCH) return;
                try {
                    InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.showSoftInput(searchEdit, InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }
        }, 80);
    }

    /** Lowers the keyboard if it is up. */
    void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Updates the list for the search text, and opens the only result straight away if that setting
     * is on.
     */
    void onQueryChanged(String q) {
        adapter.setQuery(q);
        alphabet.setLetters(adapter.letters);
        if (adapter.searching()) list.setSelection(0);
        if (prefs.b(Prefs.AUTO_LAUNCH, false) && q.trim().length() >= 2) {
            AppEntry only = adapter.singleHit();
            if (only != null) launch(only, null);
        }
    }

    // ---- clock app ----------------------------------------------------------------------------------

    /**
     * Opens the user's clock app. Uses the app they picked; with exactly one clock app installed
     * that one; with several, asks once and remembers; with none, lets them pick any app.
     */
    @Override
    public void openClock() {
        AppEntry chosen = app.apps.find(prefs.s(Prefs.CLOCK_APP, ""));
        if (chosen != null) {
            launch(chosen, null);
            return;
        }
        ArrayList<AppEntry> found = new ArrayList<>();
        for (String pkg : HeaderWidget.clockPackages(this)) {
            AppEntry e = app.apps.findByPackage(pkg);
            if (e != null && !found.contains(e)) found.add(e);
        }
        if (found.size() == 1) {
            launch(found.get(0), null);
            return;
        }
        menus.showClockPicker(found.isEmpty() ? app.apps.visible() : found, found.isEmpty());
    }

    /**
     * Opens the weather app the weather comes from: the sender, when Android said which app it
     * was; else the one picked earlier; else the only known weather app installed; else asks once
     * and remembers.
     */
    @Override
    public void openWeather() {
        Weather.Reading r = Weather.Reading.fromJson(prefs.s(Prefs.WEATHER, ""));
        AppEntry sender = r == null || r.from.length() == 0 ? null : app.apps.findByPackage(r.from);
        if (sender != null) {
            launch(sender, null);
            return;
        }
        AppEntry chosen = app.apps.find(prefs.s(Prefs.WEATHER_APP, ""));
        if (chosen != null) {
            launch(chosen, null);
            return;
        }
        ArrayList<AppEntry> found = new ArrayList<>();
        for (String pkg : Weather.KNOWN_APPS) {
            AppEntry e = app.apps.findByPackage(pkg);
            if (e != null && !found.contains(e)) found.add(e);
        }
        if (found.size() == 1) {
            launch(found.get(0), null);
            return;
        }
        menus.showWeatherPicker(found.isEmpty() ? app.apps.visible() : found, found.isEmpty());
    }

    // ---- launching ----------------------------------------------------------------------------------

    /**
     * Opens an app (in its own profile), animating from {@code from} unless in animation-free mode,
     * and records the launch for usage ranking. Paused work apps ask to resume instead.
     */
    void launch(AppEntry e, View from) {
        if (e.paused) {
            // Paused work profile: ask the system to resume it, as the stock launcher does.
            if (!Profiles.requestQuiet(this, e.user, false)) Ui.toast(this, "Work apps are paused");
            return;
        }
        app.usage.record(e.key, System.currentTimeMillis());
        try {
            Rect bounds = null;
            Bundle opts = null;
            if (look.lite) {
                opts = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle();
            } else if (from != null && from.isAttachedToWindow() && from.getWidth() > 0) {
                int[] l = new int[2];
                from.getLocationOnScreen(l);
                bounds = new Rect(l[0], l[1], l[0] + from.getWidth(), l[1] + from.getHeight());
                opts = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight())
                        .toBundle();
            }
            app.apps.launcher.startMainActivity(e.cn, e.user, bounds, opts);
        } catch (Throwable t) {
            Ui.toast(this, "Couldn’t open " + e.label);
        }
    }

    /** Starts an activity or shows a short "Couldn't open that" toast. */
    void safeStart(Intent i) {
        try {
            startActivity(i);
        } catch (Throwable t) {
            Ui.toast(this, "Couldn’t open that");
        }
    }

    // ---- sheets ---------------------------------------------------------------------------------------

    /** A fresh pop-up card; any card already open is closed first, so only one shows at a time. */
    Sheet newSheet() {
        dismissSheet(false);
        sheet = new Sheet(this);
        return sheet;
    }

    /** Closes the open pop-up card, if any. */
    void dismissSheet(boolean animated) {
        Sheet s = sheet;
        if (s != null) s.dismiss(animated);
        sheet = null;
    }

    /** Forgets the card once it has closed, unless a newer one already replaced it. */
    void onSheetDismissed(Sheet s) {
        if (sheet == s) sheet = null;
    }

    // ---- widgets ---------------------------------------------------------------------------------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // Adding a widget is a chain of up to three screens, each returning here: Waterfall's
        // picker (REQ_PICK_WIDGET), then Android's "allow Waterfall to add widgets" prompt if it
        // hasn't been allowed before (REQ_BIND_WIDGET), then the widget's own setup screen if it
        // has one (REQ_CONFIG_WIDGET). The id being added is saved in PENDING_WIDGET in case
        // Android recreates this activity in between.
        if (requestCode == REQ_PICK_WIDGET) {
            if (resultCode != RESULT_OK || data == null) return;
            ComponentName cn = data.getParcelableExtra(WidgetPickerActivity.EXTRA_PROVIDER);
            if (cn == null) return;
            try {
                for (AppWidgetProviderInfo info : widgetMgr.getInstalledProviders()) {
                    if (cn.equals(info.provider)) {
                        blocks.beginAddWidget(info);
                        return;
                    }
                }
            } catch (Throwable ignored) {
            }
            Ui.toast(this, "That widget is no longer available");
            return;
        }
        if (requestCode != REQ_BIND_WIDGET && requestCode != REQ_CONFIG_WIDGET) return;
        int id = prefs.i(Prefs.PENDING_WIDGET, -1);
        if (data != null) id = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        if (id < 0) return;
        if (resultCode != RESULT_OK) {
            blocks.dropWidgetId(id);
            return;
        }
        if (requestCode == REQ_BIND_WIDGET) {
            blocks.configureOrAddWidget(id);
        } else {
            AppWidgetProviderInfo info = null;
            try {
                info = widgetMgr.getAppWidgetInfo(id);
            } catch (Throwable ignored) {
            }
            if (info != null) blocks.addWidget(id, info);
            else blocks.dropWidgetId(id);
        }
    }

    // ---- first run -----------------------------------------------------------------------------------

}
