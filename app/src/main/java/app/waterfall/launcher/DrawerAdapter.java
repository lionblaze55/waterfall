/*
 * Waterfall Launcher
 *
 * Search ranking combines KISS Launcher's fuzzy score with its usage-history ("frecency") idea
 * (https://github.com/Neamar/KISS), GPL-3.0-or-later.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Backs the all-apps list: lettered sections normally, ranked results while searching. */
final class DrawerAdapter extends BaseAdapter {

    /** An app found by search, with the label positions that matched. */
    static final class Hit {
        final AppEntry app;
        final int score;
        final int[] matched;

        Hit(AppEntry app, int score, List<Integer> idx) {
            this.app = app;
            this.score = score;
            matched = new int[idx.size()];
            for (int i = 0; i < matched.length; i++) matched[i] = idx.get(i);
        }
    }

    /** Grid mode: one list row holding up to {@code columns} apps (AppEntry or Hit). */
    static final class GridRow {
        final Object[] cells;

        GridRow(Object[] cells) {
            this.cells = cells;
        }
    }

    /** Receives taps on grid cells, which handle their own clicks. */
    interface CellHost {
        void onCellClick(Object item, View icon);

        void onCellLongClick(Object item, View cell);
    }

    /** Marker for the "lock / unlock Private Space" row. */
    static final Object PRIVATE_TOGGLE = new Object();

    private static final int TYPE_HEADER = 0, TYPE_APP = 1, TYPE_EXTRA = 2, TYPE_GRID = 3;

    private final Context ctx;
    private final Look look;
    private final WaterfallApp app;
    // The rows, as plain objects whose class decides how each is drawn (see getItemViewType): a
    // Character is a letter header, a String a section title, AppEntry or Hit an app,
    // SearchExtras.Item a quick answer or web search, GridRow a row of grid cells, PRIVATE_TOGGLE
    // the Private Space lock row.
    private final ArrayList<Object> items = new ArrayList<>();
    // The letters shown on the alphabet strip, and the list position of each letter's header (same
    // order). Only filled in A-to-Z mode; search results have no sections.
    final ArrayList<Character> letters = new ArrayList<>();
    final ArrayList<Integer> letterPos = new ArrayList<>();
    String query = "";
    int highlight = -1;
    /** Grid mode: which cell of the highlighted row. */
    int highlightCell = -1;
    private int hitCount, topCount;
    final boolean grid;
    final int columns;
    CellHost cellHost;

    /**
     * Reads list or grid mode and the column count once; the home screen makes a new adapter when
     * they change.
     */
    DrawerAdapter(Context ctx, Look look) {
        this.ctx = ctx;
        this.look = look;
        this.app = WaterfallApp.self;
        grid = "grid".equals(app.prefs.s(Prefs.DRAWER_LAYOUT, "list"));
        columns = Math.max(3, Math.min(5, app.prefs.i(Prefs.GRID_COLUMNS, 4)));
    }

    /** Adds apps either one per row or packed into grid rows. */
    private void addApps(List<?> apps) {
        if (!grid) {
            items.addAll(apps);
            return;
        }
        for (int i = 0; i < apps.size(); i += columns) {
            Object[] cells = new Object[columns];
            for (int c = 0; c < columns && i + c < apps.size(); c++) cells[c] = apps.get(i + c);
            items.add(new GridRow(cells));
        }
    }

    /** The item a list position and grid cell point at (the row itself outside grid mode). */
    Object itemAt(int position, int cell) {
        Object o = getItem(position);
        if (o instanceof GridRow) {
            GridRow g = (GridRow) o;
            return cell >= 0 && cell < g.cells.length ? g.cells[cell] : null;
        }
        return o;
    }

    /** Rebuilds the rows from the current app list (after apps or settings changed). */
    void refresh() {
        rebuild();
    }

