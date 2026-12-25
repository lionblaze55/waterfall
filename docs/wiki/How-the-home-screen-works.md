# How the home screen works

The home screen is one activity, `HomeActivity`, helped by seven classes that each own one part:
`AppList`, `HomeBlocks`, `HomeMenus`, `HomeActions`, `FavDrag`, `ThumbPicker` and `FirstRun`. They reach back into the
activity through a `home` field. This page explains how the parts behave; [[Code tour]] follows
them through everyday actions.

## Layers

`buildUi` stacks these in one `FrameLayout` (a `GestureRoot`), back to front:

| Layer | Built by | Contains |
| --- | --- | --- |
| Wallpaper dim | `buildUi` | A tint view, only added when dimming is on (it costs a layer of drawing) |
| Home column | `buildHomeColumn` | A `ScrollView` with the blocks and widgets at the top and the favorites below |
| App list | `AppList` | Search box and a `ListView` backed by `DrawerAdapter`; hidden on the home screen |
| Alphabet strip | `buildAlphabet` | `AlphabetView`, 124 dp wide along one edge, above everything |
| Pop-up card | `Sheet` | Added on top while a menu is open, with a scrim behind it; only one at a time |

The favorites sit in the lower part of the screen because of two flexible spaces in the home
column, weighted 1 above and 0.8 below the list. With many favorites both shrink to nothing and
the column scrolls.

## Modes

The screen is always in one of three modes (`HomeActivity.mode`):

| Mode | Shows | Reached by |
| --- | --- | --- |
| `MODE_HOME` | Home column | Back, the home button, swiping down at the top of the list, the close button |
| `MODE_DRAWER` | App list, no keyboard | Sliding on the alphabet, scrolling search results |
| `MODE_SEARCH` | App list with the keyboard up | The search gesture, tapping the search box |

`setMode` switches between them. It fades and slides the two layers 18 dp vertically in opposite
directions (none in animation-free mode), cancelling any animation still running so a quick
open-close-open never leaves a layer half visible.

## Rebuild instead of patch

Settings are never applied view by view. `Prefs.put` increases `Prefs.version`; on every resume
`HomeActivity` compares that number, and a freshly made `Look`, with what the screen was built from.
Any difference means `buildUi` runs again. This keeps settings code simple: a new setting needs a
key, a row in `SettingsActivity` and a line where it's used, with no wiring to update live views.

## Blocks and widgets

The top of the home screen is a list of blocks in the person's order: the four built-ins (`clock`,
`date`, `glance`, `media`, drawn by `HeaderWidget` and `MediaView`) and app widgets (`w:<id>`).

- `Prefs.layout()` returns the saved order, repairing it on the way: unknown ids are dropped,
  missing built-ins are put back near their usual place, new widgets go at the end.
- `HomeBlocks.rebuildBlocks` wraps each block in a `WidgetFrame`, which adds the long-press menu.
  Before that it removes widgets whose app was uninstalled.
- `HomeBlocks.syncBlocks` hides frames whose content is hidden (clock switched off, nothing
  playing) and sets the gaps: 4 dp between text blocks, 16 dp around widgets and music.
- The `clock` block is a row: the clock on its side and the weather chip on the other, its icon
  starting 6 dp below the top of the digits, as in Fokus. `WeatherReceiver` stores new weather
  directly, and `HomeActivity`'s `weatherWatcher` refreshes the header when it arrives. See
  `Weather` for the message format.
- Built-in blocks can be moved but not removed: they're switched off in settings. Moving skips
  hidden blocks, so every move visibly does something.

Adding a widget is a chain of up to three screens (picker, Android's bind permission, the widget's
own setup), each returning to `onActivityResult`. The widget id is saved in `pending_widget` while
the chain runs, in case Android recreates the activity in between.

## Favorites rows

Each favorite is a `FavRow`: icon (`IconView`, which also draws the notification dot), label and an
optional preview line. Folders use `FolderIcon`, a rounded tile with up to four of their apps' icons in a 2×2 grid.

`FavRow.onTouchEvent` is a state machine:

| State | Meaning | Becomes |
| --- | --- | --- |
| `PENDING` | Finger down, could be a tap | `SWIPE` (sideways, inward), `MENU` (held still), `DEAD` (moved any other way) |
| `SWIPE` | Row follows the finger at 60% speed | Opens the menu if released 56 dp or more out, otherwise springs back |
| `MENU` | Long-press menu is open | `DRAG` once the finger moves |
| `DRAG` | Reordering | Saves the new order on release |
| `DEAD` | Not ours (probably a scroll) | Nothing until the finger lifts |

## Alphabet and thumb picking

`AlphabetView` draws the letters and handles touches in a narrow zone along its edge (46 dp). While
a finger is down the letters bulge out in a wave: each letter moves out by
`60 dp × e^(−d² / (2 × 50 dp)²)`, where d is its distance from the finger, and grows up to 1.9×.

`ThumbPicker` takes over once the thumb moves 92 dp in from the edge, and gives back control if it
returns within 60 dp (the gap stops it flickering at the boundary). While picking it highlights the
app row nearest the thumb (or the grid cell under it), ticks the haptics on each change, and
scrolls the list 9 dp per frame while the thumb is within 64 dp of the list's top or bottom.

## Gestures

`GestureRoot` sees every touch before the views under it. It lets touches through until it
recognises a swipe: one finger moving at least 56 dp, mostly vertically (within about 30°); or two
fingers moving at least 72 dp the same way, not pinching. Then it takes over the gesture, which is
how a swipe can start on top of an app without opening it. `HomeActivity.canSwipe` can refuse: on
the home screen while the column can still scroll that way, and in the app list for anything but a
downward swipe at the very top. Double-taps are detected by the home
column's click listener. `HomeActions.runAction` carries out whichever action the gesture is set to.

## Pop-up cards

`Sheet` is the one pop-up used everywhere: app menus, folders, the long-press menu, pickers. Build
it with `title`, `row`, `action`, `text` and `divider`, then `show(anchor)`. It sits below the
pressed item, or above it if there's no room, and scrolls if it's taller than the screen. It follows
the system's light or dark mode rather than the wallpaper, since it has its own background.

## Notifications and music

- `NotifService` (a notification listener) batches changes for 120 ms, then gives `NotifStore` a
  fresh snapshot: per app and profile, newest first, without ongoing notifications or group
  summaries. The home screen listens and updates previews and dots (`syncNotifs`).
- `MediaWatcher` follows every active media session (allowed because the notification listener is
  connected), picks the one playing, and only notifies when something visible changes. `MediaView`
  draws the controls. `MediaActions` guesses the app's like and save buttons from keywords in their
  names, because Android has no standard for them.

## Insets and edges

The window draws behind the status bar, navigation bar and keyboard. `applyInsets` pads each layer
by the system's insets (the keyboard counts as bottom inset, so the list stays above it) plus the
side margins from `Look`: 52 dp on the alphabet's side (28 dp when the strip is off) and 28 dp on
the other.
