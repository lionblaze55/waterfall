# How weather and updates work

The two parts of Waterfall that deal with the outside world. Weather comes from another app on the
phone, and updates come from GitHub.

## Weather

Waterfall never fetches weather. Weather apps can already share theirs with
[Gadgetbridge](https://gadgetbridge.org), an app for smartwatches, by sending a broadcast that any app
may listen for. Waterfall listens for the same one.

1. A weather app sends `Weather.ACTION`. `WeatherReceiver` is declared in the manifest, so this works
   even when Waterfall isn't running.
2. On the background thread, `Weather.parse` reads the message. It holds either `WeatherJson` (one
   place, plain text) or `WeatherGz` (a list of places, compressed), or both. Only the first place is
   used.
3. The result is saved under `weather`, and "a message arrived" under `weather_seen`, so settings can
   tell "nothing has arrived" from "it couldn't be read". They're written directly rather than with
   `Prefs.put`, because new weather shouldn't rebuild the whole home screen.
4. `HomeActivity`'s `weatherWatcher` notices the change and refreshes the header, where
   `HeaderWidget` shows the icon and temperature.

What the message contains, and what Waterfall uses:

| Field | Meaning |
| --- | --- |
| `currentTemp` | Temperature in kelvin. Outside 170 to 340 the message is ignored |
| `currentConditionCode` | An OpenWeatherMap code: 2xx thunderstorm, 3xx drizzle, 5xx rain, 6xx snow, 7xx fog, 800 clear, 801 and up clouds. `Weather.icon` turns it into one of the icons in `res/drawable` |
| `currentCondition` | The same in words, for screen readers |
| `airQuality.aqi` | Air quality, if the app sends it |
| everything else | Ignored, including the name and position of the place |

A reading older than 12 hours (`Weather.STALE_MS`) shows as `--°`. Any app can send this broadcast, so
the message is never trusted: its size is limited, odd values are dropped, and the worst a bad one can
do is show a wrong temperature. `WeatherTest` has example messages from each weather app.

Tapping the weather opens the app that sent it. Android only says which one on version 14 and newer,
and only if that app allows it. Otherwise Waterfall opens whichever app from `Weather.KNOWN_APPS` is
installed, and asks if there are several.

To try it without a weather app, send a message yourself:

```sh
adb shell "am broadcast -a nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER \
    -p app.waterfall.launcher.debug \
    --es WeatherJson '{\"currentTemp\":290,\"currentConditionCode\":800}'"
```

## Updates

`Updates` asks GitHub for the latest release, and `UpdateInstaller` downloads and installs it.

1. When the home screen comes to the front, `Updates.checkIfDue` looks at the clock. It continues only
   if the update popup is on, the welcome card has been dealt with, the last check was a day ago or
   more, and the last failed try was an hour ago or more.
2. `Updates.check` asks `Updates.LATEST` on a thread of its own, because a bad connection can take half
   a minute to give up.
3. `Updates.parse` reads the version from the release's tag, the notes from its text, and the APK
   from its attached files. `Updates.newer` compares version numbers part by part, so 1.10 is
   newer than 1.9.
4. If there is a newer version, `Updates.show` opens the popup, but only over the plain home screen. If
   something else is open, it waits until the home screen is back.
5. **Update** starts `UpdateInstaller.start`, which writes the download straight into an Android
   install session. Android checks that it is Waterfall, signed with the same key, and asks the person
   to confirm.

This depends on how releases are made: the tag must be `v` and the version, and the APK must be
attached. `tools/drop-release.sh` does both (see [[Releasing]]). The popup's text is the release notes,
which come from `CHANGELOG.md`, so write that for the people who'll read it there.
