/*
 * Waterfall Launcher
 *
 * Search providers adapted from KISS Launcher (https://github.com/Neamar/KISS):
 * dataprovider/simpleprovider/{Calculator,Timer,Phone,Search,Settings}Provider and the default
 * search engine list, Copyright (C) Neamar and KISS contributors, GPL-3.0-or-later.
 *
 * The ". query" / ".x query" shortcut grammar is translated from Fokus Launcher's
 * utils/DotSearchSyntax.kt (https://github.com/luantak/fokuslauncher),
 * Copyright (C) Paul Scheduikat and Fokus contributors, GPL-3.0-only.
 *
 * This file is therefore distributed under the GNU GPL version 3 only.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.util.Patterns;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Non-app search results: answers, actions, settings pages and web searches. */
final class SearchExtras {
    private SearchExtras() {}

    /** One result row. Exactly one of intent or copy is set. */
    static final class Item {
        int glyph;
        String title;
        String sub;
        Intent intent;
        String copy;
        String toast;
    }

    // ---- search engines ---------------------------------------------------------------------------
    // Each engine: {id stored in settings, name shown, URL template, dot-shortcut letter}. In the
    // template %s is the encoded query and %l the phone's language code. An empty template means
    // Android's own web search (whatever the default browser does). geo: and market: links open any
    // maps or app-store app. The first entry must stay "system": it is the fallback for unknown
    // ids.
    static final String[][] ENGINES = {
            {"system", "Default web search", "", ""},
            {"duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "d"},
            {"startpage", "Startpage", "https://www.startpage.com/do/search?q=%s", "s"},
            {"brave", "Brave Search", "https://search.brave.com/search?q=%s", "r"},
            {"ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s", "e"},
            {"google", "Google", "https://www.google.com/search?q=%s", "g"},
            {"bing", "Bing", "https://www.bing.com/search?q=%s", "b"},
            {"wikipedia", "Wikipedia", "https://%l.wikipedia.org/wiki/Special:Search?search=%s", "w"},
            {"youtube", "YouTube", "https://www.youtube.com/results?search_query=%s", "y"},
            {"maps", "Maps", "geo:0,0?q=%s", "m"},
            {"fdroid", "F-Droid", "https://search.f-droid.org/?q=%s", "f"},
            {"store", "App store", "market://search?q=%s", "a"},
    };

    /** Search engine names for the settings list. */
    static String[] engineLabels() {
        String[] out = new String[ENGINES.length];
        for (int i = 0; i < out.length; i++) out[i] = ENGINES[i][1];
        return out;
    }

    static String[] engineIds() {
        String[] out = new String[ENGINES.length];
        for (int i = 0; i < out.length; i++) out[i] = ENGINES[i][0];
        return out;
    }

    /** The engine with this id, or the system web search if unknown. */
    private static String[] engine(String id) {
        for (String[] e : ENGINES) {
            if (e[0].equals(id)) return e;
        }
        return ENGINES[0];
    }

    /** The engine for a dot shortcut letter (".w" is Wikipedia), or null. */
    private static String[] engineByAlias(char c) {
        for (String[] e : ENGINES) {
            if (e[3].length() == 1 && e[3].charAt(0) == c) return e;
        }
        return null;
    }

    /**
     * A "Search ... for ..." result that opens the engine in the browser (or any maps or store app
     * for geo: and market: links).
     */
    static Item web(String[] engine, String query) {
        Item it = new Item();
        it.glyph = Glyph.SEARCH;
        // Shown as "Search the web for “x”" for the default engine, "Search Wikipedia for “x”"
        // otherwise.
        it.title = "Search " + ("system".equals(engine[0]) ? "the web" : engine[1]) + " for “" + query + "”";
        if (engine[2].length() == 0) {
            it.intent = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query);
        } else {
            String url = engine[2].replace("%l", Locale.getDefault().getLanguage())
                    .replace("%s", Uri.encode(query));
            it.intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        }
        return it;
    }

    /** Lists the dot shortcuts, for the settings screen. */
    static String dotHelp() {
        StringBuilder b = new StringBuilder("“. text” searches with your default engine.");
        for (String[] e : ENGINES) {
            if (e[3].length() == 1) b.append("\n.").append(e[3]).append("  ").append(e[1]);
        }
        return b.toString();
    }

    // ---- dot syntax (from Fokus) -------------------------------------------------------------------

    // ".w cats": a dot, one engine letter, then optionally a space and the search. ". cats": a dot,
    // a space and the search, for the default engine.
    private static final Pattern DOT_ALIAS = Pattern.compile("^\\.([a-z])(?:\\s+(.*))?$");
    private static final Pattern DOT_DEFAULT = Pattern.compile("^\\.\\s+(.+)$");

