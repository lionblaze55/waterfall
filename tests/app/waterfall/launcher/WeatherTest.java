/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.io.ByteArrayOutputStream;
import java.util.Locale;
import java.util.zip.GZIPOutputStream;

/**
 * Desktop-JVM checks for reading weather from weather apps, with messages shaped like the ones
 * Weather Master, Breezy Weather and QuickWeather send, and for the units, labels and icons.
 * Run with tests/run.sh.
 */
public class WeatherTest {
    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + ": " + got + (ok ? "" : "   (want " + want + ")"));
    }

    static byte[] gzip(String s) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        GZIPOutputStream z = new GZIPOutputStream(b);
        z.write(s.getBytes("UTF-8"));
        z.close();
        return b.toByteArray();
    }

    static String summary(Weather.Reading r) {
        return r == null ? "null" : r.kelvin + "/" + r.code + "/" + r.aqi + "/" + r.text;
    }

    public static void main(String[] a) throws Exception {
        long now = 1_765_000_000_000L;

        // Weather Master: WeatherJson only, integer kelvin, no air quality.
        String master = "{\"timestamp\":1765000000,\"location\":\"Home\",\"currentTemp\":280,"
                + "\"todayMinTemp\":275,\"todayMaxTemp\":284,\"currentCondition\":\"Partly cloudy\","
                + "\"currentConditionCode\":802,\"currentHumidity\":80,\"forecasts\":[],\"hourly\":[]}";
        check("weather master", summary(Weather.parse(master, null, now)), "280/802/-1/Partly cloudy");

        // Breezy Weather: both formats; air quality inside airQuality; latitude etc. ignored.
        String breezy = "{\"timestamp\":1765000000,\"location\":\"Somewhere\",\"currentTemp\":268,"
                + "\"currentConditionCode\":601,\"currentCondition\":\"Snow\",\"latitude\":52.5,"
                + "\"longitude\":13.4,\"isCurrentLocation\":1,\"airQuality\":{\"aqi\":42,\"pm25\":9.5}}";
        check("breezy json", summary(Weather.parse(breezy, gzip("[" + breezy + "]"), now)), "268/601/42/Snow");
        check("breezy gz only", summary(Weather.parse(null, gzip("[" + breezy + ",{\"currentTemp\":300}]"), now)),
                "268/601/42/Snow");
        check("broken json falls back to gz", summary(Weather.parse("{oops", gzip("[" + breezy + "]"), now)),
                "268/601/42/Snow");

        // QuickWeather: gz may hold a single object; fractional kelvin rounds.
        String quick = "{\"currentTemp\":293.6,\"currentConditionCode\":500,\"currentCondition\":\"light rain\"}";
        check("quickweather gz object", summary(Weather.parse(null, gzip(quick), now)), "294/500/-1/light rain");

        // Bad or hostile messages are ignored.
        check("no temperature", summary(Weather.parse("{\"currentConditionCode\":800}", null, now)), "null");
        check("absurd temperature", summary(Weather.parse("{\"currentTemp\":20}", null, now)), "null");
        check("not json", summary(Weather.parse("hello", "nope".getBytes("UTF-8"), now)), "null");
        check("empty", summary(Weather.parse(null, null, now)), "null");
        check("bad code becomes 0", summary(Weather.parse("{\"currentTemp\":280,\"currentConditionCode\":-5}",
                null, now)), "280/0/-1/");
        check("null condition text", summary(Weather.parse("{\"currentTemp\":280,\"currentCondition\":null}",
                null, now)), "280/0/-1/");

        // Stored form round-trips, without the place.
        Weather.Reading r = Weather.parse(breezy, null, now);
        String stored = r.toJson();
        check("stored has no place", stored.contains("Somewhere") || stored.contains("52.5"), false);
        check("round trip", summary(Weather.Reading.fromJson(stored)), "268/601/42/Snow");
        check("bad stored", Weather.Reading.fromJson("{x"), null);
        Weather.Reading sent = Weather.Reading.fromJson(r.from("org.breezyweather").toJson());
        check("sender round trip", sent.from + "/" + summary(sent), "org.breezyweather/268/601/42/Snow");
        check("no sender", Weather.Reading.fromJson(stored).from, "");
        Weather.Seen seen = Weather.Seen.fromJson(new Weather.Seen(now, false, "x.y").toJson());
        check("seen round trip", seen.at + "/" + seen.ok + "/" + seen.from, now + "/false/x.y");
        check("bad seen", Weather.Seen.fromJson("nope"), null);

        // Units: forced, by explicit locale extension, by region.
        check("forced f", Weather.fahrenheit("f", Locale.UK, Locale.UK), true);
        check("forced c", Weather.fahrenheit("c", Locale.US, Locale.US), false);
        check("auto us", Weather.fahrenheit("auto", Locale.US, Locale.US), true);
        check("unset us", Weather.fahrenheit("", Locale.US, Locale.US), true);
        check("unset france", Weather.fahrenheit("", Locale.FRANCE, Locale.FRANCE), false);
        check("auto uk", Weather.fahrenheit("auto", Locale.UK, Locale.UK), false);
        check("auto bahamas", Weather.fahrenheit("auto", new Locale("en", "BS"), new Locale("en", "BS")), true);
        Locale usCelsius = Locale.forLanguageTag("en-US-u-mu-celsius");
        check("us with celsius extension", Weather.fahrenheit("auto", usCelsius, Locale.US), false);
        Locale deFahrenheit = Locale.forLanguageTag("de-DE-u-mu-fahrenhe");
        check("germany with fahrenheit extension", Weather.fahrenheit("auto", deFahrenheit, Locale.GERMANY), true);

        // Labels, as Fokus shows them.
        check("celsius", Weather.label(r, false, false, now), "-5°C");
        check("fahrenheit", Weather.label(r, true, false, now), "23°F");
        check("with aqi", Weather.label(r, false, true, now), "-5°C · 42");
        Weather.Reading noAqi = Weather.parse(master, null, now);
        check("aqi missing", Weather.label(noAqi, false, true, now), "7°C");
        check("stale", Weather.label(r, false, false, now + Weather.STALE_MS + 1), "--°C");
        check("future time is stale", Weather.label(r, true, false, now - 3600000L), "--°F");
        check("none", Weather.label(null, false, false, now), "--°C");
        check("freezing point", Weather.degrees(273, false) + "/" + Weather.degrees(273, true), "0/32");

        // Icons follow Fokus's groups.
        int[][] codes = {{211, R.drawable.ic_weather_thunderstorm}, {301, R.drawable.ic_weather_rainy_light},
                {500, R.drawable.ic_weather_rainy}, {522, R.drawable.ic_weather_rainy},
                {601, R.drawable.ic_weather_snowy}, {741, R.drawable.ic_weather_foggy},
                {800, R.drawable.ic_weather_sunny}, {802, R.drawable.ic_weather_partly_cloudy_day},
                {804, R.drawable.ic_weather_cloud}, {0, R.drawable.ic_weather_cloud},
                {781, R.drawable.ic_weather_cloud}};
        int wrong = 0;
        for (int[] c : codes) if (Weather.icon(c[0]) != c[1]) wrong++;
        check("icons", wrong, 0);

        if (failures > 0) {
            System.out.println(failures + " FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
