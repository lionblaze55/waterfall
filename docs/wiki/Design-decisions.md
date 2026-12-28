# Design decisions

Why Waterfall is built the way it is. If you want to change one of these, this page tells you what it
was for, so you can judge whether the reason still holds.

| Decision | Why | When to think again |
| --- | --- | --- |
| **No libraries in the app** | Nothing to keep up to date, nothing that can be abandoned, and the whole app can be read. It also keeps the app small and quick on old phones | If you need something that would take thousands of lines to write well and keep correct |
| **Java, not Kotlin** | The build needs only `javac`, and Java code from fifteen years ago still compiles | If Android stops supporting Java, which there is no sign of |
| **A build script, not Gradle** | Gradle was tried in version 1.9.2 and dropped. It needs updating several times a year and downloads many files from other people's servers. `build.sh` is one page and only changes when we change it. The cost is no Run button in Android Studio | If the app ever needs libraries, which Gradle handles much better. The folders are already laid out the way Gradle expects |
| **Views built in Java, not XML** | A screen can be read from top to bottom in one place, and it starts a little faster | If someone wants to design screens in a visual editor |
| **Rebuild the home screen after a setting changes** | Updating each view by hand means every setting needs its own code, and forgetting one is a bug. Building the whole screen again is quick because it is small | If building the screen ever becomes slow enough to see |
| **One package, no subfolders** | About fifty files. Classes can use each other without making everything public | If it grows past about a hundred files |
| **Everything saved in one small settings file** | There is little to save, and Android already does it safely. No database to look after | If something needs thousands of entries |
| **Few settings, few features** | Each setting doubles the combinations to test. A good default helps everybody | Rarely. Try to improve the default first |
| **Weather comes from another app** | Fetching it would need a weather service, a location permission and more network use. People already have a weather app they like | If weather apps stop sharing their data |
| **The internet only for updates** | It's easy to explain and easy to check. Privacy is one of the reasons people choose Waterfall | Please don't |
| **Made for phones held upright** | Support for folding phones was built and taken out again: it touched many files for few people | If many people ask for it |
| **Releases are signed on your own computer** | Whoever has the signing key can send an update to everyone. A key that never leaves your computer can't be stolen from GitHub | If several people need to make releases |
| **`targetSdkVersion` is 33** | It tells Android which version's rules to apply. Raising it changes behaviour, so it's done on purpose, with testing | See [[Long-term upkeep]] |
| **The text is in English, in the code** | It was quicker to write. This one is worth changing: see "Move text so it can be translated" in [[Common changes]] | Now, if someone wants to |
