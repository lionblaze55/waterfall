# Troubleshooting and questions

### Notification access or the screen lock switch is greyed out ("Restricted setting")

Android 13+ restricts these for apps installed from a file. Open Android Settings → Apps →
Waterfall → **⋮** → **Allow restricted settings**, then try again. See [[Getting started]].

### Double-tap doesn't lock the screen

Locking needs Android 9 or newer and the **Waterfall screen lock** accessibility service. Turn it
on from Settings → Gestures → Screen lock service. The service is used only to lock the screen;
it doesn't read anything on screen.

### Tapping the clock opens the wrong app, or nothing

Settings → Home screen → **Clock app**, and pick your clock app. If several clock apps are
installed and none is chosen yet, Waterfall asks the first time you tap.

### No notification previews or media controls

Turn on Settings → Setup → **Notification access**. Media controls also need Settings → Home
screen → **Media controls** on, and they only appear while an app has an active media session.
Some apps don't publish one.

### App shortcuts ("New message", "Scan code") don't show in an app's menu

Android only lets the current home app read shortcuts. Make sure Waterfall is set as your home
screen (Settings → Setup → Home screen).

### Swipe down doesn't open notifications

A few phone makers block other apps from opening the notification shade. Pulling down from the
very top edge of the screen always works.

### The next calendar event doesn't show

Switch on Settings → Home screen → **Next calendar event** and allow calendar access. Only timed
events (not all-day ones) in the next 36 hours are shown.

### The weather doesn't show

Waterfall doesn't fetch weather; your weather app shares it (see [[Settings]] → Weather from your
weather app for how to turn that on). Weather apps send it on their own update schedule, so it can
take until their next update to appear:

- **Weather Master** sends only from its background update, which runs at the update interval you
  chose and skips while Weather Master is open. It shows a notification each time that update runs;
  the weather should appear right after.
- **Breezy Weather** sends after each refresh, once Waterfall is ticked under Settings → External
  modules → Data sharing → Send Gadgetbridge data.

The first line of the weather settings says whether anything has arrived: "Nothing received yet"
means the weather app hasn't sent anything, and "couldn't be read" means a message arrived but held
no usable temperature.

### Something seems stuck

Settings → Reset → **Restart Waterfall** stops Waterfall and starts it again from scratch. Nothing
is lost.

### An app is missing from the app list

Check Settings → Apps → **Hidden apps**. Apps without a launcher icon (some system services)
never appear in any launcher.

### Waterfall feels slow on my phone

Turn on Settings → Look → **Animation-free mode**. Turning off icons (**Show app icons**) helps
further on very old phones. The first start after installing or changing icon settings is the
slowest, because icons are drawn once and then saved.

### Can Waterfall send my data anywhere?

No. It only goes online to ask GitHub for the latest version, and to download it if you tap
Update. You can turn the automatic check off in Settings → Updates. See [[Privacy]].

### Will there be translations?

Yes, that is wanted. The text currently lives in the Java code; moving it into Android string
resources is the first step and a good first contribution.

### How do I report a bug?

Open an issue on the project page. Please include your phone model, Android version, Waterfall
version (shown at the bottom of Settings) and the steps that cause the problem.
