# Common changes

Step-by-step recipes for changing, extending and removing things. If this is your first time, do
[[Your first change]] first. The examples leave out `import` lines: the compiler names what is missing,
and Android's reference says which package it's in. After any of them, run `tools/check.sh` (see [[Testing and debugging]]).

- **Settings:** [add one](#add-a-setting), [change a default](#change-a-default),
  [rename or remove one](#rename-or-remove-a-setting)
- **Home screen:** [add a block](#add-a-home-screen-block),
  [add a gesture action](#add-a-gesture-action), [add a menu item](#add-a-menu-item)
- **Search:** [add a quick answer](#add-a-quick-answer), [add a search engine](#add-a-search-engine)
- **Looks:** [colours, sizes and fonts](#change-colours-sizes-or-fonts), [add a glyph](#add-a-glyph),
  [update the Arcticons](#update-the-built-in-arcticons)
- **Bigger changes:** [add a screen](#add-a-screen), [add a permission](#add-a-permission),
  [support another weather app](#support-another-weather-app),
  [translation](#move-text-so-it-can-be-translated), [remove a feature](#remove-a-feature),
  [make your own version](#make-your-own-version)
- **Project:** [add a test](#add-a-test), [release](#release-a-new-version)

## Add a setting

1. **Key:** add a constant to `Prefs` with the other setting keys, and a trailing comment listing
   its values if it isn't a plain switch:
   ```java
   static final String SHOW_SECONDS = "show_seconds";
   ```
2. **Row:** add a line to the right section in `SettingsActivity` (`lookSection`, `searchSection`…).
   The helpers in `SettingsList` cover most cases:
   - `toggle(key, default, title, summary)` for a switch;
   - `choice(key, default, title, labels, ids)` for a list of strings;
   - `intChoice(key, default, title, labels, values)` for a list of numbers.
3. **Use it:** read it where it matters, with the same default:
   ```java
   boolean seconds = prefs.b(Prefs.SHOW_SECONDS, false);
   ```
   If it changes how the home screen looks, read it in
   `Look.from` (for sizes and colours) or in `buildUi` and the classes it calls. The screen rebuilds
   by itself after a change, so no listener is needed.
4. **Backups:** settings are backed up automatically. If the value only makes sense on this phone,
   add it to `Prefs.deviceOnly` (see [[How data is stored]]).
5. **Docs:** add a row to [[Settings]] and, for a new feature, [[Features]].

`Prefs.resetSettings` removes every setting key, so a new setting resets correctly without changes.

## Change a default

A default is written where the setting is shown and where it's used, because a setting nobody has
touched isn't stored at all. Search the code for the key (say, `Prefs.DIM`) and change the default in
every place, then the bold value in [[Settings]].

Everyone who never touched the setting gets the new default when they update, so mention it in the
changelog.

## Rename or remove a setting

**Changing the words** people see is safe: edit the row in `SettingsActivity`. Never change the key (the
text in quotes in `Prefs`) just to tidy it up, because everybody's saved choice would be lost.

If a key really has to change, carry the old value over in the `Prefs(SharedPreferences)` constructor,
before `loadData()`:

```java
// 1.10 renamed "alphabet" to "letters".
if (sp.contains("alphabet") && !sp.contains("letters")) {
    sp.edit().putBoolean("letters", b("alphabet", true)).remove("alphabet").apply();
}
```

**To remove a setting,** delete its row, its key and every place that reads it, and decide which way
Waterfall behaves from now on. A leftover value in someone's storage or backup does no harm.

## Add a home screen block

Blocks are the things above the favorites: clock, date, glance row, music. As an example, a line with
the free storage:

1. **Setting:** add a key (`SHOW_STORAGE`) and a `toggle` in `homeScreenSection`, as above.
2. **Id:** in `HeaderWidget`, add a constant next to `CLOCK`, and add it to `BUILT_INS` where the block
   should go by default. The id is saved in people's layouts, so never change it afterwards.
3. **View:** add a field, and create it in the constructor. `item(...)` gives it the header's style:
   ```java
   storage = item(new TextView(c));
   storage.setGravity(g);
   ```
4. **Wire it up:** return it from `view(id)`, and give it a name for its long-press menu in `label(id)`.
5. **Fill it in:** at the start of `refresh()`, which runs every minute and whenever the home screen
   comes back:
   ```java
   boolean showStorage = prefs.b(Prefs.SHOW_STORAGE, false);
   storage.setVisibility(showStorage ? View.VISIBLE : View.GONE);
   if (showStorage) {
       long free = Environment.getDataDirectory().getUsableSpace();
       storage.setText(Formatter.formatShortFileSize(ctx, free) + " free");
   }
   ```
   If finding the value is slow, do it on `WaterfallApp.io`, as `queryEvent` does for the calendar.
6. **Tests:** `LayoutTest` lists every built-in block, so it fails now. Add yours to its lists.
7. **Docs:** [[Using Waterfall]], [[Settings]] and [[Features]].

Moving the block, saving its place and hiding it when it's empty all work without more code.

## Add a gesture action

1. Add an id and a label at the same position in `HomeActions.ACTION_IDS` and `ACTION_LABELS`.
   Keep `none` last.
2. Add a branch to `HomeActions.runAction`. Unknown ids must keep doing nothing, because backups from
   newer versions may contain them.
3. Every gesture row in settings picks up the new action automatically.
4. Update the Gestures sections of [[Using Waterfall]] and [[Settings]].

## Add a menu item

- **An app's menu:** add a line to `HomeMenus.addAppActions`, where it should appear. `e` is the app:
  ```java
  s.action("Copy package name", () -> {
      ClipboardManager clipboard = home.getSystemService(ClipboardManager.class);
      clipboard.setPrimaryClip(ClipData.newPlainText("Package name", e.pkg));
  });
  ```
- **The menu on empty space:** `HomeMenus.showHomeMenu`.
- **A block's or widget's menu:** `HomeBlocks.showBlockMenu`.

The card closes by itself after a tap. Use `home.safeStart(intent)` to open another app, so a phone
that can't do it shows a message instead of crashing.

## Add a quick answer

1. Write the detection as a static method that takes the query and returns `null` when it doesn't
   apply, in `Calculator` if it's pure text handling. Pure methods can be tested on the desktop.
2. Call it from `SearchExtras.top` in the right order (sums come before phone numbers so "12*3"
   isn't dialled) and build a `SearchExtras.Item`:
   - `glyph`: a `Glyph` constant;
   - `title` and `sub`: the two lines shown;
   - `intent`: what a tap opens;
   - `copy` and `toast`: text a long-press copies, and the message confirming it.
3. Decide whether "Quick answers" (`Prefs.SEARCH_CALC`) should switch it off, and keep the setting's
   summary in `SettingsActivity` accurate.
4. Add cases to `CalculatorTest`, and update [[Search]].

## Add a search engine

Add a row to `SearchExtras.ENGINES`: `{id, name, url template, shortcut letter}`. In the template,
`%s` is the encoded query and `%l` the phone's language code. Keep the shortcut letter unique and the
first entry `system`. The settings list and dot shortcuts pick it up. Update [[Search]].

## Change colours, sizes or fonts

| To change | Look at |
| --- | --- |
| Text colours, wallpaper dim, card colours, side margins | `Look.from` |
| The sizes of the clock, header, captions and search box | The `_SP` constants in `Look` |
| The choice of accent colours and fonts | `ACCENT_VALUES` and `FONT_VALUES` in `Look`, each with its `_LABELS` |
| How a favorite looks | The constructor of `FavRow` |
| How rows in the app list and grid look | `Row` and `Cell`, in `DrawerAdapter` |
| The letters and their wave | The constructor of `AlphabetView` |
| Pop-up cards | `Sheet` |
| The settings screen | `SettingsList`, and the `Settings` theme in `res/values/styles.xml` (`values-night` for dark) |
| The app icon | `res/mipmap-anydpi` and the drawables it names |

Try every change with light and dark text, large text, icons off, and the left-handed layout.

## Add a glyph

1. Add a constant to `Glyph` after the last one.
2. Draw it in `Glyph.draw`, in a new `case`, using `cx`, `cy` (the centre) and `s` (the size), so
   it scales: `s * 0.25f` is a quarter of the icon.
3. Each draw starts with `paint` set to fill. For an outline, set its style to stroke and its
   width as a fraction of `s`.

## Add a screen

A screen made of rows, like the settings, is a small class that extends `SettingsList`:

```java
/** A few tips, opened from settings. */
public class HelpActivity extends SettingsList {
    @Override
    void addSections() {
        section("Tips");
        row("Folders", "Long-press a favorite and choose Move to folder", null);
    }
}
```

Android only opens screens it knows about, so add it to `AndroidManifest.xml`, inside `<application>`:

```xml
<activity
    android:name=".HelpActivity"
    android:theme="@style/Settings" />
```

Open it with `startActivity(new Intent(this, HelpActivity.class))`. Then add the class to the table in
[[Architecture]]; `tools/check.sh` reminds you.

## Add a permission

Think twice: every permission is something people have to trust you with. If it's needed:

1. Add `<uses-permission …/>` to `AndroidManifest.xml`, with a comment saying what it's for.
2. If Android asks the person about it, request it only when they turn the feature on.
   `homeScreenSection` and `onRequestPermissionsResult` in `SettingsActivity` do this for the calendar.
3. The feature must do nothing, quietly, when the answer is no.
4. Explain it in the README's table, `PRIVACY.md` and [[Privacy]].

## Support another weather app

If it can send weather to Gadgetbridge, it already works. To make it easier to set up:

1. Add its package name to `Weather.KNOWN_APPS`, so tapping the weather can open it.
2. Say how to turn on sharing in `SettingsActivity.WEATHER_HELP`, and in [[Settings]] and
   [[Troubleshooting]].
3. If its messages are different, add one to `WeatherTest` and make `Weather.parse` read it.

## Move text so it can be translated

One piece of text at a time is fine:

1. Add it to `app/src/main/res/values/strings.xml`:
   ```xml
   <string name="search_hint">Search apps</string>
   ```
2. Use it in the code. Views and activities take `R.string.search_hint` directly, or use
   `getString(R.string.search_hint)`. Text with something in it uses a placeholder:
   `getString(R.string.folder_of, name)` with `Take out of “%1$s”`.
3. A translation is a copy of that file in another folder, such as `res/values-de/strings.xml`.

When all of it has moved, remove the last two checks from `app/lint.xml`, so lint catches new text in
the code.

## Remove a feature

1. Find its class in [[Architecture]] and delete it. The compiler now lists every place that used it.
2. Delete its settings, as in "Rename or remove a setting".
3. Search the project for its name: `AndroidManifest.xml` (a permission it alone needed), `res/`, the
   tests, the wiki, the README and the website (`site/src/index.html`).
4. Run `tools/check.sh`. It finds comments and pages that still mention what you deleted.
5. Say so in the changelog. Someone will have liked it.

## Make your own version

The licence (GPL-3.0) lets you publish a changed Waterfall, as long as you share its source under the
same licence and keep the credits. It has to be a separate app, because only the owner of the signing
key can update this one:

1. **Id:** add `--rename-manifest-package your.app.id` to the `aapt2 link` line in `build.sh`. The code can
   keep its package name.
2. **Name:** `app_name` in `res/values/strings.xml`, and an icon of your own.
3. **Key:** make one, as in [[Building from source]].
4. **Updates:** change the address in `Updates.LATEST`, or your users will be offered this Waterfall. Change
   `RELEASE_CERT_SHA256` in `tools/publish-apk.yml` to your key's.
5. **Website and links:** search for `lionblaze55`.

## Add a test

The tests in `app/src/test` are ordinary JUnit tests. They can reach package-private code because
they're in the same package.

1. Find the test class for what you changed, or add one named after it (`FooTest` for `Foo`).
2. Write one short method per behaviour, named after what should happen:
   ```java
   @Test
   public void addingAFavoriteTwiceKeepsOne() {
       prefs.addFavorite("B");
       assertEquals("A B C D E", favorites(prefs));
   }
   ```
3. Run it: `./build.sh debug && tools/test.sh FooTest`. Without a name, `tools/test.sh` runs them all.

Android isn't running in these tests, so calling most of `android.*` throws an error. Keep the logic in
methods that don't need it, as `Weather` and `Calculator` do; `MemoryPrefs` stands in for the saved
settings. To check a whole screen, add a `check_something()` function to `tools/screens.py`.

## Update the built-in Arcticons

```sh
pip install svgelements
git clone --depth 1 https://github.com/Arcticons-Team/Arcticons.git /tmp/Arcticons
python3 tools/arcticons/build_assets.py /tmp/Arcticons
```

This rewrites `app/src/main/assets/arcticons/` (`icons.bin`, `appfilter.txt.gz`, `SOURCE.txt`). Run
the tests (`ArcticonsTest` reads the new file), check the APK size, and mention the update in the
changelog. The icons are CC BY-SA 4.0; `SOURCE.txt` and the credits must stay.

## Release a new version

```sh
python3 tools/bump_version.py 1.8.0
```

This updates the version in `AndroidManifest.xml`, and adds placeholder release notes
to `CHANGELOG.md` and the F-Droid changelog. Replace the placeholders, then follow [[Releasing]].
