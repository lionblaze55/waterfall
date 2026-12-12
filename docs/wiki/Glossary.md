# Glossary

Words used in the code and these pages, and what they mean in Waterfall.

| Word | Meaning |
| --- | --- |
| **App key** | How an app is stored: `package/activity#profileSerial`. See [[How data is stored]] |
| **AppEntry** | One launchable app in one profile, with its label, key and profile |
| **Arcticons** | The open line-icon set built into the app (`ArcticonsPack`) |
| **ARC2** | The compact file format the built-in Arcticons are stored in. See [[How icons work]] |
| **Block** | One item at the top of the home screen: clock, date, glance, music or a widget |
| **Built-in block** | Clock, date, glance or music. Can be moved and switched off, not removed |
| **Dot shortcut** | A query starting with "." that searches one engine, like `.w cats` |
| **Drawer** | The full app list (`MODE_DRAWER`). Also the A to Z list shown while searching |
| **Favorite** | An app or folder in the list on the home screen (`Prefs.Fav`) |
| **Fold** | Lower-casing and stripping accents and punctuation before matching (`FuzzyScore.fold`) |
| **Fuzzy match** | Matching typed letters in order but not side by side: "gm" finds Google Maps |
| **Glance** | The block with the next alarm and the next calendar event (the battery sits beside the date) |
| **Glyph** | A small icon drawn in code (`Glyph`): play, search, folder and so on |
| **Header** | The clock, date and glance blocks (`HeaderWidget`) |
| **Icon pack** | Another app with replacement icons, in the ADW/Nova `appfilter.xml` format |
| **`io`** | `WaterfallApp.io`, one or two low-priority background threads for slow work |
| **Lite mode** | Animation-free mode (`Prefs.LITE`): no animations, smaller caches |
| **Look** | Every visual setting worked out once per build of the screen (`Look`) |
| **Mode** | What the home screen shows: home, drawer or search. See [[How the home screen works]] |
| **Monochrome layer** | The single-colour icon apps supply for Android 13 themed icons |
| **Paused** | A work profile that's switched off; its apps are faded and can't open |
| **Plate** | The coloured background shape of an app icon |
| **Private Space** | Android 15's locked, hidden profile for apps |
| **Profile** | Personal, work, or Private Space. Each has its own copy of an app |
| **Quick answer** | A non-app result at the top of search: a sum, timer, phone number or link |
| **Scrub** | Sliding a finger along the alphabet strip |
| **Sheet** | The pop-up card used for every menu (`Sheet`) |
| **Thumb picking** | Moving the thumb inward from the alphabet to pick an app directly (`ThumbPicker`) |
| **Tint** | The text colour, also used for themed icons and Arcticons |
| **Usage boost** | Extra ranking points for apps opened often and recently (`Usage.boost`) |
| **Version** (`Prefs.version`) | A number that goes up on every settings change, so the screen knows to rebuild |
| **Work profile** | A separate profile managed by an employer or an app like Shelter |