    /**
     * Handles queries that start with '.'. Returns null when the query is not dot syntax,
     * otherwise the (possibly empty) results to show instead of apps.
     */
    static List<Item> dot(String trimmed, Prefs prefs) {
        if (!trimmed.startsWith(".")) return null;
        ArrayList<Item> out = new ArrayList<>();
        Matcher m = DOT_ALIAS.matcher(trimmed);
        if (m.matches()) {
            String[] e = engineByAlias(m.group(1).charAt(0));
            String text = m.group(2) == null ? "" : m.group(2).trim();
            // Unknown letter: show nothing rather than falling back to app results, so the list
            // doesn't flicker while the person is still typing the shortcut.
            if (e == null) return out;
            if (text.length() == 0) {
                Item hint = new Item();
                hint.glyph = Glyph.SEARCH;
                hint.title = e[1];
                hint.sub = "Type a space and your search";
                out.add(hint);
            } else {
                out.add(web(e, text));
            }
            return out;
        }
        m = DOT_DEFAULT.matcher(trimmed);
        if (m.matches() && m.group(1).trim().length() > 0) {
            out.add(web(engine(prefs.s(Prefs.SEARCH_ENGINE, "system")), m.group(1).trim()));
            return out;
        }
        // A lone "." is the start of a shortcut: show nothing yet. Anything else starting with "."
        // (".5*2") isn't dot syntax.
        if (trimmed.equals(".")) return out;
        return null;
    }

    // ---- quick answers (shown above apps) ----------------------------------------------------------

