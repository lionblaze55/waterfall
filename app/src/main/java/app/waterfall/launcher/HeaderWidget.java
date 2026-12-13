/*
 * Waterfall Launcher
 *
 * The weather chip beside the clock follows Fokus Launcher's ui/components/WeatherWidget.kt and
 * the clock row in ui/home/HomeScreen.kt (https://github.com/luantak/fokuslauncher), Copyright (C)
 * Paul Scheduikat and Fokus contributors, GPL-3.0-only.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.Manifest;
import android.app.AlarmManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Date;
import java.util.Locale;

/**
 * The built-in home screen blocks: the clock (with the weather beside it), the date and battery
 * row, the "at a glance" row (next alarm, next event) and the now-playing controls. Each is a separate view so the home
 * screen can place them in any order among the user's widgets. Their on/off switches are in
 * Waterfall settings.
 *
 * Type follows the shared scale in {@link Look}: one big clock, and one style for everything else
 * in the header, as Fokus and Niagara do.
 */
final class HeaderWidget {
    /** Taps that need the home screen (it can ask which clock app to use). */
    interface Host {
        /** Opens the user's clock app, asking which one first if that isn't settled yet. */
        void openClock();

        /** Opens the user's weather app, asking which one first if that isn't settled yet. */
        void openWeather();
    }

    static final String CLOCK = "clock", DATE = "date", GLANCE = "glance", MEDIA = "media";
    static final String[] BUILT_INS = {CLOCK, DATE, GLANCE, MEDIA};

    private final Context ctx;
    private final Look look;
    private final Prefs prefs;
    private final Host host;

    final TextClock clock;
    /** The clock block: the clock on its side and the weather on the other, as in Fokus. */
    final LinearLayout clockRow;
    final LinearLayout dateRow, glanceRow;
    final MediaView media;
    private final TextClock date;
    private final TextView dateDivider, battery, alarm, glanceDivider, event;
    private final LinearLayout weather;
    private final ImageView weatherIcon;
    private final TextView weatherText;
    private int weatherIconRes;

    private String eventLine;
    private long eventId = -1, eventBegin, lastEventQuery;

