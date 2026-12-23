/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.TypedArray;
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
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Waterfall's settings. Built in code so the project carries no layout XML. */
public class SettingsActivity extends Activity {
    private static final int REQ_EXPORT = 21, REQ_IMPORT = 22, REQ_CALENDAR = 23, REQ_BACKUP_DIR = 24;

    private WaterfallApp app;
    private Prefs prefs;
    private ScrollView scroll;
    private LinearLayout col;
    private int textPrimary, textSecondary, accent;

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

    // ---- list building ---------------------------------------------------------------------------

    /**
     * Rebuilds the whole settings list from the stored values, keeping the scroll position. Called
     * on resume and after each change.
     */
    private void build() {
        // The whole screen is rebuilt from the stored values after every change, which keeps each
        // row's summary text correct with no bookkeeping. It is fast enough because rows are plain
        // views. The scroll position is kept so the screen doesn't jump. Sections, top to bottom:
        // Setup, Look, Home screen, Search, Gestures, Apps, Backup, Reset, Updates, About, Credits.
        // To add a setting: a key in Prefs, then a toggle(), choice() or intChoice() line in the right
        // section here, then read it where it applies (see ARCHITECTURE.md, "Rebuild or refresh").
        final int y = scroll.getScrollY();
        col.removeAllViews();
        col.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 32));

        section("Setup");
        final boolean isDefault = FirstRun.isDefaultHome(this);
        row("Home screen", isDefault ? "Waterfall is your home screen" : "Tap to make Waterfall your home screen",
                new Runnable() {
                    @Override
                    public void run() {
                        FirstRun.requestDefaultHome(SettingsActivity.this);
                    }
                });
        row("Notification access", NotifService.isEnabled(this)
                        ? "On — previews and media controls can appear on the home screen"
                        : "Off — needed for notification previews and media controls. Nothing leaves your phone.",
                new Runnable() {
                    @Override
                    public void run() {
                        FirstRun.openNotificationAccess(SettingsActivity.this);
                    }
                });

        section("Look");
        final WaterfallApp wa = app;
        switchRow("Show app icons", prefs.b(Prefs.HIDE_ICONS, false)
                        ? "Off \u2014 text only. Icons are not even loaded, which saves memory."
                        : "On", !prefs.b(Prefs.HIDE_ICONS, false), new Toggle() {
                    @Override
                    public void set(boolean on) {
                        prefs.put(Prefs.HIDE_ICONS, !on);
                        build();
                    }
                });
        switchRow("Animation-free mode", "No animations, ripples, shadows or alphabet wave, and a smaller "
                        + "icon cache. Best for older or low-end phones."
                        + (wa.liteByDefault() ? " On by default on this phone." : ""),
                wa.lite(), new Toggle() {
                    @Override
                    public void set(boolean on) {
                        prefs.put(Prefs.LITE, on);
                    }
                });
        choice(Prefs.DRAWER_LAYOUT, "list", "App list & search", new String[]{"List", "Grid"},
                new String[]{"list", "grid"});
        if ("grid".equals(prefs.s(Prefs.DRAWER_LAYOUT, "list"))) {
            intChoice(Prefs.GRID_COLUMNS, 4, "Grid columns", new String[]{"3", "4", "5"}, new int[]{3, 4, 5});
        }
        choice(Prefs.TEXT_MODE, "auto", "Text colour",
                new String[]{"Match wallpaper", "Light text", "Dark text"}, new String[]{"auto", "light", "dark"});
        intChoice(Prefs.DIM, 20, "Wallpaper dim",
                new String[]{"Off", "10%", "20%", "30%", "40%", "50%", "60%", "75%"},
                new int[]{0, 10, 20, 30, 40, 50, 60, 75});
        choice(Prefs.ACCENT, "auto", "Accent colour", Look.ACCENT_LABELS, Look.ACCENT_VALUES);
        choice(Prefs.FONT, "sans-serif", "Font", Look.FONT_LABELS, Look.FONT_VALUES);
        choice(Prefs.TEXT_SIZE, "m", "Text size", new String[]{"Small", "Medium", "Large"},
                new String[]{"s", "m", "l"});
        choice(Prefs.ICON_SIZE, "m", "Icon size", new String[]{"Small", "Medium", "Large"},
                new String[]{"s", "m", "l"});
        choice(Prefs.ICON_STYLE, IconCache.STYLE_ORIGINAL, "Icon style",
                new String[]{"Original", "Greyscale", "Themed outlines (Android 13+)"},
                new String[]{IconCache.STYLE_ORIGINAL, IconCache.STYLE_GRAY, IconCache.STYLE_THEMED});
        iconPackRow();
        toggle(Prefs.MIRROR, false, "Left-handed layout", "Put the alphabet on the left and align the list right");
        row("Wallpaper", "Choose a wallpaper", new Runnable() {
            @Override
            public void run() {
                try {
                    startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"));
                } catch (Throwable t) {
                    Ui.toast(SettingsActivity.this, "No wallpaper picker found");
                }
            }
        });

        section("Home screen");
        toggle(Prefs.SHOW_CLOCK, true, "Clock", null);
        clockAppRow();
        weatherRows();
        toggle(Prefs.SHOW_DATE, true, "Date", null);
        toggle(Prefs.SHOW_BATTERY, true, "Battery level", null);
        toggle(Prefs.SHOW_ALARM, true, "Next alarm", null);
        final boolean calendarOk = checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
        switchRow("Next calendar event", "Reads your calendar on this device only",
                prefs.b(Prefs.SHOW_EVENT, false) && calendarOk, new Toggle() {
                    @Override
                    public void set(boolean on) {
                        prefs.put(Prefs.SHOW_EVENT, on);
                        if (on && !calendarOk) {
                            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CALENDAR);
                        }
                    }
                });
        toggle(Prefs.NOTIF_PREVIEW, true, "Notification previews",
                "Show the latest notification under a favorite. When off, only a dot is shown.");
        toggle(Prefs.MEDIA, true, "Media controls",
                "While something plays, show the track with play, skip, like and save on the home screen");
        row("Reset home layout", "Put the clock, date, glance row, media controls and widgets back in "
                + "their default order. Long-press any of them on the home screen to move it.", new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Reset home layout?")
                        .setMessage("The built-in blocks go back to the top in their usual order, followed by "
                                + "your widgets in the order you added them. Nothing is removed.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                prefs.resetLayout();
                                Ui.toast(SettingsActivity.this, "Home layout reset");
                            }
                        }).show();
            }
        });

        section("Search");
        choice(Prefs.SEARCH_ENGINE, "system", "Web search", SearchExtras.engineLabels(), SearchExtras.engineIds());
        row("Search shortcuts", "Start a search with a dot to pick the engine. Tap to see the list.", new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Search shortcuts")
                        .setMessage(SearchExtras.dotHelp()
                                + "\n\nExample: \u201c.w waterfall\u201d searches Wikipedia.")
                        .setPositiveButton(android.R.string.ok, null).show();
            }
        });
        toggle(Prefs.SEARCH_CALC, true, "Quick answers",
                "Calculator (12*3, 80+15%) and timers (5m, 1h 30m)");
        toggle(Prefs.SEARCH_SETTINGS, true, "Settings pages", "Find Wi-Fi, Bluetooth, Display and more by name");
        toggle(Prefs.SEARCH_USAGE, true, "Rank by usage",
                "Apps you open often and recently come first. Kept on this phone only.");
        row("Clear usage history", null, new Runnable() {
            @Override
            public void run() {
                app.usage.clear();
                Ui.toast(SettingsActivity.this, "Usage history cleared");
            }
        });
        toggle(Prefs.SEARCH_HIDDEN, false, "Find hidden apps in search",
                "Hidden apps stay out of the list but can still be found by typing");
        toggle(Prefs.SCROLL_HIDES_KEYBOARD, true, "Hide keyboard when scrolling",
                "Scrolling the search results puts the keyboard away; tap the search box to bring it back");
        toggle(Prefs.AUTO_LAUNCH, false, "Open single search result",
                "Launch an app as soon as it is the only match");

        section("Gestures");
        choice(Prefs.SWIPE_UP, "search", "Swipe up", HomeActions.ACTION_LABELS, HomeActions.ACTION_IDS);
        choice(Prefs.SWIPE_DOWN, "notifications", "Swipe down", HomeActions.ACTION_LABELS, HomeActions.ACTION_IDS);
        choice(Prefs.DOUBLE_TAP, HomeActions.defaultDoubleTap(), "Double-tap empty space",
                HomeActions.ACTION_LABELS, HomeActions.ACTION_IDS);
        choice(Prefs.TWO_DOWN, "quicksettings", "Two-finger swipe down", HomeActions.ACTION_LABELS,
                HomeActions.ACTION_IDS);
        choice(Prefs.TWO_UP, "none", "Two-finger swipe up", HomeActions.ACTION_LABELS, HomeActions.ACTION_IDS);
        if (LockService.supported()) {
            row("Screen lock service", LockService.isEnabled(this)
                            ? "On \u2014 \u201cLock screen\u201d gestures work"
                            : "Off \u2014 needed for \u201cLock screen\u201d gestures. "
                                    + "Tap to open accessibility settings.",
                    new Runnable() {
                        @Override
                        public void run() {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                            } catch (Throwable t) {
                                Ui.toast(SettingsActivity.this, "Couldn\u2019t open accessibility settings");
                            }
                        }
                    });
        }
        toggle(Prefs.ALPHABET, true, "Alphabet strip", "Slide along the screen edge to jump through your apps");
        toggle(Prefs.HAPTICS, true, "Vibration feedback", null);

        section("Apps");
        row("Hidden apps", (prefs.hidden.isEmpty() ? "None" : prefs.hidden.size() + " hidden")
                + ". Hidden apps leave the app list; favorites you hide stay on the home screen.", new Runnable() {
            @Override
            public void run() {
                pickHidden();
            }
        });

        section("Backup");
        final android.net.Uri backupDir = AutoBackup.folder(prefs);
        row("Backup folder", backupDir == null ? "Not set \u2014 tap to choose a folder"
                : AutoBackup.folderLabel(backupDir), new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(i, REQ_BACKUP_DIR);
                } catch (Throwable t) {
                    Ui.toast(SettingsActivity.this, "No folder picker found");
                }
            }
        });
        if (backupDir != null) {
            choice(Prefs.BACKUP_FREQ, "off", "Automatic backups", AutoBackup.FREQ_LABELS, AutoBackup.FREQ_IDS);
            intChoice(Prefs.BACKUP_KEEP, 5, "Backups to keep",
                    new String[]{"Last 3", "Last 5", "Last 10", "Last 30", "All"}, new int[]{3, 5, 10, 30, 0});
            String err = prefs.s(Prefs.BACKUP_ERROR, "");
            long last = prefs.l(Prefs.BACKUP_LAST, 0);
            String status = err.length() > 0 ? err : (last == 0 ? "No backup yet"
                    : "Last backup " + android.text.format.DateUtils.getRelativeTimeSpanString(last,
                    System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS));
            row("Back up now", status, new Runnable() {
                @Override
                public void run() {
                    backupNow();
                }
            });
            row("Restore from backup folder", "Pick one of the saved backups", new Runnable() {
                @Override
                public void run() {
                    restoreFromFolder();
                }
            });
        }
        row("Export settings", "Save favorites, folders and settings to a file", new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("application/json");
                    i.putExtra(Intent.EXTRA_TITLE, "waterfall-backup.json");
                    startActivityForResult(i, REQ_EXPORT);
                } catch (Throwable t) {
                    Ui.toast(SettingsActivity.this, "No file picker found");
                }
            }
        });
        row("Import settings", "Restore from a Waterfall backup file", new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(i, REQ_IMPORT);
                } catch (Throwable t) {
                    Ui.toast(SettingsActivity.this, "No file picker found");
                }
            }
        });

        section("Reset");
        row("Reset settings", "Return every option on this screen to its default. Your favorites, folders, "
                + "hidden and renamed apps, widgets and backups are kept.", new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Reset all settings?")
                        .setMessage("Look, home screen, search and gesture options and the home layout go back to "
                                + "their defaults.\n\nKept: favorites and folders, hidden and renamed apps, "
                                + "widgets, usage history, and your backup folder and schedule.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                prefs.resetSettings();
                                app.icons.clear();
                                app.apps.reload();
                                Ui.toast(SettingsActivity.this, "Settings reset");
                                build();
                            }
                        }).show();
            }
        });

        row("Restart Waterfall", "Stop and start Waterfall again, for when something seems stuck. Nothing "
                + "is lost.", new Runnable() {
            @Override
            public void run() {
                app.restart();
            }
        });

        section("Updates");
        updateRows();

        section("About");
        String version = "";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        row("Waterfall " + version, "Free software under the GNU GPL version 3. No ads and no tracking. "
                + "The internet is only used to check for updates.", null);

        section("Credits");
        link("KISS Launcher", "Search, calculator and icon pack code. GPLv3+, Neamar and contributors.",
                "https://github.com/Neamar/KISS");
        link("Fokus Launcher", "Private Space, screen lock, gestures and search shortcuts. GPLv3, "
                + "Paul Scheduikat and contributors.", "https://github.com/luantak/fokuslauncher");
        link("Arcticons", "The built-in line icons. CC BY-SA 4.0, Arcticons-Team and contributors.",
                "https://github.com/Arcticons-Team/Arcticons");

        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, y);
            }
        });
    }

    /** A row that opens a web page in the browser. */
    private void link(String title, String summary, final String url) {
        row(title, summary, new Runnable() {
            @Override
            public void run() {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Throwable t) {
                    Ui.toast(SettingsActivity.this, "No browser found");
                }
            }
        });
    }

    /** A coloured section heading. */
    private void section(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(13.5f);
        tv.setTextColor(accent);
        tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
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
    private void makeClickable(View row) {
        TypedValue tv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true) && tv.resourceId != 0) {
            row.setBackgroundResource(tv.resourceId);
        }
    }

    /** A plain row; with a null action it is just text. */
    private void row(String title, String summary, final Runnable action) {
        LinearLayout row = baseRow(title, summary);
        if (action == null) return;
        makeClickable(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
    }

    /** Receives a switch's new state. */
    private interface Toggle {
        void set(boolean on);
    }

    /** A row with a switch; tapping anywhere on the row flips it. */
    private void switchRow(String title, String summary, boolean checked, final Toggle toggle) {
        LinearLayout row = baseRow(title, summary);
        final Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setClickable(false);
        sw.setFocusable(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        row.addView(sw, lp);
        makeClickable(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = !sw.isChecked();
                sw.setChecked(on);
                toggle.set(on);
            }
        });
    }

    /** A switch row bound directly to a boolean setting. */
    private void toggle(final String key, boolean def, String title, String summary) {
        switchRow(title, summary, prefs.b(key, def), new Toggle() {
            @Override
            public void set(boolean on) {
                prefs.put(key, on);
            }
        });
    }

    /**
     * A row showing the current choice; tapping opens a single-choice list. {@code labels} and
     * {@code values} match by position.
     */
    private void choice(final String key, String def, final String title, final String[] labels,
                        final String[] values) {
        String cur = prefs.s(key, def);
        int idx = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(cur)) idx = i;
        }
        final int current = idx;
        row(title, labels[idx], new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle(title)
                        .setSingleChoiceItems(labels, current, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                prefs.put(key, values[which]);
                                dialog.dismiss();
                                build();
                            }
                        }).setNegativeButton(android.R.string.cancel, null).show();
            }
        });
    }

    /** Like {@link #choice}, for whole-number settings. */
    private void intChoice(final String key, int def, final String title, final String[] labels,
                           final int[] values) {
        int cur = prefs.i(key, def);
        int idx = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == cur) idx = i;
        }
        final int current = idx;
        row(title, labels[idx], new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle(title)
                        .setSingleChoiceItems(labels, current, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                prefs.put(key, values[which]);
                                dialog.dismiss();
                                build();
                            }
                        }).setNegativeButton(android.R.string.cancel, null).show();
            }
        });
    }

    /**
     * Icon pack: none, built-in Arcticons, or any installed pack; with Arcticons, a switch for
     * drawing missing icons.
     */
    private void iconPackRow() {
        final Map<String, String> packs = IconPack.installed(this);
        String cur = prefs.s(Prefs.ICON_PACK, "");
        String label = cur.length() == 0 ? "None"
                : ArcticonsPack.ID.equals(cur) ? ArcticonsPack.LABEL
                : (packs.containsKey(cur) ? packs.get(cur) : "Not installed");
        row("Icon pack", label, new Runnable() {
            @Override
            public void run() {
                final ArrayList<String> values = new ArrayList<>();
                ArrayList<String> labels = new ArrayList<>();
                values.add("");
                labels.add("None");
                values.add(ArcticonsPack.ID);
                labels.add(ArcticonsPack.LABEL + " \u2014 line icons");
                for (Map.Entry<String, String> e : packs.entrySet()) {
                    values.add(e.getKey());
                    labels.add(e.getValue());
                }
                int current = Math.max(0, values.indexOf(prefs.s(Prefs.ICON_PACK, "")));
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Icon pack")
                        .setSingleChoiceItems(labels.toArray(new String[0]), current,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        prefs.put(Prefs.ICON_PACK, values.get(which));
                                        dialog.dismiss();
                                        build();
                                    }
                                })
                        .setNegativeButton(android.R.string.cancel, null).show();
            }
        });
        if (ArcticonsPack.ID.equals(cur)) {
            toggle(Prefs.ARC_GENERATE, true, "Draw missing icons",
                    "Apps Arcticons doesn\u2019t cover get a line icon traced from their own icon in the same "
                            + "style. When off they show their own icon in grey.");
        }
    }

    /** How weather gets here, shown by the weather status row. */
    static final String WEATHER_HELP = "Waterfall doesn't fetch the weather itself: it shows the weather your own "
            + "weather app shares, in the format the Gadgetbridge smartwatch app uses. Turn sharing on in "
            + "your weather app:\n\n"
            + "\u2022 Breezy Weather: Settings \u2192 External modules \u2192 Data sharing \u2192 "
            + "Send Gadgetbridge data, then tick Waterfall.\n\n"
            + "\u2022 Weather Master: Settings \u2192 Background updates. Turn on background updates, "
            + "then Send data to Gadgetbridge. It only sends from its background update, which runs at "
            + "the update interval and skips while Weather Master is open, so the first weather can take "
            + "until the next interval. It shows a notification each time that update runs.\n\n"
            + "\u2022 QuickWeather: Settings \u2192 Extensions \u2192 Gadgetbridge.\n\n"
            + "Any other app that can send weather to Gadgetbridge works too. The weather appears beside "
            + "the clock the next time your weather app updates; the line above shows when a message last "
            + "arrived. Waterfall keeps only the temperature, the "
            + "condition and the air quality; the place name and coordinates in the message are ignored.";

    /** Weather beside the clock: status and setup help, the switch, unit, air quality and app. */
    private void weatherRows() {
        Weather.Reading r = Weather.Reading.fromJson(prefs.s(Prefs.WEATHER, ""));
        Weather.Seen seen = Weather.Seen.fromJson(prefs.s(Prefs.WEATHER_SEEN, ""));
        long now = System.currentTimeMillis();
        String status;
        if (seen != null && !seen.ok && (r == null || r.at < seen.at)) {
            status = "A weather message arrived " + ago(seen.at, now) + appName(seen.from)
                    + " but couldn\u2019t be read \u2014 tap for help";
        } else if (r != null) {
            status = "Last update " + ago(r.at, now) + appName(r.from) + " \u2014 tap for help";
        } else {
            status = "Nothing received yet. Weather apps send it on their next background update "
                    + "\u2014 tap for how to turn it on";
        }
        row("Weather from your weather app", status, new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Weather")
                        .setMessage(WEATHER_HELP)
                        .setPositiveButton(android.R.string.ok, null).show();
            }
        });
        toggle(Prefs.SHOW_WEATHER, true, "Show weather", "The temperature and conditions, beside the clock");
        // Until a unit is picked, the row shows the region's.
        choice(Prefs.TEMP_UNIT, Weather.fahrenheit("") ? "f" : "c", "Temperature unit",
                new String[]{"Fahrenheit (\u00b0F)", "Celsius (\u00b0C)"}, new String[]{"f", "c"});
        toggle(Prefs.SHOW_AQI, false, "Air quality index",
                "Show the air quality next to the temperature when your weather app sends it");
        weatherAppRow();
    }

    /**
     * The Updates section: check by hand (shows the new version's notes, or says this is the
     * latest), and the switch for the popup on the home screen. See {@link Updates}.
     */
    private void updateRows() {
        long checked = prefs.sp.getLong(Prefs.UPDATE_CHECKED, 0);
        String status = checked == 0 ? "Asks GitHub for the newest release"
                : "Last checked " + ago(checked, System.currentTimeMillis());
        row("Check for updates", status, new Runnable() {
            @Override
            public void run() {
                Toast.makeText(SettingsActivity.this, "Checking\u2026", Toast.LENGTH_SHORT).show();
                Updates.check(app, new Updates.Result() {
                    @Override
                    public void done(Updates.Release latest, String error) {
                        // Gone, or replaced after a rotation: a dialog here would crash.
                        if (isFinishing() || isDestroyed()) return;
                        build(); // refreshes "Last checked"
                        String current = Updates.appVersion(app);
                        if (latest != null && Updates.newer(latest.version, current)) {
                            Updates.show(SettingsActivity.this, latest, false);
                        } else {
                            String message = error != null ? error
                                    : "You have the latest version (" + current + ").";
                            new AlertDialog.Builder(SettingsActivity.this).setTitle("Updates")
                                    .setMessage(message)
                                    .setPositiveButton(android.R.string.ok, null).show();
                        }
                    }
                });
            }
        });
        toggle(Prefs.UPDATE_POPUP, true, "Update popup",
                "Check once a day and show what's new when an update is out. When off, Waterfall only "
                        + "checks when you tap Check for updates.");
    }

    /** "5 minutes ago", for status lines. */
    private static String ago(long t, long now) {
        return android.text.format.DateUtils.getRelativeTimeSpanString(t, now,
                android.text.format.DateUtils.MINUTE_IN_MILLIS).toString().toLowerCase(java.util.Locale.getDefault());
    }

    /** " from Breezy Weather" when the sending app is known and installed, else "". */
    private String appName(String pkg) {
        AppEntry e = pkg.length() == 0 ? null : app.apps.findByPackage(pkg);
        return e == null ? "" : " from " + e.label;
    }

    /**
     * Which app tapping the weather opens when the sending app is unknown. Known weather apps are
     * listed first.
     */
    private void weatherAppRow() {
        AppEntry cur = app.apps.find(prefs.s(Prefs.WEATHER_APP, ""));
        row("Weather app", "Tapping the weather opens the app it comes from. "
                + (cur != null ? "When that isn\u2019t known: " + cur.label
                : "When that isn\u2019t known, the weather app you have installed"), new Runnable() {
            @Override
            public void run() {
                final ArrayList<AppEntry> choices = new ArrayList<>();
                for (String pkg : Weather.KNOWN_APPS) {
                    AppEntry e = app.apps.findByPackage(pkg);
                    if (e != null && !choices.contains(e)) choices.add(e);
                }
                int likely = choices.size();
                for (AppEntry e : app.apps.visible()) if (!choices.contains(e)) choices.add(e);
                String[] labels = new String[choices.size() + 1];
                labels[0] = "Automatic";
                int checked = 0;
                String key = prefs.s(Prefs.WEATHER_APP, "");
                for (int i = 0; i < choices.size(); i++) {
                    labels[i + 1] = choices.get(i).label + (i < likely ? "  \u00b7 weather app" : "");
                    if (choices.get(i).key.equals(key)) checked = i + 1;
                }
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Weather app")
                        .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                prefs.put(Prefs.WEATHER_APP, which == 0 ? "" : choices.get(which - 1).key);
                                d.dismiss();
                                build();
                            }
                        }).setNegativeButton(android.R.string.cancel, null).show();
            }
        });
    }

    /** Which app the clock and alarm open. Likely clock apps are listed first. */
    private void clockAppRow() {
        AppEntry cur = app.apps.find(prefs.s(Prefs.CLOCK_APP, ""));
        row("Clock app", cur != null ? cur.label + " \u2014 opened by tapping the clock or alarm"
                : "Automatic \u2014 asks the first time if several clock apps are installed", new Runnable() {
            @Override
            public void run() {
                final ArrayList<AppEntry> choices = new ArrayList<>();
                for (String pkg : HeaderWidget.clockPackages(SettingsActivity.this)) {
                    AppEntry e = app.apps.findByPackage(pkg);
                    if (e != null && !choices.contains(e)) choices.add(e);
                }
                int likely = choices.size();
                for (AppEntry e : app.apps.visible()) if (!choices.contains(e)) choices.add(e);
                String[] labels = new String[choices.size() + 1];
                labels[0] = "Automatic";
                int checked = 0;
                String key = prefs.s(Prefs.CLOCK_APP, "");
                for (int i = 0; i < choices.size(); i++) {
                    labels[i + 1] = choices.get(i).label + (i < likely ? "  \u00b7 clock app" : "");
                    if (choices.get(i).key.equals(key)) checked = i + 1;
                }
                new AlertDialog.Builder(SettingsActivity.this).setTitle("Clock app")
                        .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                prefs.put(Prefs.CLOCK_APP, which == 0 ? "" : choices.get(which - 1).key);
                                d.dismiss();
                                build();
                            }
                        }).setNegativeButton(android.R.string.cancel, null).show();
            }
        });
    }

    /** A checklist of every app for choosing which are hidden. */
    private void pickHidden() {
        final List<AppEntry> all = app.apps.all();
        if (all.isEmpty()) {
            Ui.toast(this, "Apps are still loading");
            return;
        }
        String[] labels = new String[all.size()];
        final boolean[] checked = new boolean[all.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = all.get(i).label;
            checked[i] = prefs.hidden.contains(all.get(i).key);
        }
        new AlertDialog.Builder(this).setTitle("Hidden apps")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.hidden.clear();
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) prefs.hidden.add(all.get(i).key);
                        }
                        prefs.saveHidden();
                        build();
                    }
                }).show();
    }

    // ---- automatic backups ---------------------------------------------------------------------------

    /** Writes a backup to the chosen folder now, even if nothing changed. */
    private void backupNow() {
        Ui.toast(this, "Backing up\u2026");
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                final String err = AutoBackup.run(SettingsActivity.this, prefs, true);
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        Ui.toast(SettingsActivity.this, err == null ? "Backup saved" : err);
                        if (!isFinishing()) build();
                    }
                });
            }
        });
    }

    /** Lists the backups in the chosen folder, newest first. */
    private void restoreFromFolder() {
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                final List<AutoBackup.Entry> list = AutoBackup.list(SettingsActivity.this, AutoBackup.folder(prefs));
                app.main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (list.isEmpty()) {
                            Ui.toast(SettingsActivity.this, "No Waterfall backups in that folder yet");
                            return;
                        }
                        String[] names = new String[list.size()];
                        for (int i = 0; i < names.length; i++) {
                            names[i] = AutoBackup.prettyName(list.get(i).name) + (i == 0 ? "  (newest)" : "");
                        }
                        new AlertDialog.Builder(SettingsActivity.this).setTitle("Restore which backup?")
                                .setItems(names, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        confirmRestore(list.get(which));
                                    }
                                }).setNegativeButton(android.R.string.cancel, null).show();
                    }
                });
            }
        });
    }

    /** Asks before replacing the current settings with a backup. */
    private void confirmRestore(final AutoBackup.Entry e) {
        new AlertDialog.Builder(this).setTitle("Restore " + AutoBackup.prettyName(e.name) + "?")
                .setMessage("Your current favorites, folders, hidden apps and settings will be replaced. "
                        + "Widgets and the backup folder are kept.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Restore", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            prefs.importJson(AutoBackup.read(SettingsActivity.this, e.uri));
                            app.usage.load();
                            app.icons.clear();
                            app.apps.reload();
                            AutoBackup.schedule(SettingsActivity.this, prefs);
                            Ui.toast(SettingsActivity.this, "Settings restored");
                        } catch (Throwable t) {
                            Ui.toast(SettingsActivity.this, "That backup couldn\u2019t be read");
                        }
                        build();
                    }
                }).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        AutoBackup.schedule(this, prefs); // pick up any change to the backup frequency
    }

    // ---- results ---------------------------------------------------------------------------------

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQ_CALENDAR) {
            boolean ok = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!ok) {
                prefs.put(Prefs.SHOW_EVENT, false);
                Ui.toast(this, "Calendar permission is needed to show your next event");
            }
            build();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        // Picking a backup folder while automatic backups are off also turns them on (daily) and
        // makes a first backup straight away, so the person sees at once that it works.
        if (requestCode == REQ_BACKUP_DIR) {
            if (!AutoBackup.setFolder(this, prefs, uri)) {
                Ui.toast(this, "Waterfall couldn\u2019t get lasting access to that folder");
                return;
            }
            if ("off".equals(prefs.s(Prefs.BACKUP_FREQ, "off"))) prefs.put(Prefs.BACKUP_FREQ, "daily");
            AutoBackup.schedule(this, prefs);
            build();
            backupNow();
            return;
        }
        if (requestCode == REQ_EXPORT) {
            OutputStream out = null;
            try {
                out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new IllegalStateException();
                out.write(prefs.exportJson().getBytes("UTF-8"));
                Ui.toast(this, "Backup saved");
            } catch (Throwable t) {
                Ui.toast(this, "Couldn’t save the backup");
            } finally {
                try {
                    if (out != null) out.close();
                } catch (Throwable ignored) {
                }
            }
        } else if (requestCode == REQ_IMPORT) {
            InputStream in = null;
            try {
                in = getContentResolver().openInputStream(uri);
                if (in == null) throw new IllegalStateException();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 4 * 1024 * 1024) throw new IllegalStateException("too large");
                }
                // After a restore, everything derived from settings is refreshed: usage counts,
                // every saved icon (the icon setup may have changed) and the app list (renames and
                // hidden apps). Any failure, including a file that isn't a backup at all, ends in
                // the same "isn't a Waterfall backup" message.
                prefs.importJson(new String(bos.toByteArray(), "UTF-8"));
                app.usage.load();
                app.icons.clear();
                app.apps.reload();
                Ui.toast(this, "Settings restored");
            } catch (Throwable t) {
                Ui.toast(this, "That file isn’t a Waterfall backup");
            } finally {
                try {
                    if (in != null) in.close();
                } catch (Throwable ignored) {
                }
            }
            build();
        }
    }
}
