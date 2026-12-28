# Android basics

The Android ideas Waterfall's code relies on, for someone who knows some programming but hasn't
written an Android app. Each one says where to see it in Waterfall. Android's own
[developer documentation](https://developer.android.com/reference) has the full story: search it for
the class name.

| Idea | What it is | See it in |
| --- | --- | --- |
| **Manifest** | The file that tells Android what the app is called, which permissions it needs, and which parts Android may start | `app/src/main/AndroidManifest.xml` |
| **Application** | One object that exists as long as the app is running. Waterfall keeps everything shared here | `WaterfallApp` |
| **Activity** | One screen. Android creates it, shows it, hides it and destroys it by calling methods like `onCreate`, `onResume` and `onStop` | `HomeActivity`, `SettingsActivity`, `WidgetPickerActivity` |
| **View** | Anything drawn on a screen: text, an image, a list, or a box holding other views | `FavRow` (made of ready-made views), `AlphabetView` (draws itself) |
| **Context** | The app's link to Android, passed to almost everything. An Activity is one | The first parameter of most constructors |
| **Intent** | A message asking Android to do or open something: "open this web page", "show the wallpaper picker" | `SettingsList.open`, `SearchExtras.web` |
| **Broadcast receiver** | Code Android runs when something happens: the time ticks, the battery changes, a weather app sends weather | `HomeActivity`'s `tickReceiver`, `WeatherReceiver` |
| **Service** | A part without a screen that Android keeps connected | `NotifService` (notifications), `LockService` (locking the screen) |
| **SharedPreferences** | A small file of names and values. Waterfall's only storage | `Prefs` |
| **Main thread** | The one thread that may touch views. If it is busy for more than a few hundredths of a second, scrolling stutters | `WaterfallApp.main` posts work to it; `WaterfallApp.io` runs slow work elsewhere |
| **ListView and Adapter** | A scrolling list that only creates the rows on screen, and reuses them. The adapter fills them in | `AppList`, `DrawerAdapter` |
| **Permission** | Something Android asks the person about before an app may use it | The calendar switch in `SettingsActivity` |
| **API level** | Android's version number for programmers. Android 8 is 26, Android 13 is 33, Android 16 is 36 | `Build.VERSION.SDK_INT` checks |

## Sizes: dp and sp

Phones have very different numbers of pixels per centimetre. Sizes are therefore written in **dp**,
which come out about the same physical size on every phone, and text in **sp**, which also follows the
person's font size setting. Android's drawing code wants pixels, so you'll see `Ui.dp(context, 16)`
everywhere: "16 dp, in pixels".

## What happens to an activity

Android decides when screens come and go, which is the part that surprises people most:

1. `onCreate`: it's being made. Waterfall builds its views here.
2. `onStart`, `onResume`: it's visible, then in front.
3. `onPause`, `onStop`: something covers it, then it's hidden.
4. `onDestroy`: it's gone. This also happens when the phone rotates or switches to dark mode, and a
   new one is created straight away.

So never keep something only in an activity if losing it matters. Save it in `Prefs`, or keep it in
`WaterfallApp`.

## Java things you'll see a lot

- `() -> …` and `v -> …` are lambdas: small pieces of code handed to something that will run them later,
  such as when a button is tapped.
- `this::pickHidden` means "call the method `pickHidden`".
- `catch (Throwable ignored)` around calls into Android: phone makers change Android, and a launcher
  must never crash because one phone behaves differently. If such a call fails, that feature does
  nothing.
- `static final class Item` inside another class is a small helper type that only makes sense there.