    HeaderWidget(Context c, Look look, Prefs prefs, Host host) {
        this.ctx = c;
        this.host = host;
        this.look = look;
        this.prefs = prefs;
        int g = look.mirrored ? Gravity.RIGHT : Gravity.LEFT;

        clock = new TextClock(c);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("H:mm");
        look.style(clock, Look.CLOCK_SP, look.text, true);
        clock.setLetterSpacing(-0.02f);
        clock.setIncludeFontPadding(false);
        clock.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), 0); // lines up with the padded items below
        clock.setGravity(g);
        clock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HeaderWidget.this.host.openClock();
            }
        });
        tappable(clock);

        // The weather chip, copied from Fokus Launcher: a condition icon 1.22 times the text height,
        // 4 dp of space, then the temperature in semi-bold at the header size. It sits on the side
        // opposite the clock, with its icon starting a little below the top of the clock's digits.
        weatherText = new TextView(c);
        look.style(weatherText, Look.HEADER_SP, look.text, true);
        weatherText.setTypeface(look.faceSemibold);
        weatherText.setSingleLine(true);
        weatherText.setIncludeFontPadding(false);
        weatherIcon = new ImageView(c);
        int iconPx = Math.round(weatherText.getTextSize() * 1.22f);
        weather = new LinearLayout(c);
        weather.setOrientation(LinearLayout.HORIZONTAL);
        weather.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(c, 6);
        weather.setPadding(pad, Ui.dp(c, 4), pad, Ui.dp(c, 4));
        weather.addView(weatherIcon, new LinearLayout.LayoutParams(iconPx, iconPx));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(Ui.dp(c, 4));
        weather.addView(weatherText, tlp);
        weather.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                HeaderWidget.this.host.openWeather();
            }
        });
        tappable(weather);

        clockRow = new LinearLayout(c);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        // END keeps the weather on its side when the clock is switched off; RTL puts the clock on
        // the right in the left-handed layout, like the other rows.
        clockRow.setGravity(Gravity.END | Gravity.TOP);
        if (look.mirrored) clockRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        clockRow.addView(clock, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Math.max(0, digitTop(clock) + Ui.dp(c, 6) - Ui.dp(c, 4));
        clockRow.addView(weather, wlp);

        dateRow = row(g);
        date = new TextClock(c);
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd");
        date.setFormat12Hour(pattern);
        date.setFormat24Hour(pattern);
        item(date);
        date.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCalendar(-1, System.currentTimeMillis());
            }
        });
        dateDivider = divider();
        battery = item(new TextView(c));
        battery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                start(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY), "Couldn’t open battery settings");
            }
        });
        dateRow.addView(date);
        dateRow.addView(dateDivider);
        dateRow.addView(battery);

        glanceRow = row(g);
        alarm = item(new TextView(c));
        alarm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openAlarm();
            }
        });
        glanceDivider = divider();
        event = item(new TextView(c));
        event.setSingleLine(true);
        event.setEllipsize(TextUtils.TruncateAt.END);
        event.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (eventId >= 0) openCalendar(eventId, eventBegin);
            }
        });
        glanceRow.addView(alarm);
        glanceRow.addView(glanceDivider);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        glanceRow.addView(event, elp);

        media = new MediaView(c, look);
    }

    /** A horizontal row of header items; right-to-left in the left-handed layout. */
    private LinearLayout row(int g) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(g | Gravity.CENTER_VERTICAL);
        if (look.mirrored) r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return r;
    }

    /** Every header item shares one style: the header size in the medium weight. */
    private <T extends TextView> T item(T t) {
        look.style(t, Look.HEADER_SP, look.text, true);
        int h = Ui.dp(ctx, 6);
        t.setPadding(h, Ui.dp(ctx, 4), h, Ui.dp(ctx, 4));
        tappable(t);
        return t;
    }

    /** A soft highlight while pressed, so it's clear the tap landed. */
    private void tappable(View v) {
        v.setBackground(Ui.pressable(Ui.withAlpha(look.text, 0.18f), Ui.dpf(ctx, 12)));
    }

    /**
     * How far below the clock view's top edge its digits start, in pixels. The clock has no font
     * padding, so its top is the font's ascent line; the digits start a cap height above the
     * baseline.
     */
    private static int digitTop(TextView clock) {
        Paint p = clock.getPaint();
        Rect r = new Rect();
        p.getTextBounds("0", 0, 1, r);
        return Math.round(-p.getFontMetrics().ascent + r.top);
    }

    /** The faint "|" between items on the same row, as Fokus Launcher draws it. */
    private TextView divider() {
        TextView d = new TextView(ctx);
        look.style(d, Look.HEADER_SP, Ui.withAlpha(look.text, 0.45f), false);
        d.setText("|");
        int p = Ui.dp(ctx, 10);
        d.setPadding(p, 0, p, 0);
        return d;
    }

    /** The view for a built-in block id, or null. */
    View view(String id) {
        if (CLOCK.equals(id)) return clockRow;
        if (DATE.equals(id)) return dateRow;
        if (GLANCE.equals(id)) return glanceRow;
        if (MEDIA.equals(id)) return media;
        return null;
    }

    /** The name of a built-in block, for its long-press menu. */
    static String label(String id) {
        if (CLOCK.equals(id)) return "Clock and weather";
        if (DATE.equals(id)) return "Date and battery";
        if (GLANCE.equals(id)) return "Next alarm and event";
        if (MEDIA.equals(id)) return "Media controls";
        return "Widget";
    }

    /** Whether the block shows anything right now (switched on and has content). */
    boolean visible(String id) {
        View v = view(id);
        return v != null && v.getVisibility() == View.VISIBLE;
    }

    /**
     * Recomputes weather, battery, alarm and event. Cheap enough for every minute and battery
     * change.
     */
    void refresh() {
        boolean showClock = prefs.b(Prefs.SHOW_CLOCK, true);
        clock.setVisibility(showClock ? View.VISIBLE : View.GONE);
        boolean showWeather = renderWeather();
        clockRow.setVisibility(showClock || showWeather ? View.VISIBLE : View.GONE);
        boolean showDate = prefs.b(Prefs.SHOW_DATE, true), showBattery = prefs.b(Prefs.SHOW_BATTERY, true);
        date.setVisibility(showDate ? View.VISIBLE : View.GONE);
        battery.setVisibility(showBattery ? View.VISIBLE : View.GONE);
        // The "|" divider only shows when there is something on both sides of it; the whole row
        // disappears when both halves are off. The glance row below works the same way.
        dateDivider.setVisibility(showDate && showBattery ? View.VISIBLE : View.GONE);
        dateRow.setVisibility(showDate || showBattery ? View.VISIBLE : View.GONE);
        if (showBattery) battery.setText(batteryText());
        renderGlance();

        final boolean wantEvent = prefs.b(Prefs.SHOW_EVENT, false)
                && ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
        if (!wantEvent) {
            eventLine = null;
            eventId = -1;
            renderGlance();
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs - lastEventQuery < 30000L) return; // calendar queries are slow; 30 s is fresh enough
        lastEventQuery = nowMs;
        WaterfallApp.self.io.execute(new Runnable() {
            @Override
            public void run() {
                final Object[] found = queryEvent();
                WaterfallApp.self.main.post(new Runnable() {
                    @Override
                    public void run() {
                        eventLine = (String) found[0];
                        eventId = (Long) found[1];
                        eventBegin = (Long) found[2];
                        renderGlance();
                    }
                });
            }
        });
    }

    /**
     * Fills the weather chip and returns whether it shows. Like Fokus, which hides it until location
     * is allowed, it stays hidden until a weather app has sent weather at least once; after that a
     * reading that has gone stale shows as "--°".
     */
    private boolean renderWeather() {
        Weather.Reading r = Weather.Reading.fromJson(prefs.s(Prefs.WEATHER, ""));
        boolean show = r != null && prefs.b(Prefs.SHOW_WEATHER, true);
        weather.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return false;
        long now = System.currentTimeMillis();
        boolean fresh = r.fresh(now);
        String label = Weather.label(r, Weather.fahrenheit(prefs.s(Prefs.TEMP_UNIT, "")),
                prefs.b(Prefs.SHOW_AQI, false), now);
        weatherText.setText(label);
        int res = fresh ? Weather.icon(r.code) : R.drawable.ic_weather_cloud;
        if (res != weatherIconRes) {
            Drawable d = ctx.getDrawable(res);
            if (d != null) {
                d = d.mutate();
                d.setTint(look.text);
            }
            weatherIcon.setImageDrawable(d);
            weatherIconRes = res;
        }
        weather.setContentDescription("Weather: " + (fresh && r.text.length() > 0 ? r.text + ", " : "")
                + (fresh ? label : "not updated recently"));
        return true;
    }

    /**
     * "56%", "56% charging" or "100% full", read from the sticky battery broadcast (no receiver
     * needed).
     */
    private String batteryText() {
        try {
            Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level >= 0 && scale > 0) {
                    String s = Math.round(level * 100f / scale) + "%";
                    if (status == BatteryManager.BATTERY_STATUS_CHARGING) s += " charging";
                    else if (status == BatteryManager.BATTERY_STATUS_FULL) s += " full";
                    return s;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /**
     * Fills the alarm and event items and hides the row when both are empty. Alarms more than a
     * week away are left out.
     */
    private void renderGlance() {
        String alarmText = null;
        if (prefs.b(Prefs.SHOW_ALARM, true)) {
            try {
                AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
                // The next alarm set in any clock app (Android tracks it centrally, no permission
                // needed). Alarms more than a week away aren't worth the space.
                AlarmManager.AlarmClockInfo next = am.getNextAlarmClock();
                long now = System.currentTimeMillis();
                if (next != null && next.getTriggerTime() > now
                        && next.getTriggerTime() - now < 7L * 24L * 3600L * 1000L) {
                    alarmText = "Alarm " + formatWhen(ctx, next.getTriggerTime(), now);
                }
            } catch (Throwable ignored) {
            }
        }
        alarm.setText(alarmText == null ? "" : alarmText);
        alarm.setVisibility(alarmText == null ? View.GONE : View.VISIBLE);
        event.setText(eventLine == null ? "" : eventLine);
        event.setVisibility(eventLine == null ? View.GONE : View.VISIBLE);
        glanceDivider.setVisibility(alarmText != null && eventLine != null ? View.VISIBLE : View.GONE);
        glanceRow.setVisibility(alarmText != null || eventLine != null ? View.VISIBLE : View.GONE);
    }

    /**
     * The next timed (not all-day) calendar event in the next 36 hours: {title line, event id,
     * start time}. Background thread.
     */
    private Object[] queryEvent() {
        String line = null;
        long id = -1, begin = 0;
        Cursor cur = null;
        try {
            long now = System.currentTimeMillis();
            // Instances, not Events: the Instances table expands repeating events into each
            // occurrence, so a weekly meeting shows up on the right day. The window is now to now +
            // 36 hours.
            Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(b, now);
            ContentUris.appendId(b, now + 36L * 3600L * 1000L);
            cur = ctx.getContentResolver().query(b.build(),
                    new String[]{CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_ID,
                            CalendarContract.Instances.END},
                    null, null, CalendarContract.Instances.BEGIN + " ASC");
            while (cur != null && cur.moveToNext()) {
                // Skip all-day events (birthdays, holidays) and anything already over. An event
                // that has started but not yet ended still counts, so a meeting in progress stays
                // visible until it ends.
                if (cur.getInt(2) != 0) continue;
                if (cur.getLong(4) <= now) continue;
                String title = cur.getString(0);
                begin = cur.getLong(1);
                id = cur.getLong(3);
                if (title == null || title.trim().length() == 0) title = "Event";
                line = title.trim() + " " + formatWhen(ctx, begin, now);
                break;
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return new Object[]{line, Long.valueOf(line == null ? -1 : id), Long.valueOf(begin)};
    }

    /**
     * "7:30" for times in the next 20 hours, "Tue 7:30" further out, in the phone's 12 or 24 hour
     * style.
     */
    private static String formatWhen(Context c, long when, long now) {
        String time = DateFormat.getTimeFormat(c).format(new Date(when));
        if (when - now > 20L * 3600L * 1000L) return DateFormat.format("EEE", when) + " " + time;
        return time;
    }

    // ---- taps ---------------------------------------------------------------------------------

    /** Starts an activity, or shows {@code failure} as a toast if no app can handle it. */
    private void start(Intent i, String failure) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            Ui.toast(ctx, failure);
        }
    }

    /** Opens the chosen clock app if there is one; otherwise the alarm in the app that set it. */
    private void openAlarm() {
        if (prefs.s(Prefs.CLOCK_APP, "").length() > 0) {
            host.openClock();
            return;
        }
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            AlarmManager.AlarmClockInfo next = am.getNextAlarmClock();
            if (next != null && next.getShowIntent() != null) {
                next.getShowIntent().send();
                return;
            }
        } catch (Throwable ignored) {
        }
        host.openClock();
    }

    private static final String[] CLOCK_PACKAGES = {
            "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock",
            "com.oneplus.deskclock", "com.coloros.alarmclock", "com.oplus.alarmclock", "com.miui.clock",
            "com.huawei.deskclock", "com.motorola.blur.alarmclock", "com.lge.clock", "com.sonyericsson.organizer",
            "org.fossify.clock", "com.simplemobiletools.clock",
    };

    /**
     * Installed apps that look like clock apps: whatever handles "show alarms", "set an alarm" or
     * "set a timer", plus well-known clock packages. Several can be installed at once.
     */
    static java.util.List<String> clockPackages(Context c) {
        PackageManager pm = c.getPackageManager();
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        String[] actions = {AlarmClock.ACTION_SHOW_ALARMS, AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SET_TIMER};
        for (String a : actions) {
            try {
                for (ResolveInfo ri : pm.queryIntentActivities(new Intent(a), 0)) {
                    if (ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)) {
                        out.add(ri.activityInfo.packageName);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        for (String p : CLOCK_PACKAGES) {
            try {
                if (pm.getLaunchIntentForPackage(p) != null) out.add(p);
            } catch (Throwable ignored) {
            }
        }
        out.remove(c.getPackageName());
        return new java.util.ArrayList<>(out);
    }

    /**
     * Opens an event ({@code id} >= 0) or the calendar at a time, falling back to any calendar app.
     */
    private void openCalendar(long id, long when) {
        try {
            Intent i;
            if (id >= 0) {
                i = new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id));
                i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, when);
            } else {
                Uri.Builder b = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
                ContentUris.appendId(b, when);
                i = new Intent(Intent.ACTION_VIEW, b.build());
            }
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            try {
                ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable t2) {
                Ui.toast(ctx, "No calendar app found");
            }
        }
    }
}
