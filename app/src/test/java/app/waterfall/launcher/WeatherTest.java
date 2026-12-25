/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.GZIPOutputStream;

/**
 * Reading weather from weather apps, with messages shaped like the ones Weather Master, Breezy
 * Weather and QuickWeather send, and showing it: units, labels and icons.
 */
public class WeatherTest {
    private static final long NOW = 1_765_000_000_000L;

    /** Weather Master: plain JSON only, whole kelvin, no air quality. */
    private static final String MASTER = "{\"timestamp\":1765000000,\"location\":\"Home\",\"currentTemp\":280,"
            + "\"todayMinTemp\":275,\"todayMaxTemp\":284,\"currentCondition\":\"Partly cloudy\","
            + "\"currentConditionCode\":802,\"currentHumidity\":80,\"forecasts\":[],\"hourly\":[]}";

    /** Breezy Weather: sent both as plain JSON and as a compressed list, with air quality and a place. */
    private static final String BREEZY = "{\"timestamp\":1765000000,\"location\":\"Somewhere\",\"currentTemp\":268,"
            + "\"currentConditionCode\":601,\"currentCondition\":\"Snow\",\"latitude\":52.5,"
            + "\"longitude\":13.4,\"isCurrentLocation\":1,\"airQuality\":{\"aqi\":42,\"pm25\":9.5}}";

