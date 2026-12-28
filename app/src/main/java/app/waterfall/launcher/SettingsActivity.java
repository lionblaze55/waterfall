/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Waterfall's settings: what is on the screen, one method per section. How a row looks and works is
 * in {@link SettingsList}.
 *
 * <p>To add a setting: a key in {@link Prefs}, then a toggle(), choice() or intChoice() line in the
 * right section here, then read it where it applies (see "Rebuild or refresh" on the wiki's Architecture page).
 */
public class SettingsActivity extends SettingsList {
    private static final int REQ_EXPORT = 21, REQ_IMPORT = 22, REQ_CALENDAR = 23, REQ_BACKUP_DIR = 24;

    @Override
    void addSections() {
        setupSection();
        lookSection();
        homeScreenSection();
        searchSection();
        gesturesSection();
        appsSection();
        backupSection();
        resetSection();
        updatesSection();
        aboutSection();
        creditsSection();
    }

    // ---- sections, top to bottom ---------------------------------------------------------------

    /** Making Waterfall the home screen, and notification access. */
    private void setupSection() {
        section("Setup");
        boolean isDefault = FirstRun.isDefaultHome(this);
        row("Home screen", isDefault ? "Waterfall is your home screen" : "Tap to make Waterfall your home screen",
                () -> FirstRun.requestDefaultHome(this));
        row("Notification access", NotifService.isEnabled(this)
                        ? "On — previews and media controls can appear on the home screen"
                        : "Off — needed for notification previews and media controls. Nothing leaves your phone.",
                () -> FirstRun.openNotificationAccess(this));
    }

    /** Colours, text, icons and layout. */
    private void lookSection() {
        section("Look");
        switchRow("Show app icons", prefs.b(Prefs.HIDE_ICONS, false)
                        ? "Off \u2014 text only. Icons are not even loaded, which saves memory."
                        : "On", !prefs.b(Prefs.HIDE_ICONS, false), on -> {
                    prefs.put(Prefs.HIDE_ICONS, !on);
                    build();
                });
        switchRow("Animation-free mode", "No animations, ripples, shadows or alphabet wave, and a smaller "
                        + "icon cache. Best for older or low-end phones."
                        + (app.liteByDefault() ? " On by default on this phone." : ""),
                app.lite(), on -> prefs.put(Prefs.LITE, on));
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
        row("Wallpaper", "Choose a wallpaper", () -> open(
                Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"),
                "No wallpaper picker found"));
    }

    /** The blocks above the favorites: clock, weather, date, battery, alarm, event and media controls. */
    private void homeScreenSection() {
        section("Home screen");
        toggle(Prefs.SHOW_CLOCK, true, "Clock", null);
        clockAppRow();
        weatherRows();
        toggle(Prefs.SHOW_DATE, true, "Date", null);
        toggle(Prefs.SHOW_BATTERY, true, "Battery level", null);
        toggle(Prefs.SHOW_ALARM, true, "Next alarm", null);
        boolean calendarOk = checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
        switchRow("Next calendar event", "Reads your calendar on this device only",
                prefs.b(Prefs.SHOW_EVENT, false) && calendarOk, on -> {
                    prefs.put(Prefs.SHOW_EVENT, on);
                    if (on && !calendarOk) {
                        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQ_CALENDAR);
                    }
                });
        toggle(Prefs.NOTIF_PREVIEW, true, "Notification previews",
                "Show the latest notification under a favorite. When off, only a dot is shown.");
        toggle(Prefs.MEDIA, true, "Media controls",
                "While something plays, show the track with play, skip, like and save on the home screen");
        row("Reset home layout", "Put the clock, date, glance row, media controls and widgets back in "
                + "their default order. Long-press any of them on the home screen to move it.",
                this::confirmResetLayout);
    }

    /** Search engine, quick answers and how results behave. */
    private void searchSection() {
        section("Search");
        choice(Prefs.SEARCH_ENGINE, "system", "Web search", SearchExtras.engineLabels(), SearchExtras.engineIds());
        row("Search shortcuts", "Start a search with a dot to pick the engine. Tap to see the list.", () ->
                message("Search shortcuts", SearchExtras.dotHelp()
                        + "\n\nExample: \u201c.w waterfall\u201d searches Wikipedia."));
        toggle(Prefs.SEARCH_CALC, true, "Quick answers",
                "Calculator (12*3, 80+15%) and timers (5m, 1h 30m)");
        toggle(Prefs.SEARCH_SETTINGS, true, "Settings pages", "Find Wi-Fi, Bluetooth, Display and more by name");
        toggle(Prefs.SEARCH_USAGE, true, "Rank by usage",
                "Apps you open often and recently come first. Kept on this phone only.");
        row("Clear usage history", null, () -> {
            app.usage.clear();
            Ui.toast(this, "Usage history cleared");
        });
        toggle(Prefs.SEARCH_HIDDEN, false, "Find hidden apps in search",
                "Hidden apps stay out of the list but can still be found by typing");
        toggle(Prefs.SCROLL_HIDES_KEYBOARD, true, "Hide keyboard when scrolling",
                "Scrolling the search results puts the keyboard away; tap the search box to bring it back");
        toggle(Prefs.AUTO_LAUNCH, false, "Open single search result",
                "Launch an app as soon as it is the only match");
    }

    /** What swipes and taps do, the alphabet strip and vibration. */
    private void gesturesSection() {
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
                    () -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            "Couldn\u2019t open accessibility settings"));
        }
        toggle(Prefs.ALPHABET, true, "Alphabet strip", "Slide along the screen edge to jump through your apps");
        toggle(Prefs.HAPTICS, true, "Vibration feedback", null);
    }

    /** Hidden apps. */
    private void appsSection() {
        section("Apps");
        row("Hidden apps", (prefs.hidden.isEmpty() ? "None" : prefs.hidden.size() + " hidden")
                + ". Hidden apps leave the app list; favorites you hide stay on the home screen.",
                this::pickHidden);
    }

    /** Automatic backups to a folder, and saving or loading a single file. */
    private void backupSection() {
        section("Backup");
        Uri backupDir = AutoBackup.folder(prefs);
        row("Backup folder", backupDir == null ? "Not set \u2014 tap to choose a folder"
                : AutoBackup.folderLabel(backupDir), this::pickBackupFolder);
        if (backupDir != null) {
            choice(Prefs.BACKUP_FREQ, "off", "Automatic backups", AutoBackup.FREQ_LABELS, AutoBackup.FREQ_IDS);
            intChoice(Prefs.BACKUP_KEEP, 5, "Backups to keep",
                    new String[]{"Last 3", "Last 5", "Last 10", "Last 30", "All"}, new int[]{3, 5, 10, 30, 0});
            String err = prefs.s(Prefs.BACKUP_ERROR, "");
            long last = prefs.l(Prefs.BACKUP_LAST, 0);
            String status = err.length() > 0 ? err : (last == 0 ? "No backup yet"
                    : "Last backup " + DateUtils.getRelativeTimeSpanString(last,
                    System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
            row("Back up now", status, this::backupNow);
            row("Restore from backup folder", "Pick one of the saved backups", this::restoreFromFolder);
        }
        row("Export settings", "Save favorites, folders and settings to a file", this::pickExportFile);
        row("Import settings", "Restore from a Waterfall backup file", this::pickImportFile);
    }

    /** Back to the defaults, and starting Waterfall again. */
    private void resetSection() {
        section("Reset");
        row("Reset settings", "Return every option on this screen to its default. Your favorites, folders, "
                + "hidden and renamed apps, widgets and backups are kept.", this::confirmResetSettings);
        row("Restart Waterfall", "Stop and start Waterfall again, for when something seems stuck. Nothing "
                + "is lost.", app::restart);
    }

    /** Checking by hand, and the switch for the popup on the home screen (see {@link Updates}). */
    private void updatesSection() {
        section("Updates");
        long checked = prefs.sp.getLong(Prefs.UPDATE_CHECKED, 0);
        String status = checked == 0 ? "Asks GitHub for the newest release"
                : "Last checked " + ago(checked, System.currentTimeMillis());
        row("Check for updates", status, () -> {
            Toast.makeText(this, "Checking\u2026", Toast.LENGTH_SHORT).show();
            Updates.check(app, (latest, error) -> {
                // Gone, or replaced after a rotation: a dialog here would crash.
                if (isFinishing() || isDestroyed()) return;
                build(); // refreshes "Last checked"
                String current = Updates.appVersion(app);
                if (latest != null && Updates.newer(latest.version, current)) {
                    Updates.show(this, latest, false);
                } else {
                    message("Updates", error != null ? error
                            : "You have the latest version (" + current + ").");
                }
            });
        });
        toggle(Prefs.UPDATE_POPUP, true, "Update popup",
                "Check once a day and show what's new when an update is out. When off, Waterfall only "
                        + "checks when you tap Check for updates.");
    }

    /** The version and licence. */
    private void aboutSection() {
        section("About");
        row("Waterfall " + Updates.appVersion(app), "Free software under the GNU GPL version 3. No ads and no tracking. "
                + "The internet is only used for updates.", null);
    }

    /** The projects Waterfall builds on. */
    private void creditsSection() {
        section("Credits");
        link("KISS Launcher", "Search, calculator and icon pack code. GPLv3+, Neamar and contributors.",
                "https://github.com/Neamar/KISS");
        link("Fokus Launcher", "Private Space, screen lock, gestures and search shortcuts. GPLv3, "
                + "Paul Scheduikat and contributors.", "https://github.com/luantak/fokuslauncher");
        link("Arcticons", "The built-in line icons. CC BY-SA 4.0, Arcticons-Team and contributors.",
                "https://github.com/Arcticons-Team/Arcticons");
    }

    // ---- longer rows ------------------------------------------------------------------------------

    /**
     * Icon pack: none, built-in Arcticons, or any installed pack; with Arcticons, a switch for
     * drawing missing icons.
     */
    private void iconPackRow() {
        Map<String, String> packs = IconPack.installed(this);
        String cur = prefs.s(Prefs.ICON_PACK, "");
        String label = cur.length() == 0 ? "None"
                : ArcticonsPack.ID.equals(cur) ? ArcticonsPack.LABEL
                : (packs.containsKey(cur) ? packs.get(cur) : "Not installed");
        row("Icon pack", label, () -> {
            ArrayList<String> values = new ArrayList<>();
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
            new AlertDialog.Builder(this).setTitle("Icon pack")
                    .setSingleChoiceItems(labels.toArray(new String[0]), current,
                            (dialog, which) -> {
                                prefs.put(Prefs.ICON_PACK, values.get(which));
                                dialog.dismiss();
                                build();
                            })
                    .setNegativeButton(android.R.string.cancel, null).show();
        });
        if (ArcticonsPack.ID.equals(cur)) {
            toggle(Prefs.ARC_GENERATE, true, "Draw missing icons",
                    "Apps Arcticons doesn\u2019t cover get a line icon traced from their own icon in the same "
                            + "style. When off they show their own icon in grey.");
        }
    }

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
        row("Weather from your weather app", status, () -> message("Weather", WEATHER_HELP));
        toggle(Prefs.SHOW_WEATHER, true, "Show weather", "The temperature and conditions, beside the clock");
        // Until a unit is picked, the row shows the region's.
        choice(Prefs.TEMP_UNIT, Weather.fahrenheit("") ? "f" : "c", "Temperature unit",
                new String[]{"Fahrenheit (\u00b0F)", "Celsius (\u00b0C)"}, new String[]{"f", "c"});
        toggle(Prefs.SHOW_AQI, false, "Air quality index",
                "Show the air quality next to the temperature when your weather app sends it");
        weatherAppRow();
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

    /** "5 minutes ago", for status lines. */
    private static String ago(long t, long now) {
        return DateUtils.getRelativeTimeSpanString(t, now,
                DateUtils.MINUTE_IN_MILLIS).toString().toLowerCase(Locale.getDefault());
    }

    /** " from Breezy Weather" when the sending app is known and installed, else "". */
    private String appName(String pkg) {
        AppEntry e = pkg.length() == 0 ? null : app.apps.findByPackage(pkg);
        return e == null ? "" : " from " + e.label;
    }

    /** The app the weather opens when Android doesn't say which app sent it. */
    private void weatherAppRow() {
        AppEntry cur = app.apps.find(prefs.s(Prefs.WEATHER_APP, ""));
        row("Weather app", "Tapping the weather opens the app it comes from. "
                + (cur != null ? "When that isn\u2019t known: " + cur.label
                : "When that isn\u2019t known, the weather app you have installed"),
                () -> pickApp("Weather app", Prefs.WEATHER_APP, Arrays.asList(Weather.KNOWN_APPS), "weather app"));
    }

    /** Which app the clock and alarm open. */
    private void clockAppRow() {
        AppEntry cur = app.apps.find(prefs.s(Prefs.CLOCK_APP, ""));
        row("Clock app", cur != null ? cur.label + " \u2014 opened by tapping the clock or alarm"
                : "Automatic \u2014 asks the first time if several clock apps are installed",
                () -> pickApp("Clock app", Prefs.CLOCK_APP, HeaderWidget.clockPackages(this), "clock app"));
    }

    /**
     * Lets the person pick an app for a setting, or "Automatic". The {@code likely} packages come
     * first, marked with {@code note}.
     */
    private void pickApp(String title, String key, Iterable<String> likely, String note) {
        ArrayList<AppEntry> choices = new ArrayList<>();
        for (String pkg : likely) {
            AppEntry e = app.apps.findByPackage(pkg);
            if (e != null && !choices.contains(e)) choices.add(e);
        }
        int marked = choices.size();
        for (AppEntry e : app.apps.visible()) if (!choices.contains(e)) choices.add(e);
        String[] labels = new String[choices.size() + 1];
        labels[0] = "Automatic";
        int checked = 0;
        String current = prefs.s(key, "");
        for (int i = 0; i < choices.size(); i++) {
            labels[i + 1] = choices.get(i).label + (i < marked ? "  \u00b7 " + note : "");
            if (choices.get(i).key.equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    prefs.put(key, which == 0 ? "" : choices.get(which - 1).key);
                    d.dismiss();
                    build();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    /** A checklist of every app for choosing which are hidden. */
    private void pickHidden() {
        List<AppEntry> all = app.apps.all();
        if (all.isEmpty()) {
            Ui.toast(this, "Apps are still loading");
            return;
        }
        String[] labels = new String[all.size()];
        boolean[] checked = new boolean[all.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = all.get(i).label;
            checked[i] = prefs.hidden.contains(all.get(i).key);
        }
        new AlertDialog.Builder(this).setTitle("Hidden apps")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    checked[which] = isChecked;
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    prefs.hidden.clear();
                    for (int i = 0; i < checked.length; i++) {
                        if (checked[i]) prefs.hidden.add(all.get(i).key);
                    }
                    prefs.saveHidden();
                    build();
                }).show();
    }

    // ---- resetting ----------------------------------------------------------------------------------

    /** Asks, then puts the home screen blocks back in their usual order. */
    private void confirmResetLayout() {
        new AlertDialog.Builder(this).setTitle("Reset home layout?")
                .setMessage("The built-in blocks go back to the top in their usual order, followed by "
                        + "your widgets in the order you added them. Nothing is removed.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Reset", (d, which) -> {
                    prefs.resetLayout();
                    Ui.toast(this, "Home layout reset");
                }).show();
    }

    /** Asks, then returns every option on this screen to its default. */
    private void confirmResetSettings() {
        new AlertDialog.Builder(this).setTitle("Reset all settings?")
                .setMessage("Look, home screen, search and gesture options and the home layout go back to "
                        + "their defaults.\n\nKept: favorites and folders, hidden and renamed apps, "
                        + "widgets, usage history, and your backup folder and schedule.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Reset", (d, which) -> {
                    prefs.resetSettings();
                    app.icons.clear();
                    app.apps.reload();
                    Ui.toast(this, "Settings reset");
                    build();
                }).show();
    }

    // ---- file and folder pickers (the answers arrive in onActivityResult) ----------------------------

    /** Chooses the folder for backups, with access that lasts across restarts. */
    private void pickBackupFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        openForResult(i, REQ_BACKUP_DIR, "No folder picker found");
    }

    /** Chooses where to save the exported settings. */
    private void pickExportFile() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "waterfall-backup.json");
        openForResult(i, REQ_EXPORT, "No file picker found");
    }

    /** Chooses the settings file to import. */
    private void pickImportFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        openForResult(i, REQ_IMPORT, "No file picker found");
    }

    // ---- automatic backups ---------------------------------------------------------------------------

    /** Writes a backup to the chosen folder now, even if nothing changed. */
    private void backupNow() {
        Ui.toast(this, "Backing up\u2026");
        app.io.execute(() -> {
            String err = AutoBackup.run(this, prefs, true);
            app.main.post(() -> {
                Ui.toast(this, err == null ? "Backup saved" : err);
                if (!isFinishing()) build();
            });
        });
    }

    /** Lists the backups in the chosen folder, newest first. */
    private void restoreFromFolder() {
        app.io.execute(() -> {
            List<AutoBackup.Entry> list = AutoBackup.list(this, AutoBackup.folder(prefs));
            app.main.post(() -> {
                if (isFinishing()) return;
                if (list.isEmpty()) {
                    Ui.toast(this, "No Waterfall backups in that folder yet");
                    return;
                }
                String[] names = new String[list.size()];
                for (int i = 0; i < names.length; i++) {
                    names[i] = AutoBackup.prettyName(list.get(i).name) + (i == 0 ? "  (newest)" : "");
                }
                new AlertDialog.Builder(this).setTitle("Restore which backup?")
                        .setItems(names, (dialog, which) -> {
                            confirmRestore(list.get(which));
                        }).setNegativeButton(android.R.string.cancel, null).show();
            });
        });
    }

    /** Asks before replacing the current settings with a backup. */
    private void confirmRestore(AutoBackup.Entry e) {
        new AlertDialog.Builder(this).setTitle("Restore " + AutoBackup.prettyName(e.name) + "?")
                .setMessage("Your current favorites, folders, hidden apps and settings will be replaced. "
                        + "Widgets and the backup folder are kept.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Restore", (dialog, which) -> {
                    try {
                        prefs.importJson(AutoBackup.read(this, e.uri));
                        app.usage.load();
                        app.icons.clear();
                        app.apps.reload();
                        AutoBackup.schedule(this, prefs);
                        Ui.toast(this, "Settings restored");
                    } catch (Throwable t) {
                        Ui.toast(this, "That backup couldn\u2019t be read");
                    }
                    build();
                }).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        AutoBackup.schedule(this, prefs); // pick up any change to the backup frequency
    }

    // ---- results ---------------------------------------------------------------------------------

    /** The answer to the calendar permission: without it, the event switch goes back to off. */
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

    /** A file or folder was picked. */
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
            exportTo(uri);
        } else if (requestCode == REQ_IMPORT) {
            importFrom(uri);
            build();
        }
    }

    /** Writes every setting to the file the person chose. */
    private void exportTo(Uri uri) {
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
    }

    /**
     * Restores settings from a backup file. Any failure, including a file that isn't a backup at
     * all, ends in the same message.
     */
    private void importFrom(Uri uri) {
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
            // hidden apps).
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
    }
}
