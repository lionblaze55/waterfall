# Your first change

This page adds a small feature from start to finish: typing `20c` in search will show `68°F`, and
`68f` will show `20°C`. It takes about half an hour, and it goes through every step a real change
needs. When you're done you can keep it or throw it away.

Set up the tools first ([[Building from source]]) and check that `./build.sh install` puts "Waterfall
debug" on your phone or emulator.

## 1. Make a branch

```sh
git switch -c temperatures
```

Your work stays separate until you decide to merge it.

## 2. Find the right place

[[Common changes]] has a recipe called "Add a quick answer". It says the detection goes in
`Calculator` and the result row in `SearchExtras.top`. When there is no recipe, start from the table of
files in [[Architecture]], or search the code for a word you can see on the screen.

## 3. Write the logic

Open `Calculator.java` in `app/src/main/java/app/waterfall/launcher/` and add this above the
"timers and phone numbers" heading:

```java
// ---- temperatures ---------------------------------------------------------------------------

/** A number, then c or f: "20c", "-4.5 F", "68°f". */
private static final Pattern TEMPERATURE = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s*°?\\s*([cCfF])");

/** "20c" as "68°F" and "68f" as "20°C", or null if the text isn't a temperature. */
static String convertTemperature(String query) {
    Matcher m = TEMPERATURE.matcher(query.trim());
    if (!m.matches()) return null;
    double degrees = Double.parseDouble(m.group(1));
    if (m.group(2).equalsIgnoreCase("c")) return Math.round(degrees * 9 / 5 + 32) + "°F";
    return Math.round((degrees - 32) * 5 / 9) + "°C";
}
```

It takes text and returns text, and uses nothing from Android. That's on purpose: it means the next
step can test it without a phone.

## 4. Test it

Add this to `CalculatorTest.java` in `app/src/test/java/app/waterfall/launcher/`, before the last `}`:

```java
@Test
public void temperatures() {
    assertEquals("68°F", Calculator.convertTemperature("20c"));
    assertEquals("20°C", Calculator.convertTemperature("68 f"));
    assertEquals("below zero", "14°F", Calculator.convertTemperature("-10C"));
    assertNull("not a temperature", Calculator.convertTemperature("cafe"));
    assertNull("no number", Calculator.convertTemperature("c"));
}
```

Run just that class:

```sh
./build.sh debug && tools/test.sh CalculatorTest
```

It should end with `OK (5 tests)`. Try changing a `68` to `69` to see what a failure looks like, then
change it back.

## 5. Show it

In `SearchExtras.java`, find the method `top`. Above the line that starts `int secs =`, add:

```java
String converted = Calculator.convertTemperature(t);
if (converted != null && prefs.b(Prefs.SEARCH_CALC, true)) {
    Item it = new Item();
    it.glyph = Glyph.EQUALS;
    it.title = "= " + converted;
    it.sub = t + "  ·  tap to copy";
    it.copy = converted;
    it.toast = "Copied " + converted;
    out.add(it);
}
```

`prefs.b(Prefs.SEARCH_CALC, true)` reads the "Quick answers" switch, so people who turned quick
answers off don't get this one either.

## 6. Try it

```sh
./build.sh install
```

Open Waterfall debug, swipe up and type `20c`. Then try what a person might do by accident: `20`,
`c`, `20 cats`. Turn on Settings → Look → Animation-free mode and look once more.

## 7. Write it down

Two pages mention quick answers, so both need a line:

- the table in [[Search]] (`docs/wiki/Search.md`)
- the quick answers table in [[How search works]] (`docs/wiki/How-search-works.md`)

Then rebuild the website, which has a copy of the wiki:

```sh
python3 site/build.py
```

## 8. Check everything

```sh
tools/check.sh
```

This builds the app, runs all the tests and Android lint, and makes sure the docs and website match
the code. It stops at the first problem and says what it is. When it ends with "all checks passed",
commit:

```sh
git add -A
git commit -m "Search: convert temperatures"
```

Merge it into `main` when you're happy with it, or go back with `git switch main` and delete the
branch with `git branch -D temperatures`.

## What next

- [[Common changes]] has recipes for settings, gestures, home screen blocks, menus and more.
- [[Releasing]] has the steps for getting your change to people.