    private static byte[] gzip(String s) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        GZIPOutputStream z = new GZIPOutputStream(b);
        z.write(s.getBytes(StandardCharsets.UTF_8));
        z.close();
        return b.toByteArray();
    }

    /** kelvin/condition code/air quality/text, or "null" when nothing could be read. */
    private static String summary(Weather.Reading r) {
        return r == null ? "null" : r.kelvin + "/" + r.code + "/" + r.aqi + "/" + r.text;
    }

    /** What Waterfall reads from a message: {@code json} is the plain part, {@code gz} the compressed one. */
    private static String read(String json, byte[] gz) {
        return summary(Weather.parse(json, gz, NOW));
    }

    // ---- reading messages ---------------------------------------------------------------------------

    @Test
    public void readsWeatherMaster() {
        assertEquals("280/802/-1/Partly cloudy", read(MASTER, null));
    }

    @Test
    public void readsBreezyWeather() throws Exception {
        assertEquals("268/601/42/Snow", read(BREEZY, gzip("[" + BREEZY + "]")));
        assertEquals("compressed only: the first place counts", "268/601/42/Snow",
                read(null, gzip("[" + BREEZY + ",{\"currentTemp\":300}]")));
        assertEquals("broken plain part", "268/601/42/Snow", read("{oops", gzip("[" + BREEZY + "]")));
    }

    @Test
    public void readsQuickWeather() throws Exception {
        // One object instead of a list, and a temperature with decimals.
        assertEquals("294/500/-1/light rain", read(null, gzip(
                "{\"currentTemp\":293.6,\"currentConditionCode\":500,\"currentCondition\":\"light rain\"}")));
    }

    @Test
    public void ignoresBadMessages() {
        assertEquals("no temperature", "null", read("{\"currentConditionCode\":800}", null));
        assertEquals("absurd temperature", "null", read("{\"currentTemp\":20}", null));
        assertEquals("not weather at all", "null", read("hello", "nope".getBytes(StandardCharsets.UTF_8)));
        assertEquals("empty", "null", read(null, null));
    }

    @Test
    public void readsMessagesWithPartsMissing() {
        assertEquals("bad condition", "280/0/-1/", read("{\"currentTemp\":280,\"currentConditionCode\":-5}", null));
        assertEquals("no description", "280/0/-1/", read("{\"currentTemp\":280,\"currentCondition\":null}", null));
    }

    // ---- storing --------------------------------------------------------------------------------------

    @Test
    public void storesTheWeatherWithoutThePlace() {
        String stored = Weather.parse(BREEZY, null, NOW).toJson();
        assertFalse(stored.contains("Somewhere"));
        assertFalse(stored.contains("52.5"));
        assertEquals("268/601/42/Snow", summary(Weather.Reading.fromJson(stored)));
        assertEquals("sender unknown", "", Weather.Reading.fromJson(stored).from);
        assertNull("damaged", Weather.Reading.fromJson("{x"));
    }

    @Test
    public void storesWhichAppSentIt() {
        Weather.Reading sent = Weather.parse(BREEZY, null, NOW).from("org.breezyweather");
        assertEquals("org.breezyweather", Weather.Reading.fromJson(sent.toJson()).from);
    }

    @Test
    public void storesTheLastMessageForTheStatusLine() {
        Weather.Seen seen = Weather.Seen.fromJson(new Weather.Seen(NOW, false, "x.y").toJson());
        assertEquals(NOW, seen.at);
        assertFalse(seen.ok);
        assertEquals("x.y", seen.from);
        assertNull("damaged", Weather.Seen.fromJson("nope"));
    }

    // ---- showing --------------------------------------------------------------------------------------

    @Test
    public void theChosenUnitWins() {
        assertTrue(Weather.fahrenheit("f", Locale.UK, Locale.UK));
        assertFalse(Weather.fahrenheit("c", Locale.US, Locale.US));
    }

    @Test
    public void otherwiseTheUnitFollowsTheRegion() {
        Locale bahamas = new Locale("en", "BS");
        assertTrue(Weather.fahrenheit("auto", Locale.US, Locale.US));
        assertTrue("nothing chosen yet", Weather.fahrenheit("", Locale.US, Locale.US));
        assertTrue(Weather.fahrenheit("auto", bahamas, bahamas));
        assertFalse(Weather.fahrenheit("", Locale.FRANCE, Locale.FRANCE));
        assertFalse(Weather.fahrenheit("auto", Locale.UK, Locale.UK));
    }

    @Test
    public void androidsOwnTemperatureSettingBeatsTheRegion() {
        // Android 14's regional preferences add the unit to the language tag.
        assertFalse(Weather.fahrenheit("auto", Locale.forLanguageTag("en-US-u-mu-celsius"), Locale.US));
        assertTrue(Weather.fahrenheit("auto", Locale.forLanguageTag("de-DE-u-mu-fahrenhe"), Locale.GERMANY));
    }

    @Test
    public void labels() {
        Weather.Reading r = Weather.parse(BREEZY, null, NOW);
        assertEquals("-5\u00b0C", Weather.label(r, false, false, NOW));
        assertEquals("23\u00b0F", Weather.label(r, true, false, NOW));
        assertEquals("with air quality", "-5\u00b0C \u00b7 42", Weather.label(r, false, true, NOW));
        assertEquals("air quality not sent", "7\u00b0C",
                Weather.label(Weather.parse(MASTER, null, NOW), false, true, NOW));
        assertEquals("no weather yet", "--\u00b0C", Weather.label(null, false, false, NOW));
        assertEquals("freezing point", 0, Weather.degrees(273, false));
        assertEquals("freezing point", 32, Weather.degrees(273, true));
    }

    @Test
    public void oldWeatherIsNotShown() {
        Weather.Reading r = Weather.parse(BREEZY, null, NOW);
        assertEquals("--\u00b0C", Weather.label(r, false, false, NOW + Weather.STALE_MS + 1));
        assertEquals("from the future: the clock changed", "--\u00b0F", Weather.label(r, true, false, NOW - 3600000L));
    }

    @Test
    public void icons() {
        assertEquals(R.drawable.ic_weather_thunderstorm, Weather.icon(211));
        assertEquals(R.drawable.ic_weather_rainy_light, Weather.icon(301));
        assertEquals(R.drawable.ic_weather_rainy, Weather.icon(500));
        assertEquals(R.drawable.ic_weather_rainy, Weather.icon(522));
        assertEquals(R.drawable.ic_weather_snowy, Weather.icon(601));
        assertEquals(R.drawable.ic_weather_foggy, Weather.icon(741));
        assertEquals(R.drawable.ic_weather_sunny, Weather.icon(800));
        assertEquals(R.drawable.ic_weather_partly_cloudy_day, Weather.icon(802));
        assertEquals(R.drawable.ic_weather_cloud, Weather.icon(804));
        assertEquals("unknown", R.drawable.ic_weather_cloud, Weather.icon(0));
        assertEquals("tornado has no icon of its own", R.drawable.ic_weather_cloud, Weather.icon(781));
    }
}