    /**
     * Quick answers shown above apps: calculator result, timer, call this number, open this
     * address.
     */
    static List<Item> top(Context c, String q, Prefs prefs) {
        ArrayList<Item> out = new ArrayList<>();
        String t = q.trim();
        if (t.length() == 0) return out;

        // Order matters: the calculator first, then a timer, a phone number and a web address. Only the
        // calculator and the timer are behind the "Quick answers" switch (SEARCH_CALC); phone numbers
        // and web addresses always show.
        BigDecimal value = prefs.b(Prefs.SEARCH_CALC, true) ? Calculator.compute(t) : null;
        if (value != null) {
            Item it = new Item();
            it.glyph = Glyph.EQUALS;
            String formatted = Calculator.format(value);
            it.title = "= " + formatted;
            it.sub = t.replaceAll("\\s+", "") + "  ·  tap to copy";
            it.copy = formatted;
            it.toast = "Copied " + formatted;
            out.add(it);
        }

        int secs = Calculator.timerSeconds(t);
        if (secs > 0 && prefs.b(Prefs.SEARCH_CALC, true)) {
            Item it = new Item();
            it.glyph = Glyph.TIMER;
            it.title = "Start a " + Calculator.formatDuration(secs) + " timer";
            it.intent = new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
            it.toast = "Timer set for " + Calculator.formatDuration(secs);
            out.add(it);
        }

        // "12*3" both computes and looks like a phone number (digits and *). If it computed and
        // contains an operator, it is a sum, so don't also offer to call it.
        boolean looksLikeMath = value != null && t.replaceAll("^\\+", "").matches(".*[*+/x^%×÷].*");
        if (!looksLikeMath && Calculator.isPhoneNumber(t) && hasTelephony(c)) {
            Item it = new Item();
            it.glyph = Glyph.PHONE;
            it.title = "Call " + t;
            it.intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(t)));
            out.add(it);
        }

        // Web address: no spaces, a dot that is neither first nor last ("f-droid.org" but not "v.",
        // ".com"), and Android's own URL pattern. Addresses without a scheme get https://.
        if (t.indexOf(' ') < 0 && t.indexOf('.') > 0 && !t.endsWith(".") && Patterns.WEB_URL.matcher(t).matches()) {
            String url = t.contains("://") ? t : "https://" + t;
            Item it = new Item();
            it.glyph = Glyph.LINK;
            it.title = "Open " + t;
            it.intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            out.add(it);
        }
        return out;
    }

    // ---- settings pages (shown below apps) --------------------------------------------------------

    /** name, intent action, extra words people search for. */
    private static final String[][] SETTINGS = {
            {"Wi-Fi", Settings.ACTION_WIFI_SETTINGS, "wifi wlan internet network"},
            {"Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, "bt headphones pair"},
            {"Mobile network", Settings.ACTION_WIRELESS_SETTINGS, "data cellular sim network internet"},
            {"Airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, "flight"},
            // No public intent action opens the tethering page; it is reached by class name in
            // settingsIntents().
            {"Hotspot & tethering", "", "tether hotspot"},
            {"Display", Settings.ACTION_DISPLAY_SETTINGS, "brightness screen dark theme"},
            {"Sound", Settings.ACTION_SOUND_SETTINGS, "volume ringtone vibrate"},
            {"Battery", Intent.ACTION_POWER_USAGE_SUMMARY, "power"},
            {"Battery saver", Settings.ACTION_BATTERY_SAVER_SETTINGS, "power saving"},
            {"Apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, "applications installed"},
            {"Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "space disk memory"},
            {"Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps"},
            {"Security", Settings.ACTION_SECURITY_SETTINGS, "lock screen fingerprint password"},
            {"Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, "a11y"},
            {"Language & input", Settings.ACTION_LOCALE_SETTINGS, "keyboard locale"},
            {"Date & time", Settings.ACTION_DATE_SETTINGS, "clock timezone"},
            {"VPN", "android.settings.VPN_SETTINGS", ""},
            {"NFC", Settings.ACTION_NFC_SETTINGS, "tap pay"},
            {"Cast", Settings.ACTION_CAST_SETTINGS, "screen mirror chromecast"},
            {"Roaming", Settings.ACTION_DATA_ROAMING_SETTINGS, "data abroad"},
            {"About phone", Settings.ACTION_DEVICE_INFO_SETTINGS, "device info version"},
            {"Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "dev adb usb debugging"},
    };

    // ---- system lookups, done once ----------------------------------------------------------------
    // Asking Android whether a settings screen exists, or whether the phone can make calls, is a
    // call into another process. Doing it on every keystroke made typing stutter on slow phones.

    private static volatile Boolean telephony;
    private static volatile Intent[] settingsIntents;

    private static boolean hasTelephony(Context c) {
        Boolean t = telephony;
        if (t == null) {
            t = c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
            telephony = t;
        }
        return t;
    }

    /** Resolves which settings screens exist on this phone. Safe to call from a background thread. */
    static void warmUp(Context c) {
        hasTelephony(c);
        settingsIntents(c);
    }

    private static Intent[] settingsIntents(Context c) {
        Intent[] cached = settingsIntents;
        if (cached != null) return cached;
        PackageManager pm = c.getPackageManager();
        Intent[] out = new Intent[SETTINGS.length];
        for (int i = 0; i < SETTINGS.length; i++) {
            Intent in = SETTINGS[i][1].length() == 0
                    ? new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
                    : new Intent(SETTINGS[i][1]);
            try {
                out[i] = in.resolveActivity(pm) != null ? in : null;
            } catch (Throwable t) {
                out[i] = null;
            }
        }
        settingsIntents = out;
        return out;
    }

    /**
     * System settings pages matching the query (at least 2 letters): a close fuzzy match on the
     * name, or a keyword starting with it. At most four. Typing "sett", "setti"... matches every
     * page, but the four-row limit still applies, so only the first four in {@link #SETTINGS} show.
     */
    static List<Item> settings(Context c, String q, Prefs prefs) {
        ArrayList<Item> out = new ArrayList<>();
        if (!prefs.b(Prefs.SEARCH_SETTINGS, true)) return out;
        String pat = FuzzyScore.foldQuery(q);
        if (pat.length() < 2) return out;
        // A page matches on a strong fuzzy match of its name (score of at least 100 means a fairly
        // clean match) or when one of its keywords starts with the query, so "gps" finds Location.
        boolean all = pat.length() >= 4 && "settings".startsWith(pat);
        FuzzyScore fs = new FuzzyScore(pat);
        Intent[] available = settingsIntents(c);
        for (int si = 0; si < SETTINGS.length; si++) {
            String[] s = SETTINGS[si];
            if (available[si] == null) continue;
            boolean hit = all;
            if (!hit) hit = fs.match(FuzzyScore.fold(s[0])) && fs.score >= 100;
            if (!hit) {
                for (String w : s[2].split(" ")) {
                    if (w.length() > 0 && w.startsWith(pat)) {
                        hit = true;
                        break;
                    }
                }
            }
            if (!hit) continue;
            Intent i = available[si];
            Item it = new Item();
            it.glyph = Glyph.GEAR;
            it.title = s[0];
            it.sub = "Settings";
            it.intent = i;
            out.add(it);
            if (out.size() >= 4) break;
        }
        return out;
    }

    // ---- running a result --------------------------------------------------------------------------

    /** Carries out a quick result: opens the page, dials, starts the timer or copies the answer. */
    static void run(Context c, Item it) {
        if (it.copy != null) {
            try {
                ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Waterfall", it.copy));
                if (it.toast != null) Ui.toast(c, it.toast);
            } catch (Throwable t) {
                Ui.toast(c, "Couldn’t copy");
            }
            return;
        }
        if (it.intent == null) return;
        try {
            c.startActivity(new Intent(it.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (it.toast != null) Ui.toast(c, it.toast);
        } catch (Throwable t) {
            Ui.toast(c, "No app can open that");
        }
    }
}
