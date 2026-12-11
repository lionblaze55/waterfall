# Changelog

All notable changes to Waterfall. Version numbers follow `versionName` (`versionCode` in
brackets).

## 1.7.0 (15): first public release

One visible change from 1.6.4: opening and closing search and the app list now moves up and
down (the home screen drifts up as the list rises from below) instead of sideways.

Everything else works as before. This release prepares the project for the public:

- The home screen code is split into focused classes (`HomeBlocks`, `HomeMenus`,
  `HomeActions`, `ThumbPicker`, `FirstRun`) instead of one very large file.
- Every class and every non-obvious method has a doc comment. Numbers that affect behaviour
  (gesture distances, cache sizes, time windows) say why they have the value they do.
- New `ARCHITECTURE.md`, `CONTRIBUTING.md`, `PRIVACY.md`, a user wiki in `docs/wiki/`, and
  F-Droid / fastlane store metadata.

## Before 1.7.0: development builds (1.0 to 1.6.4)

Private test builds that grew the feature set now in 1.7.0:

- The single-list home screen with favorites, folders, drag to reorder and notification
  previews; the alphabet strip with its wave and thumb picking (list and grid).
- Search adapted from KISS Launcher (fuzzy matching, usage ranking, calculator, timers, phone
  numbers, web addresses, settings pages) and dot shortcuts from Fokus Launcher.
- Header blocks: clock, date, battery, next alarm and calendar event, media controls with the
  app's own like and save buttons, and app widgets with a live-preview picker. All blocks can
  be moved; built-in blocks are switched on and off in settings.
- Built-in Arcticons with generated line icons for apps it doesn't cover; support for
  `appfilter.xml` icon packs, greyscale and themed icons.
- Animation-free mode and optimisations for low-end phones; icons-off mode; hidden apps.
- Automatic backups to a chosen folder, export and import, reset home layout and reset
  settings.
- Gestures (including two-finger swipes), screen lock, work profiles and Android 15 Private
  Space, from Fokus Launcher.
