# How search works

Search lives in four classes: `DrawerAdapter` builds and ranks the result list, `FuzzyScore`
matches text, `SearchExtras` provides everything that isn't an app, and `Calculator` parses sums,
timers and phone numbers. `Usage` supplies the "apps you use most" bonus.

## The result list

`DrawerAdapter.rebuild` decides what the list shows:

- **No query:** every visible app, A to Z, with a letter header before each letter. In grid mode
  each letter's apps are packed into rows of 3 to 5. Private Space apps follow in their own section.
- **A query starting with "."**: only the dot shortcut's result (`SearchExtras.dot`).
- **Any other query**, top to bottom:
  1. quick answers (`SearchExtras.top`): a sum, a timer, a phone number, a web address;
  2. matching apps, ranked (`rank`);
  3. matching Android settings pages (`SearchExtras.settings`), at most four;
  4. a web search with the chosen engine (`SearchExtras.web`).

Rows are plain objects whose class decides how they're drawn: `Character` (letter header), `String`
(section title), `AppEntry` or `Hit` (an app; a `Hit` also knows which letters matched),
`SearchExtras.Item` (anything else), `GridRow` (a row of grid cells).

## Matching

`FuzzyScore` is the Sublime Text-style matcher used by KISS Launcher. Every typed letter must appear
in the label in the same order, but not next to each other: "clc" matches "Calculator".

Both sides are folded first (`FuzzyScore.fold` and `foldQuery`): accents are stripped ("é" → "e"),
punctuation becomes a space, the query loses its spaces and is lower-cased. Folding keeps one
character per character, so the matched positions can highlight the original label.

Each candidate match starts at 100 points and then:

| Rule | Points |
| --- | --- |
| Each matched letter right after the previous one | +20 |
| A matched letter at the start of a word (after a space) | +30 |
| A matched letter at a camelCase hump (lower then upper case) | +30 |
| Matching the very first letter of the label | +30 |
| Each letter skipped before the first match | −5, at most −45 |
| Each letter of the label left unmatched | −2 |

The matcher tries alternatives recursively (a letter could match at its first or a later
occurrence) and keeps the best score, giving up after a few branches to stay fast.

## Ranking

`DrawerAdapter.rank` adds two things to the fuzzy score:

- **+25** if the match starts at the very first letter, so "ma" puts Maps above "Gmail".
- **`Usage.boost`**, from 0 to about 45, when "Rank by usage" is on.

A single typed letter only matches apps with a word starting with that letter; otherwise "a" would
match almost everything. Equal scores fall back to alphabetical order, so results don't shuffle as
you type.

### The usage boost

`Usage` stores, per app, how many times it was opened and when it was last opened. The boost is:

```
frequency = min(30, 10 × log2(1 + launches))
recency   = 1 / (1 + days since last launch / 7)
boost     = frequency × (0.5 + 0.5 × recency) + 15 × recency
```

So an app opened today gets the full 15 points of recency and its whole frequency score; a week
later the recency part is halved; after a month or so only part of the frequency score is left.
Frequency grows with the logarithm of the count, so the hundredth launch adds far less than the
tenth. At most 400 apps are tracked, and opening apps never leaves the phone.

## Quick answers

`SearchExtras.top` checks the query in this order:

| Answer | Test | Switch |
| --- | --- | --- |
| Sum | `Calculator.compute`: only digits, operators and brackets; not just a number on its own | Quick answers |
| Timer | `Calculator.timerSeconds`: hours, minutes and/or seconds, up to 24 hours | Quick answers |
| Phone number | `Calculator.isPhoneNumber`: digits and spaces, optional leading +, * and # allowed; skipped if it was a sum, and on phones that can't call | Always on |
| Web address | No spaces, a dot inside it, and Android's own URL pattern | Always on |

### The calculator

`Calculator` turns the text into tokens (`tokenize`), reorders them into postfix with Dijkstra's
shunting-yard algorithm (`toPostfix`), and evaluates that with a stack (`run`). It uses
`BigDecimal`, so 0.1 + 0.2 is exactly 0.3. Some details worth knowing:

- `x`, `×` and `*` all multiply; `/` and `÷` divide; `^` and `**` are powers.
- A final `+n%` or `-n%` is a shop-style percentage: `80+15%` is 92. A `%` anywhere else is the
  remainder.
- `,` works as a decimal point and `'` as a thousands separator.
- `^` groups left to right (`2^3^2` is 64) and unary minus binds tighter than `^` (`-2^2` is 4).
- Results are rounded to 16 significant digits.

## Dot shortcuts and web search

`SearchExtras.ENGINES` lists the engines: an id saved in settings, a display name, a URL template
(`%s` is the query, `%l` the phone's language) and a one-letter shortcut. An empty template means
Android's own web search. `geo:` and `market:` templates open any maps or app-store app.

`.w cats` searches Wikipedia; `. cats` uses the default engine; a lone `.` or an unknown letter
shows nothing, so the list doesn't flicker while the shortcut is being typed.

## Settings pages

`SearchExtras.SETTINGS` lists 22 Android settings pages with extra keywords ("gps" finds Location).
Which ones exist on the phone is worked out once, in the background, at start-up (`warmUp`), because
asking Android on every keystroke made typing stutter on slow phones. A page matches on a strong
fuzzy match of its name or a keyword starting with the query.