    /** Filters and ranks the list for a search; an empty query shows every app A to Z. */
    void setQuery(String q) {
        q = q == null ? "" : q;
        if (q.equals(query)) return;
        query = q;
        rebuild();
    }

    /** True while there is a query, so the list shows ranked results instead of A to Z. */
    boolean searching() {
        return query.trim().length() > 0;
    }

    /** What the keyboard's Go key opens: the first result that does something. */
    Object firstAction() {
        for (Object o : items) {
            if (o instanceof GridRow) return ((GridRow) o).cells[0];
            if (o instanceof Hit || o instanceof AppEntry) return o;
            if (o instanceof SearchExtras.Item) {
                SearchExtras.Item it = (SearchExtras.Item) o;
                if (it.intent != null || it.copy != null) return o;
            }
        }
        return null;
    }

    /** The only app found, when search narrowed to exactly one and found no quick answers. */
    AppEntry singleHit() {
        if (hitCount != 1 || topCount != 0) return null;
        for (Object o : items) {
            if (o instanceof Hit) return ((Hit) o).app;
            if (o instanceof GridRow && ((GridRow) o).cells[0] instanceof Hit) {
                return ((Hit) ((GridRow) o).cells[0]).app;
            }
        }
        return null;
    }

    /** The app a list item stands for (an app row or a search hit), or null for anything else. */
    static AppEntry appOf(Object o) {
        if (o instanceof AppEntry) return (AppEntry) o;
        if (o instanceof Hit) return ((Hit) o).app;
        return null;
    }

    /**
     * Builds the row list: lettered sections when idle; quick answers, ranked apps, settings pages
     * and a web search while searching; dot shortcuts replace everything.
     */
    private void rebuild() {
        items.clear();
        letters.clear();
        letterPos.clear();
        highlight = -1;
        highlightCell = -1;
        hitCount = 0;
        topCount = 0;
        String trimmed = query.trim();
        if (trimmed.length() == 0) {
            // A to Z: visible() is already sorted, so a new section starts whenever the first
            // letter changes. Apps are collected per section so that grid mode can pack each letter
            // into its own rows.
            char last = 0;
            ArrayList<AppEntry> section = new ArrayList<>();
            for (AppEntry e : app.apps.visible()) {
                if (e.letter != last) {
                    addApps(section);
                    section.clear();
                    last = e.letter;
                    letters.add(Character.valueOf(last));
                    letterPos.add(Integer.valueOf(items.size()));
                    items.add(Character.valueOf(last));
                }
                section.add(e);
            }
            addApps(section);
            if (app.apps.privateUser != null) {
                items.add("Private space");
                items.add(PRIVATE_TOGGLE);
                addApps(app.apps.privateApps());
            }
        } else {
            // A query starting with "." is a search-engine shortcut (".w cats"): show only those
            // rows.
            List<SearchExtras.Item> dot = SearchExtras.dot(trimmed, app.prefs);
            if (dot != null) {
                items.addAll(dot);
                topCount = dot.size();
            } else {
                // Search results, top to bottom: quick answers (sum, timer, phone number, web
                // address), matching apps, matching Android settings pages, and finally a web
                // search with the chosen engine. Unknown engine ids (from an old backup) fall back
                // to the first entry, the system default.
                List<SearchExtras.Item> top = SearchExtras.top(ctx, trimmed, app.prefs);
                topCount = top.size();
                items.addAll(top);
                List<Hit> hits = rank(trimmed);
                hitCount = hits.size();
                addApps(hits);
                items.addAll(SearchExtras.settings(ctx, trimmed, app.prefs));
                String engine = app.prefs.s(Prefs.SEARCH_ENGINE, "system");
                String[] e = SearchExtras.ENGINES[0];
                for (String[] x : SearchExtras.ENGINES) {
                    if (x[0].equals(engine)) e = x;
                }
                items.add(SearchExtras.web(e, trimmed));
            }
        }
        notifyDataSetChanged();
    }

