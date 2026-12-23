/*
 * Waterfall Launcher
 *
 * Adapted from Fokus Launcher (https://github.com/luantak/fokuslauncher), Copyright (C) Paul
 * Scheduikat and Fokus contributors, GPL-3.0-only: the temperature unit rule from
 * data/util/TemperatureUnitHelper.kt, the icon groups from data/repository/WeatherRepository.kt
 * and ui/components/WeatherMaterialSymbol.kt, and the label format from WeatherWidget.kt.
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.waterfall.launcher;

import android.content.Intent;
import android.content.res.Resources;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Current weather, received from the person's own weather app rather than fetched: Waterfall only
 * goes online to check for updates. Weather apps such as Breezy Weather, Weather Master and
 * QuickWeather share their data with Gadgetbridge (a smartwatch app, also without internet) through a standard
 * broadcast, and send it to every app that listens for it. {@link WeatherReceiver} listens, and
 * this class reads the message, keeps the little it needs and formats it.
 *
 * The look and rules follow Fokus Launcher's weather: an icon and the temperature, the unit from
 * the phone's region unless set, an optional air quality number, and the same nine icons (Material
 * Symbols). Fokus fetches from Open-Meteo itself; here the weather app does that part.
 *
 * Only the temperature, condition, air quality and arrival time are kept. The message also holds
 * the place name and coordinates; those are never stored.
 */
final class Weather {
    /** The broadcast Gadgetbridge defined for weather apps. */
    static final String ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER";

    /**
     * Readings older than this show as "--°" instead. Weather apps update at most every 6 hours
     * (Weather Master's longest setting), and Android may delay background work, so twice that.
     */
    static final long STALE_MS = 12L * 3600L * 1000L;

    /**
     * Weather apps that send the broadcast. When the sender doesn't identify itself, a tap opens
     * the one of these that is installed, and asks only if there are several.
     */
    static final String[] KNOWN_APPS = {
            "org.breezyweather", "org.breezyweather.debug",
            "com.pranshulgg.weather_master_app", "com.pranshulgg.weather_master",
            "com.ominous.quickweather",
    };

    /** Regions that use Fahrenheit for weather (CLDR, as Android's own LocalePreferences). */
    private static final String[] FAHRENHEIT_REGIONS = {"BS", "BZ", "KY", "PR", "PW", "US"};

    /** One reading, as stored. */
    static final class Reading {
        /** Temperature in kelvin, as the message carries it. */
        final int kelvin;
        /** OpenWeatherMap condition code (800 clear, 500 rain...), 0 if unknown. */
        final int code;
        /** Air quality index from the weather app, -1 if it sent none. */
        final int aqi;
        /** The weather app's description ("Partly cloudy"), for screen readers. May be "". */
        final String text;
        /** When Waterfall received it. */
        final long at;
        /**
         * The package of the weather app that sent it, so a tap can open that app; "" when Android
         * doesn't say (see {@link WeatherReceiver}).
         */
        final String from;

        Reading(int kelvin, int code, int aqi, String text, long at, String from) {
            this.kelvin = kelvin;
            this.code = code;
            this.aqi = aqi;
            this.text = text;
            this.at = at;
            this.from = from == null ? "" : from;
        }

        /** This reading, marked as sent by {@code pkg}. */
        Reading from(String pkg) {
            return new Reading(kelvin, code, aqi, text, at, pkg);
        }

        /** The stored form, in {@link Prefs#WEATHER}. */
        String toJson() {
            try {
                JSONObject o = new JSONObject().put("k", kelvin).put("c", code).put("r", at);
                if (aqi >= 0) o.put("q", aqi);
                if (text.length() > 0) o.put("x", text);
                if (from.length() > 0) o.put("p", from);
                return o.toString();
            } catch (Exception e) {
                return "";
            }
        }

        static Reading fromJson(String s) {
            if (s == null || s.length() == 0) return null;
            try {
                JSONObject o = new JSONObject(s);
                return new Reading(o.getInt("k"), o.optInt("c", 0), o.optInt("q", -1), o.optString("x", ""),
                        o.getLong("r"), o.optString("p", ""));
            } catch (Exception e) {
                return null;
            }
        }

        boolean fresh(long now) {
            return now - at < STALE_MS && at <= now + 60000L;
        }
    }

    /**
     * The last weather message that arrived, whether or not it could be read, so settings can
     * tell "nothing has arrived" apart from "something arrived but was unreadable".
     */
    static final class Seen {
        final long at;
        final boolean ok;
        /** The sender's package, when Android reported it; otherwise "". */
        final String from;

        Seen(long at, boolean ok, String from) {
            this.at = at;
            this.ok = ok;
            this.from = from == null ? "" : from;
        }

        String toJson() {
            try {
                JSONObject o = new JSONObject().put("t", at).put("ok", ok);
                if (from.length() > 0) o.put("p", from);
                return o.toString();
            } catch (Exception e) {
                return "";
            }
        }

        static Seen fromJson(String s) {
            if (s == null || s.length() == 0) return null;
            try {
                JSONObject o = new JSONObject(s);
                return new Seen(o.getLong("t"), o.optBoolean("ok", false), o.optString("p", ""));
            } catch (Exception e) {
                return null;
            }
        }
    }

    private Weather() {
    }

    // ---- reading the broadcast ----------------------------------------------------------------------

