/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RemoteViews;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Full-screen widget chooser that shows what each widget looks like before it is added: the
 * widget's own live preview layout on Android 12+, otherwise its preview image, plus its
 * description, size and whether it can be resized. Returns the chosen provider.
 */
public class WidgetPickerActivity extends Activity {
    static final String EXTRA_PROVIDER = "provider";

    /** A row in the picker: an app header (info == null) or one of its widgets. */
    private static final class Entry {
        AppWidgetProviderInfo info;
        String label, app, description, size;
        boolean header;
    }

    private final ArrayList<Entry> all = new ArrayList<>();
    private final ArrayList<Entry> shown = new ArrayList<>();
    private Adapter adapter;
    private int textPrimary, textSecondary, cardBg, previewBg;
    private int dpi;

    /** Preview images can be large: keep only a handful in memory. */
    private final LinkedHashMap<ComponentName, Drawable> images =
            new LinkedHashMap<ComponentName, Drawable>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ComponentName, Drawable> e) {
            return size() > 24;
        }
    };
    /** Live previews (Android 12+), inflated once each. */
    private final HashMap<ComponentName, View> live = new HashMap<>();
    private final HashMap<ComponentName, Boolean> loading = new HashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("Add widget");
        // This screen follows the system theme (light or dark), not the wallpaper: it is an
        // ordinary full-screen activity. Layout: a search box above a list of app headers and
        // widget cards, filled in by load().
        dpi = getResources().getDisplayMetrics().densityDpi;
        textPrimary = attr(android.R.attr.textColorPrimary, 0xFF202020);
        textSecondary = attr(android.R.attr.textColorSecondary, 0xFF707070);
        boolean night = Ui.isNight(this);
        cardBg = night ? 0xFF22282D : 0xFFF2F5F7;
        previewBg = night ? 0xFF15191C : 0xFFE3E8EC;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        EditText search = new EditText(this);
        search.setHint("Search widgets");
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 4));
        col.addView(search, slp);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, Ui.dp(this, 24));
        adapter = new Adapter();
        list.setAdapter(adapter);
        col.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(col);

        load();
        filter("");
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter(s.toString());
            }
        });
    }

    /** A colour from the current theme. */
    private int attr(int a, int fallback) {
        try {
            TypedArray t = obtainStyledAttributes(new int[]{a});
            int c = t.getColor(0, fallback);
            t.recycle();
            return c;
        } catch (Throwable e) {
            return fallback;
        }
    }

    // ---- data ---------------------------------------------------------------------------------

    /**
     * Reads every installed widget, with its app name, description and size, sorted by app then
     * name.
     */
    private void load() {
        List<AppWidgetProviderInfo> providers = null;
        try {
            providers = AppWidgetManager.getInstance(this).getInstalledProviders();
        } catch (Throwable ignored) {
        }
        if (providers == null) return;
        PackageManager pm = getPackageManager();
        HashMap<String, String> appNames = new HashMap<>();
        ArrayList<Entry> list = new ArrayList<>();
        for (AppWidgetProviderInfo info : providers) {
            Entry e = new Entry();
            e.info = info;
            String pkg = info.provider.getPackageName();
            String app = appNames.get(pkg);
            if (app == null) {
                try {
                    app = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
                } catch (Throwable t) {
                    app = pkg;
                }
                appNames.put(pkg, app);
            }
            e.app = app;
            try {
                e.label = info.loadLabel(pm);
            } catch (Throwable t) {
                e.label = null;
            }
            if (e.label == null || e.label.length() == 0) e.label = app;
            e.description = description(info);
            e.size = sizeText(info);
            list.add(e);
        }
        Collections.sort(list, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int c = a.app.compareToIgnoreCase(b.app);
                return c != 0 ? c : a.label.compareToIgnoreCase(b.label);
            }
        });
        all.addAll(list);
    }

    /** Shows widgets whose name or app name contains the query, with a header for each app. */
    private void filter(String q) {
        String needle = q.trim().toLowerCase(Locale.getDefault());
        shown.clear();
        String lastApp = null;
        for (Entry e : all) {
            if (needle.length() > 0 && !e.label.toLowerCase(Locale.getDefault()).contains(needle)
                    && !e.app.toLowerCase(Locale.getDefault()).contains(needle)) {
                continue;
            }
            if (!e.app.equals(lastApp)) {
                Entry h = new Entry();
                h.header = true;
                h.app = e.app;
                h.info = e.info;
                shown.add(h);
                lastApp = e.app;
            }
            shown.add(e);
        }
        adapter.notifyDataSetChanged();
    }

    /** Android 12+ widgets can describe themselves. */
    private String description(AppWidgetProviderInfo info) {
        if (Build.VERSION.SDK_INT < 31) return null;
        try {
            Object d = AppWidgetProviderInfo.class.getMethod("loadDescription", Context.class).invoke(info, this);
            return d == null ? null : d.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** "4 × 2 · resizable", using the widget's own target size on Android 12+. */
    private String sizeText(AppWidgetProviderInfo info) {
        int w = 0, h = 0;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                w = AppWidgetProviderInfo.class.getField("targetCellWidth").getInt(info);
                h = AppWidgetProviderInfo.class.getField("targetCellHeight").getInt(info);
            } catch (Throwable ignored) {
            }
        }
        float density = getResources().getDisplayMetrics().density;
        if (w <= 0) w = cells(info.minWidth / density);
        if (h <= 0) h = cells(info.minHeight / density);
        StringBuilder b = new StringBuilder();
        b.append(w).append(" × ").append(h);
        if (info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE) b.append("  ·  resizable");
        if (info.configure != null) b.append("  ·  asks for settings");
        return b.toString();
    }

    /** Classic launcher cell maths: n cells span 70n − 30 dp. */
    private static int cells(float dp) {
        return Math.max(1, (int) Math.ceil((dp + 30f) / 70f));
    }

    /** Returns the chosen widget to the home screen and closes. */
    private void choose(Entry e) {
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_PROVIDER, e.info.provider));
        finish();
    }

    // ---- previews ------------------------------------------------------------------------------

    /** The widget's live preview layout (Android 12+), or 0 if it has none. */
    private static int previewLayout(AppWidgetProviderInfo info) {
        if (Build.VERSION.SDK_INT < 31) return 0;
        try {
            return AppWidgetProviderInfo.class.getField("previewLayout").getInt(info);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Puts the best available preview into {@code box}. */
    private void bindPreview(final FrameLayout box, final Entry e) {
        box.removeAllViews();
        final ComponentName cn = e.info.provider;
        box.setTag(cn);

        // Best preview first: Android 12+ widgets can declare a live preview layout, which is
        // inflated here with sample content exactly as the widget would look. Inflating is slow, so
        // each is made once and reused (null is remembered too, so a failing one isn't retried).
        // Otherwise fall back to the preview image, loaded in the background, and finally the app's
        // icon.
        int layout = previewLayout(e.info);
        if (layout != 0) {
            View v = live.get(cn);
            if (v == null && !live.containsKey(cn)) {
                try {
                    RemoteViews rv = new RemoteViews(cn.getPackageName(), layout);
                    v = rv.apply(getApplicationContext(), box);
                } catch (Throwable t) {
                    v = null;
                }
                live.put(cn, v);
            }
            if (v != null) {
                if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
                int h = Math.min(Ui.dp(this, 200), Math.max(Ui.dp(this, 80), Math.round(e.info.minHeight * 1.1f)));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h,
                        Gravity.CENTER);
                box.addView(v, lp);
                return;
            }
        }

        Drawable cached = images.get(cn);
        if (cached != null) {
            showImage(box, cached);
            return;
        }
        showImage(box, null);
        if (loading.containsKey(cn)) return;
        loading.put(cn, Boolean.TRUE);
        WaterfallApp.self.io.execute(new Runnable() {
            @Override
            public void run() {
                Drawable d = null;
                try {
                    d = e.info.loadPreviewImage(WidgetPickerActivity.this, dpi);
                } catch (Throwable ignored) {
                }
                if (d == null) {
                    try {
                        d = e.info.loadIcon(WidgetPickerActivity.this, dpi);
                    } catch (Throwable ignored) {
                    }
                }
                final Drawable fd = d;
                WaterfallApp.self.main.post(new Runnable() {
                    @Override
                    public void run() {
                        loading.remove(cn);
                        if (isFinishing() || fd == null) return;
                        images.put(cn, fd);
                        // The card may have been recycled for another widget meanwhile.
                        if (cn.equals(box.getTag())) showImage(box, fd);
                    }
                });
            }
        });
    }

    /** Shows a preview image (or an empty placeholder while it loads), at most 180 dp tall. */
    private void showImage(FrameLayout box, Drawable d) {
        box.removeAllViews();
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setMaxHeight(Ui.dp(this, 180));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (d != null) iv.setImageDrawable(d);
        int pad = Ui.dp(this, 12);
        iv.setPadding(pad, pad, pad, pad);
        box.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                d == null ? Ui.dp(this, 96) : ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
    }

    // ---- list ------------------------------------------------------------------------------------

    /** App headers and widget cards. */
    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return shown.get(position).header ? 0 : 1;
        }

        @Override
        public boolean isEnabled(int position) {
            return false; // cards handle their own taps
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final Entry e = shown.get(position);
            if (e.header) {
                TextView t = convertView instanceof TextView
                        ? (TextView) convertView : new TextView(WidgetPickerActivity.this);
                t.setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT,
                        AbsListView.LayoutParams.WRAP_CONTENT));
                t.setText(e.app);
                t.setTextSize(14f);
                t.setTextColor(textSecondary);
                t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                t.setPadding(Ui.dp(WidgetPickerActivity.this, 20), Ui.dp(WidgetPickerActivity.this, 18),
                        Ui.dp(WidgetPickerActivity.this, 20), Ui.dp(WidgetPickerActivity.this, 6));
                return t;
            }
            Card card = convertView instanceof Card ? (Card) convertView : new Card();
            card.bind(e);
            return card;
        }
    }

    /**
     * One widget: preview on top, name and details below. A transparent layer on top takes the tap,
     * so the live preview's own buttons can't be pressed.
     */
    private final class Card extends FrameLayout {
        final FrameLayout preview;
        final TextView title, sub;

        Card() {
            super(WidgetPickerActivity.this);
            Context c = getContext();
            setLayoutParams(new AbsListView.LayoutParams(AbsListView.LayoutParams.MATCH_PARENT,
                    AbsListView.LayoutParams.WRAP_CONTENT));
            int m = Ui.dp(c, 16);
            setPadding(m, Ui.dp(c, 4), m, Ui.dp(c, 8));
            LinearLayout inner = new LinearLayout(c);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setBackground(Ui.pressable(cardBg, 0x22000000, Ui.dpf(c, 18)));
            inner.setClipToOutline(true);
            preview = new FrameLayout(c);
            preview.setBackgroundColor(previewBg);
            preview.setMinimumHeight(Ui.dp(c, 96));
            inner.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout text = new LinearLayout(c);
            text.setOrientation(LinearLayout.VERTICAL);
            text.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 14));
            title = new TextView(c);
            title.setTextSize(16f);
            title.setTextColor(textPrimary);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(title);
            sub = new TextView(c);
            sub.setTextSize(13f);
            sub.setTextColor(textSecondary);
            sub.setPadding(0, Ui.dp(c, 2), 0, 0);
            text.addView(sub);
            inner.addView(text);
            addView(inner, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            // The live preview is a real widget layout; it must not swallow the card's tap.
            FrameLayout shield = new FrameLayout(c);
            shield.setClickable(true);
            shield.setBackground(Ui.pressable(0x22000000, Ui.dpf(c, 18)));
            shield.setTag("shield");
            addView(shield, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        void bind(final Entry e) {
            title.setText(e.label);
            StringBuilder b = new StringBuilder();
            if (e.description != null && e.description.length() > 0) b.append(e.description).append('\n');
            b.append(e.size);
            sub.setText(b);
            bindPreview(preview, e);
            View shield = findViewWithTag("shield");
            shield.setContentDescription("Add " + e.label);
            shield.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    choose(e);
                }
            });
        }
    }
}
