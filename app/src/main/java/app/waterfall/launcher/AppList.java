/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;

/**
 * The app list layer: a search box over a list (or grid) of every app. It sits on top of the home
 * screen and stays hidden until {@link HomeActivity#setMode} shows it. The rows themselves come from
 * {@link DrawerAdapter}.
 */
final class AppList {
    private final HomeActivity home;
    private final Look look;

    /** The whole layer, faded and slid in and out by {@link HomeActivity#setMode}. */
    final LinearLayout layer;
    final EditText searchEdit;
    final ListView list;
    final DrawerAdapter adapter;

    AppList(HomeActivity home) {
        this.home = home;
        look = home.look;
        layer = new LinearLayout(home);
        layer.setOrientation(LinearLayout.VERTICAL);
        layer.setVisibility(View.INVISIBLE);
        layer.setAlpha(0f);

        searchEdit = new EditText(home);
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(home, 48));
        box.setMargins(Ui.dp(home, 10), 0, Ui.dp(home, 10), Ui.dp(home, 4));
        layer.addView(buildSearchBox(), box);

        list = new ListView(home);
        adapter = new DrawerAdapter(home, look);
        styleList();
        layer.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        listenToSearchBox();
        listenToList();
    }

    // ---- building ---------------------------------------------------------------------------------

    /** A rounded box: magnifying glass, the text field and a button that clears or closes. */
    private View buildSearchBox() {
        LinearLayout searchBox = new LinearLayout(home);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Ui.round(Ui.withAlpha(look.text, 0.13f), Ui.dpf(home, 24)));
        searchBox.setPadding(Ui.dp(home, 14), 0, Ui.dp(home, 4), 0);
        ImageView mag = new ImageView(home);
        mag.setImageDrawable(new Glyph(Glyph.SEARCH, look.sub));
        searchBox.addView(mag, new LinearLayout.LayoutParams(Ui.dp(home, 24), Ui.dp(home, 24)));
        searchEdit.setBackground(null);
        searchEdit.setHint("Search apps");
        look.style(searchEdit, Look.SEARCH_SP, look.text, false);
        searchEdit.setHintTextColor(look.faint);
        searchEdit.setSingleLine(true);
        searchEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchEdit.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchEdit.setPadding(Ui.dp(home, 10), 0, Ui.dp(home, 6), 0);
        searchBox.addView(searchEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        ImageView clear = new ImageView(home);
        clear.setImageDrawable(new Glyph(Glyph.CLOSE, look.sub));
        clear.setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.2f), Ui.dpf(home, 20)));
        clear.setContentDescription("Close search");
        clear.setOnClickListener(v -> {
            if (searchEdit.length() > 0) searchEdit.setText("");
            else home.setMode(HomeActivity.MODE_HOME, true);
        });
        searchBox.addView(clear, new LinearLayout.LayoutParams(Ui.dp(home, 42), Ui.dp(home, 42)));
        return searchBox;
    }

    /** Plain rows with no dividers or scroll bar, and a soft highlight where the finger presses. */
    private void styleList() {
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setVerticalScrollBarEnabled(false);
        list.setClipToPadding(false);
        // Must be a state-aware drawable: a plain shape would stay painted wherever the list was
        // last touched, which looked like a second, misplaced selection.
        list.setSelector(Ui.pressable(Ui.withAlpha(look.text, 0.14f), Ui.dpf(home, 16)));
        list.setCacheColorHint(0);
        list.setOnTouchListener(new EdgePull(list, home));
        if (look.lite) list.setOverScrollMode(View.OVER_SCROLL_NEVER);
    }

    // ---- what taps, typing and scrolling do ----------------------------------------------------------

    private void listenToSearchBox() {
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
        searchEdit.setOnEditorActionListener((v, actionId, event) -> {
            // Some keyboards send the Go key as a key-down and key-up pair: act on the down
            // only.
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            if (adapter.searching()) openResult(adapter.firstAction(), null);
            return true;
        });
        searchEdit.setOnFocusChangeListener((v, hasFocus) -> {
            // Tapping the box while browsing the list switches to search.
            if (hasFocus && home.mode == HomeActivity.MODE_DRAWER) home.mode = HomeActivity.MODE_SEARCH;
        });
    }

    private void listenToList() {
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int state) {
                // Scrolling the results by finger puts the keyboard away so the whole list shows.
                // The query stays; tapping the search box brings the keyboard back.
                if (state == SCROLL_STATE_TOUCH_SCROLL && home.mode == HomeActivity.MODE_SEARCH
                        && home.prefs.b(Prefs.SCROLL_HIDES_KEYBOARD, true)) {
                    hideKeyboard();
                    searchEdit.clearFocus();
                    home.root.requestFocus();
                    home.mode = HomeActivity.MODE_DRAWER;
                }
            }

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
            }
        });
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
                home.menus.showAppSheet(e, cell, null);
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            openResult(adapter.getItem(position), view);
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            AppEntry e = DrawerAdapter.appOf(adapter.getItem(position));
            if (e == null) return false;
            hideKeyboard();
            home.menus.showAppSheet(e, view, null);
            return true;
        });
    }

    /** Handles a tap on anything in the app list or search results. */
    void openResult(Object o, View view) {
        if (o == null) return;
        AppEntry e = DrawerAdapter.appOf(o);
        if (e != null) {
            home.launch(e, view instanceof DrawerAdapter.Row ? ((DrawerAdapter.Row) view).icon : view);
        } else if (o == DrawerAdapter.PRIVATE_TOGGLE) {
            home.actions.togglePrivateSpace();
        } else if (o instanceof SearchExtras.Item) {
            SearchExtras.Item it = (SearchExtras.Item) o;
            SearchExtras.run(home, it);
            if (it.intent != null) home.setMode(HomeActivity.MODE_HOME, false);
        }
    }

    // ---- keyboard and query -----------------------------------------------------------------------

    /** Rebuilds the list and the letters on the alphabet strip. */
    void refresh() {
        adapter.refresh();
        home.alphabet.setLetters(adapter.letters);
    }

    /** Puts the keyboard away and empties the search box, so the list shows every app again. */
    void clearSearch() {
        hideKeyboard();
        if (searchEdit.length() > 0) searchEdit.setText("");
        searchEdit.clearFocus();
        home.root.requestFocus();
    }

    /**
     * Focuses the search box and raises the keyboard. Delayed slightly: the keyboard ignores
     * requests made during a layout pass.
     */
    void showKeyboard() {
        searchEdit.requestFocus();
        searchEdit.postDelayed(() -> {
            if (home.mode != HomeActivity.MODE_SEARCH) return;
            try {
                InputMethodManager imm = (InputMethodManager) home.getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.showSoftInput(searchEdit, InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {
            }
        }, 80);
    }

    /** Lowers the keyboard if it is up. */
    void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) home.getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(home.root.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Updates the list for the search text, and opens the only result straight away if that setting
     * is on.
     */
    void onQueryChanged(String q) {
        adapter.setQuery(q);
        home.alphabet.setLetters(adapter.letters);
        if (adapter.searching()) list.setSelection(0);
        if (home.prefs.b(Prefs.AUTO_LAUNCH, false) && q.trim().length() >= 2) {
            AppEntry only = adapter.singleHit();
            if (only != null) home.launch(only, null);
        }
    }
}
