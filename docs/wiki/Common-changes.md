# Common changes

Recipes for the changes people make most often. After any of them, run `tools/check.sh` (see
[[Testing and debugging]]).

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

## Add a gesture action

1. Add an id and a label at the same position in `HomeActions.ACTION_IDS` and `ACTION_LABELS`.
   Keep `none` last.
2. Add a branch to `HomeActions.runAction`. Unknown ids must keep doing nothing, because backups from
   newer versions may contain them.
3. Every gesture row in settings picks up the new action automatically.
4. Update the Gestures sections of [[Using Waterfall]] and [[Settings]].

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

## Add a glyph

1. Add a constant to `Glyph` after the last one.
2. Draw it in `Glyph.draw`, in a new `case`, using `cx`, `cy` (the centre) and `s` (the size), so
   it scales: `s * 0.25f` is a quarter of the icon.
3. Each draw starts with `paint` set to fill. For an outline, set its style to stroke and its
   width as a fraction of `s`.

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
to `CHANGELOG.md` and the F-Droid changelog. Replace the placeholders, then follow `RELEASING.md`.
