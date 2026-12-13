# Third-party code in Waterfall

Waterfall includes code adapted from two free-software launchers. Each adapted file says so in its
header, together with its SPDX licence identifier.

## KISS Launcher

- Source: https://github.com/Neamar/KISS (commit 890b9da18d01ff63d6d1fa562916d5f24f217e1c)
- Copyright (C) Neamar and KISS contributors
- Licence: GNU GPL version 3 or later

Adapted into: `FuzzyScore.java` (fuzzy matching), `Calculator.java` (calculator, timer and phone
parsing), `SearchExtras.java` (calculator / timer / phone / URL / settings / web search providers
and the search engine list), `Usage.java` (usage-based ranking idea), `IconPack.java`
(iconback / iconmask / iconupon / scale, calendar icons, raw appfilter), `LockService.java`.

## Fokus Launcher

- Source: https://github.com/luantak/fokuslauncher (commit 58119713ff47435c464d56e98b330987b8975012)
- Copyright (C) Paul Scheduikat and Fokus contributors
- Licence: GNU GPL version 3 (listed as GPL-3.0-only)

Translated from Kotlin into: `Profiles.java` (Private Space and work profile handling, from
`PrivateSpaceManager.kt` and `ProfileHeuristics.kt`), `LockService.java` (from
`LockScreenAccessibilityService.kt` and `LockScreenHelper.kt`), `GestureRoot.java` (two-finger
swipe, from `TwoFingerSwipe.kt`), `MediaActions.java` (like / save detection, from
`MediaCustomActionsReader.kt`), `MediaView.java` (header media widget layout, after
`MediaWidget.kt`), and the dot-search grammar in `SearchExtras.java` (from
`DotSearchSyntax.kt`). The accent-folding approach in `FuzzyScore.fold` follows `StringSearch.kt`.
The weather follows Fokus's weather: `Weather.java` (temperature unit rule from
`TemperatureUnitHelper.kt`, icon groups from `WeatherRepository.kt` and `WeatherMaterialSymbol.kt`,
label format from `WeatherWidget.kt`) and the weather chip in `HeaderWidget.java` (after
`WeatherWidget.kt` and the clock row in `HomeScreen.kt`). Fokus fetches weather from Open-Meteo;
Waterfall instead receives it from the person's weather app, so that part is Waterfall's own.

## Material Symbols

The eight weather icons in `app/src/main/res/drawable/ic_weather_*.xml` are Google's Material
Symbols (Outlined), as vector drawables copied unchanged from Fokus Launcher.

- Source: https://github.com/google/material-design-icons
- Copyright Google LLC
- Licence: Apache License 2.0

## Arcticons

- Source: https://github.com/Arcticons-Team/Arcticons (commit 9eaf5af2b768e03b2a5b760f54a523d14ba9662c)
- Icons by Arcticons-Team and contributors, licensed CC BY-SA 4.0
  (https://creativecommons.org/licenses/by-sa/4.0/). The app-to-icon mapping comes from the same
  repository's appfilter.xml.
- Bundled in `app/src/main/assets/arcticons/`, converted from SVG into a compact vector format
  by `tools/arcticons/build_assets.py`. The shapes are unchanged; they are drawn in the
  launcher's text colour. The converted icons remain under CC BY-SA 4.0, which Creative Commons
  lists as one-way compatible with GPLv3.
- Line icons *generated* by Waterfall for apps Arcticons doesn't cover are made at runtime from
  each app's own icon and are not part of the Arcticons set.

## Resulting licence

Files derived from Fokus are GPL-3.0-only, so Waterfall as a whole is distributed under the
GNU GPL version 3 (see `LICENSE`). Waterfall's own files remain GPL-3.0-or-later and can be
reused under a later GPL version on their own.

## Website fonts

The website (`docs/`) serves its own copies of three fonts, so visitors' browsers don't contact a
font service. They are the Latin variable versions packaged by Fontsource
(https://fontsource.org, version 5.3.1), unchanged, with their licences beside them in
`docs/fonts/`:

- Inter, Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter)
- Roboto, Copyright 2011 The Roboto Project Authors (https://github.com/googlefonts/roboto-classic)
- Space Grotesk, Copyright 2020 The Space Grotesk Project Authors
  (https://github.com/floriankarsten/space-grotesk)

All three are licensed under the SIL Open Font License, version 1.1. They are used only by the
website, not by the app.