    /**
     * The primary location's weather from a broadcast, or null if it holds nothing usable. Reads
     * "WeatherJson" (one location, the original format) or else the first entry of "WeatherGz"
     * (gzipped array, the newer format). Breezy sends both; Weather Master the first.
     */
    static Reading parse(Intent intent, long now) {
        if (intent == null || !ACTION.equals(intent.getAction())) return null;
        try {
            return parse(intent.getStringExtra("WeatherJson"), intent.getByteArrayExtra("WeatherGz"), now);
        } catch (Throwable ignored) {
            return null; // e.g. a broken parcel from a misbehaving sender
        }
    }

    /** {@link #parse(Intent, long)} on the two extras, separately so it can be tested. */
    static Reading parse(String json, byte[] gz, long now) {
        // A malformed or hostile message is simply ignored, and the last good reading stays. Each
        // format is tried on its own, so a broken WeatherJson still lets WeatherGz through.
        try {
            if (json != null && json.length() > 0 && json.length() < 2000000) {
                Reading r = fromSpec(new JSONObject(json), now);
                if (r != null) return r;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (gz != null && gz.length > 0 && gz.length < 1000000) {
                // Gadgetbridge specifies an array of locations; some apps send a single object.
                String text = gunzip(gz).trim();
                if (text.startsWith("{")) return fromSpec(new JSONObject(text), now);
                JSONArray all = new JSONArray(text);
                if (all.length() > 0) return fromSpec(all.getJSONObject(0), now);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * Reads Gadgetbridge's WeatherSpec: currentTemp in kelvin, currentConditionCode in
     * OpenWeatherMap's scheme, currentCondition as text, airQuality.aqi when the app sends it.
     */
    static Reading fromSpec(JSONObject spec, long now) throws org.json.JSONException {
        if (!spec.has("currentTemp") || spec.isNull("currentTemp")) return null;
        int k = (int) Math.round(spec.getDouble("currentTemp"));
        if (k < 170 || k > 340) return null; // -103 °C to 67 °C: anything else is a broken message
        int code = spec.optInt("currentConditionCode", 0);
        if (code < 0 || code > 999) code = 0;
        int aqi = -1;
        JSONObject air = spec.optJSONObject("airQuality");
        if (air != null && air.has("aqi") && !air.isNull("aqi")) {
            aqi = air.optInt("aqi", -1);
            if (aqi > 999) aqi = -1;
        }
        String text = spec.optString("currentCondition", "");
        if (text == null || "null".equals(text)) text = "";
        text = text.trim();
        if (text.length() > 60) text = text.substring(0, 60);
        return new Reading(k, code, aqi, text, now, "");
    }

    private static String gunzip(byte[] gz) throws Exception {
        InputStream in = new GZIPInputStream(new ByteArrayInputStream(gz));
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                // Several locations with hourly forecasts are a few hundred KB at most.
                if (out.size() > 8000000) throw new IllegalStateException("too large");
            }
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    // ---- showing it -----------------------------------------------------------------------------------

    /**
     * Whether to show °F. "f" and "c" are the person's choice; until they choose (any other value)
     * it follows the phone, as Fokus does: an explicit temperature unit in the language settings
     * (the "mu" locale extension) first, then the region.
     */
    static boolean fahrenheit(String unit) {
        if ("f".equals(unit)) return true;
        if ("c".equals(unit)) return false;
        @SuppressWarnings("deprecation")
        Locale system = Resources.getSystem().getConfiguration().locale;
        return fahrenheit(unit, Locale.getDefault(), system);
    }

    /** The rule behind {@link #fahrenheit(String)}, given the app's and the system's locale. */
    static boolean fahrenheit(String unit, Locale format, Locale system) {
        if ("f".equals(unit)) return true;
        if ("c".equals(unit)) return false;
        for (Locale l : new Locale[]{format, system}) {
            String mu = l == null ? null : l.getUnicodeLocaleType("mu");
            if (mu != null && mu.length() > 0) return mu.startsWith("fahrenhe");
        }
        String region = (system != null ? system : format).getCountry();
        for (String r : FAHRENHEIT_REGIONS) if (r.equalsIgnoreCase(region)) return true;
        return false;
    }

    /** Whole degrees in the chosen unit. */
    static int degrees(int kelvin, boolean fahrenheit) {
        double c = kelvin - 273.15;
        return (int) Math.round(fahrenheit ? c * 9.0 / 5.0 + 32.0 : c);
    }

    /**
     * "7°C", or "7°C · 42" with air quality, or "--°C" when there's no fresh reading, matching
     * Fokus.
     */
    static String label(Reading r, boolean fahrenheit, boolean withAqi, long now) {
        String unit = fahrenheit ? "°F" : "°C";
        if (r == null || !r.fresh(now)) return "--" + unit;
        String s = degrees(r.kelvin, fahrenheit) + unit;
        if (withAqi && r.aqi >= 0) s += " · " + r.aqi;
        return s;
    }

    /**
     * The icon for an OpenWeatherMap code, using Fokus's groups: thunderstorm, drizzle (light
     * rain), rain, snow, fog, clear, partly cloudy, and cloud for overcast and anything else.
     */
    static int icon(int code) {
        if (code >= 200 && code < 300) return R.drawable.ic_weather_thunderstorm;
        if (code >= 300 && code < 400) return R.drawable.ic_weather_rainy_light;
        if (code >= 500 && code < 600) return R.drawable.ic_weather_rainy;
        if (code >= 600 && code < 700) return R.drawable.ic_weather_snowy;
        if (code >= 700 && code < 780) return R.drawable.ic_weather_foggy;
        if (code == 800) return R.drawable.ic_weather_sunny;
        if (code == 801 || code == 802) return R.drawable.ic_weather_partly_cloudy_day;
        return R.drawable.ic_weather_cloud;
    }
}