    /** Fuzzy score (KISS) plus a bonus for apps you open often and recently. */
    private List<Hit> rank(String q) {
        FuzzyScore fs = new FuzzyScore(FuzzyScore.foldQuery(q));
        ArrayList<Hit> out = new ArrayList<>();
        if (fs.isEmpty()) return out;
        // One FuzzyScore is reused for every app; match() refills its matched/score/indices fields.
        boolean oneLetter = FuzzyScore.foldQuery(q).length() == 1;
        boolean useUsage = app.prefs.b(Prefs.SEARCH_USAGE, true);
        long now = System.currentTimeMillis();
        for (AppEntry e : app.apps.searchable()) {
            String folded = e.folded;
            if (!fs.match(folded)) continue;
            int first = fs.indices.get(0);
            boolean wordStart = first == 0 || folded.charAt(first - 1) == ' ';
            if (oneLetter && !wordStart) continue; // a single letter only finds words starting with it
            int score = fs.score + (first == 0 ? 25 : 0); // matching from the very start wins ties
            if (useUsage) score += app.usage.boost(e.key, now);
            out.add(new Hit(e, score, fs.indices));
        }
        // Best score first; equal scores fall back to alphabetical order so results don't jump
        // around as you type.
        Collections.sort(out, (a, b) -> {
            if (a.score != b.score) return a.score > b.score ? -1 : 1;
            return a.app.sortKey.compareTo(b.app.sortKey);
        });
        return out;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return position >= 0 && position < items.size() ? items.get(position) : null;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getViewTypeCount() {
        return 4;
    }

    @Override
    public int getItemViewType(int position) {
        Object o = items.get(position);
        if (o instanceof GridRow) return TYPE_GRID;
        if (o instanceof AppEntry || o instanceof Hit) return TYPE_APP;
        if (o instanceof SearchExtras.Item || o == PRIVATE_TOGGLE) return TYPE_EXTRA;
        return TYPE_HEADER;
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        // Grid rows aren't clickable as a whole: their cells are.
        int t = position >= 0 && position < items.size() ? getItemViewType(position) : TYPE_HEADER;
        return t != TYPE_HEADER && t != TYPE_GRID;
    }

    /**
     * The view for one row. Rows are recycled by the ListView: {@code old} is a row of the same type
     * that scrolled off the screen, to be refilled, or null. So every method below sets every field
     * every time (labels, icons, dots and highlights), or a row would show leftovers.
     */
    @Override
    public View getView(int position, View old, ViewGroup parent) {
        Object o = items.get(position);
        switch (getItemViewType(position)) {
            case TYPE_GRID:
                return gridRow(position, (GridRow) o, old);
            case TYPE_APP:
                return appRow(position, o, old);
            case TYPE_EXTRA:
                return extraRow(position, o, old);
            default:
                return headerRow(o, old);
        }
    }

    /** A row of the grid layout. */
    private View gridRow(int position, GridRow g, View convertView) {
        GridRowView row = convertView instanceof GridRowView ? (GridRowView) convertView
                : new GridRowView(ctx, look, columns, this);
        for (int c = 0; c < columns; c++) {
            row.cells[c].bind(g.cells[c], this);
            row.cells[c].setHighlighted(position == highlight && c == highlightCell);
        }
        return row;
    }

    /** An app, in the A to Z list or as a search result with its matched letters highlighted. */
    private View appRow(int position, Object o, View convertView) {
        Row row = convertView instanceof Row ? (Row) convertView : new Row(ctx, look);
        AppEntry e = appOf(o);
        if (o instanceof Hit) {
            row.label.setText(highlighted(e.label, ((Hit) o).matched));
        } else {
            row.label.setText(e.label);
        }
        // The icon cache fades paused work apps; this line says why.
        row.setSub(e.paused ? "Work apps paused · tap to resume" : null);
        if (!look.hideIcons) {
            WaterfallApp.self.icons.bind(row.icon, e);
            row.icon.setDot(WaterfallApp.self.notifs.has(e), look.accent);
        }
        row.setHighlighted(position == highlight);
        return row;
    }

    /** Anything else that can be tapped: quick answers, settings pages, web search, Private Space. */
    private View extraRow(int position, Object o, View convertView) {
        Row row = convertView instanceof Row ? (Row) convertView : new Row(ctx, look);
        if (o == PRIVATE_TOGGLE) {
            boolean locked = app.apps.privateLocked;
            row.label.setText(locked ? "Unlock private space" : "Lock private space");
            row.setSub(null);
            if (!look.hideIcons) row.icon.setImageDrawable(new Glyph(locked ? Glyph.LOCK : Glyph.UNLOCK, look.sub));
        } else {
            SearchExtras.Item it = (SearchExtras.Item) o;
            row.label.setText(it.title);
            row.setSub(it.sub);
            if (!look.hideIcons) row.icon.setImageDrawable(new Glyph(it.glyph, look.sub));
        }
        if (!look.hideIcons) {
            row.icon.setTag(null);
            row.icon.setDot(false, 0);
        }
        row.setHighlighted(position == highlight);
        return row;
    }

    /** A letter or section heading. */
    private View headerRow(Object o, View convertView) {
        TextView tv;
        if (convertView instanceof TextView) {
            tv = (TextView) convertView;
        } else {
            // Letter and section headers: styled once when created, since the look can't change
            // while this adapter exists (a new look builds a new screen). Rebinding only sets text.
            tv = new TextView(ctx);
            tv.setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT,
                    AbsListView.LayoutParams.WRAP_CONTENT));
            int side = Ui.dp(ctx, 10);
            tv.setGravity((look.mirrored ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            look.style(tv, Look.CAPTION_SP, look.accent, true);
            tv.setPadding(side, Ui.dp(ctx, 16), side, Ui.dp(ctx, 4));
        }
        tv.setText(String.valueOf(o));
        return tv;
    }

    /** The label with the matched letters drawn bold in the accent colour. */
    private CharSequence highlighted(String label, int[] idx) {
        SpannableString s = new SpannableString(label);
        for (int i : idx) {
            if (i < 0 || i >= label.length()) continue;
            s.setSpan(new ForegroundColorSpan(look.accent), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new StyleSpan(Typeface.BOLD), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    /** One row in the list: an app, or a search result with an optional second line. */
    static final class Row extends LinearLayout {
        final IconView icon;
        final TextView label;
        final TextView sub;
        private final Look look;

        Row(Context c, Look look) {
            super(c);
            this.look = look;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            int padH = Ui.dp(c, 10), padV = Ui.dp(c, 8);
            setPadding(padH, padV, padH, padV);
            setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT,
                    AbsListView.LayoutParams.WRAP_CONTENT));
            // One app-list row: icon, then a column with the label and an optional second line
            // (used for "Work apps paused" and quick-answer details). In the left-handed layout the
            // order flips so the text lines up with the strip on the left. List icons are drawn at
            // 90% of the favorites' size.
            int size = Math.round(look.iconPx * 0.9f);
            icon = new IconView(c);
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            label = new TextView(c);
            look.style(label, look.listSp, look.text, false);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
            col.addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            sub = new TextView(c);
            look.style(sub, Look.CAPTION_SP, look.sub, false);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setGravity(look.mirrored ? Gravity.RIGHT : Gravity.LEFT);
            sub.setVisibility(GONE);
            col.addView(sub, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            LayoutParams llp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            int gap = look.hideIcons ? 0 : Ui.dp(c, 16);
            if (look.mirrored) {
                llp.rightMargin = gap;
                addView(col, llp);
                if (!look.hideIcons) addView(icon, new LayoutParams(size, size));
            } else {
                llp.leftMargin = gap;
                if (!look.hideIcons) addView(icon, new LayoutParams(size, size));
                addView(col, llp);
            }
            setMinimumHeight(size + padV * 2);
        }

        void setSub(CharSequence s) {
            boolean has = s != null && s.length() > 0;
            sub.setText(has ? s : "");
            sub.setVisibility(has ? VISIBLE : GONE);
        }

        void setHighlighted(boolean on) {
            setBackground(on ? Ui.round(Ui.withAlpha(look.text, 0.18f), Ui.dpf(getContext(), 16)) : null);
            label.setTextColor(on ? look.accent : look.text);
        }
    }

    /** A grid row: {@code columns} cells side by side. */
    static final class GridRowView extends LinearLayout {
        final Cell[] cells;

        GridRowView(Context c, Look look, int columns, DrawerAdapter adapter) {
            super(c);
            setOrientation(HORIZONTAL);
            setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT,
                    AbsListView.LayoutParams.WRAP_CONTENT));
            if (look.mirrored) setLayoutDirection(LAYOUT_DIRECTION_RTL);
            cells = new Cell[columns];
            for (int i = 0; i < columns; i++) {
                cells[i] = new Cell(c, look);
                addView(cells[i], new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
            }
        }

        /** The cell under an x position in this row's coordinates. */
        int cellAt(float x) {
            for (int i = 0; i < cells.length; i++) {
                View v = cells[i];
                if (x >= v.getLeft() && x < v.getRight()) return i;
            }
            return x < 0 ? (getLayoutDirection() == LAYOUT_DIRECTION_RTL ? cells.length - 1 : 0)
                    : (getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 0 : cells.length - 1);
        }
    }

    /** One app in the grid: icon above a short label. */
    static final class Cell extends LinearLayout {
        final IconView icon;
        final TextView label;
        private final Look look;
        Object item;

        Cell(Context c, Look look) {
            super(c);
            this.look = look;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            int p = Ui.dp(c, 6);
            setPadding(p, Ui.dp(c, 10), p, Ui.dp(c, 10));
            setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.16f), Ui.dpf(c, 16)));
            icon = new IconView(c);
            int size = look.iconPx;
            if (!look.hideIcons) {
                LayoutParams ilp = new LayoutParams(size, size);
                ilp.bottomMargin = Ui.dp(c, 6);
                addView(icon, ilp);
            }
            label = new TextView(c);
            look.style(label, look.hideIcons ? look.listSp - 2f : 13f, look.text, false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(look.hideIcons ? 3 : 1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }

        // One grid cell. Cells handle their own taps (a ListView only reports taps on whole rows)
        // and pass them to the adapter's CellHost. Empty cells at the end of a short last row stay
        // invisible but keep their space, so the columns line up.
        void bind(Object o, DrawerAdapter adapter) {
            item = o;
            AppEntry e = appOf(o);
            if (e == null) {
                setVisibility(INVISIBLE);
                setOnClickListener(null);
                setOnLongClickListener(null);
                return;
            }
            setVisibility(VISIBLE);
            label.setText(o instanceof Hit ? adapter.highlighted(e.label, ((Hit) o).matched) : e.label);
            setContentDescription(e.label);
            if (!look.hideIcons) {
                WaterfallApp.self.icons.bind(icon, e);
                icon.setDot(WaterfallApp.self.notifs.has(e), look.accent);
            }
            setOnClickListener(v -> {
                if (adapter.cellHost != null) adapter.cellHost.onCellClick(item, look.hideIcons ? v : icon);
            });
            setOnLongClickListener(v -> {
                if (adapter.cellHost != null) adapter.cellHost.onCellLongClick(item, v);
                return true;
            });
        }

        void setHighlighted(boolean on) {
            setBackground(on ? Ui.round(Ui.withAlpha(look.text, 0.18f), Ui.dpf(getContext(), 16))
                    : Ui.pressable(Ui.withAlpha(look.text, 0.16f), Ui.dpf(getContext(), 16)));
            label.setTextColor(on ? look.accent : look.text);
        }
    }
}
