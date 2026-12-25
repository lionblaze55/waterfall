# How icons work

Icons are the slowest thing a launcher draws, so Waterfall makes each one once, off the main thread,
and keeps it in two caches. This page covers `IconCache`, `IconDiskCache`, `IconPack`,
`ArcticonsPack` and `LineArt`. For the person-facing side see [[Icons]].

## From request to screen

1. A row calls `IconCache.bind(view, app)`. The view is tagged with the icon's key (`keyOf`: the
   app's key, plus `#paused` for a paused work app), so a recycled row can tell a late result is
   no longer its own.
2. **Memory:** an `LruCache` of finished bitmaps, 32 MB (about 250 to 400 icons, a whole app list),
   but never more than an eighth of the memory Android allows Waterfall; 6 MB in animation-free
   mode. It shrinks or empties when Android asks apps to free memory (`IconCache.trim`), so the
   launcher stays small enough not to be killed. A hit is shown at once.
3. **In flight:** if the same icon is already being made, the new request joins its waiting list
   instead of starting a second job.
4. **Disk:** on the background thread, `IconDiskCache.get` looks for a saved PNG.
5. **Draw:** on a miss, `renderLines` (built-in Arcticons) or `render` (everything else) draws it,
   and `IconDiskCache.put` saves it. Calendar icons change daily, so they are never saved to disk.
6. Back on the main thread the bitmap goes into memory and to every waiting callback, each of which
   checks its view's tag before setting it.
   A view being reloaded with the same icon keeps showing the old one until then, so icons never
   flicker when the cache is reset.

Icons are drawn once at the largest size (46 dp) and scaled down for smaller settings.

### When cached icons are thrown away

- **The icon setup changes** (size, style, pack, or colour for tinted styles): `configure` clears
  the memory cache, and `IconDiskCache.use` moves to a new folder named after a hash of the setup,
  deleting the old one. A change of setup can never show stale icons.
- **An app is installed, updated or removed:** `forgetPackage` drops its saved icons; if that app
  is the icon pack in use, every saved icon goes.
- **The day changes:** `checkDay`, called when the home screen comes back, triggers a rebuild so
  calendar icons show the new date.
- **Android is short of memory:** `IconCache.trim` shrinks or empties the memory cache; the disk
  cache stays.

## Drawing an ordinary icon (`render`)

The first source that gives a result wins:

1. the icon pack's own drawing for this app (`IconPack.iconFor`);
2. the pack's generated version of the app's icon, if the pack has `iconback`, `iconmask` or
   `scale` (`IconPack.canGenerate`): the app's icon shrunk by the pack's scale, cut by its mask and
   placed on its background;
3. with the themed style on Android 13 or newer, the app's monochrome layer, tinted in the text
   colour; apps without one get their own icon in grey;
4. the app's icon with the system's work badge;
5. the plain icon, then Android's default icon.

The gray style removes the colour afterwards. A paused work app's icon is greyed and half
transparent (`faded`). Icons are decoded one density step sharper than the screen (at most 640 dpi)
so scaling stays crisp, except in animation-free mode.

## Icon packs (`IconPack`)

Packs use the `appfilter.xml` format from ADW and Nova. `IconPack.load` reads it from the pack app's
resources in the background (from `res/xml`, `res/raw` or the pack's assets):

- `<item component="ComponentInfo{package/activity}" drawable="name"/>` maps apps to drawables.
- `<calendar component=… prefix="cal_"/>` means "`cal_` plus the day of the month".
- `<iconback>`, `<iconmask>`, `<iconupon>` and `<scale>` describe generated icons for apps the
  pack doesn't cover.

If the person switches packs again before loading finishes, the result is thrown away.

## Built-in Arcticons (`ArcticonsPack`)

The [Arcticons](https://github.com/Arcticons-Team/Arcticons) line icons (CC BY-SA 4.0) ship inside
the APK, converted by `tools/arcticons/build_assets.py`:

- `assets/arcticons/icons.bin` holds every icon as compact vector data;
- `assets/arcticons/appfilter.txt.gz` maps `package/activity` to an icon name, one per line; a name
  starting with `@` is a calendar family;
- `assets/arcticons/SOURCE.txt` records the upstream commit and licence.

### The ARC2 format

`icons.bin` is big-endian:

| Part | Contents |
| --- | --- |
| Header (12 bytes) | `"ARC2"`, icon count, offset of the names block |
| Table (14 bytes per icon) | name offset (4), name length (2), data offset (4), data length (4); sorted by name bytes |
| Names | UTF-8, no separators |
| Icon data | number of shapes; per shape: flags (1 stroke, 2 fill), stroke width × 16, number of operations, then each operation (0 move, 1 line, 2 quad, 3 cubic, 4 close) and its points |

Coordinates are in sixteenths of the 48-unit icon box. Each one is stored as the difference from the
previous coordinate on the same axis, zigzag-encoded (0, −1, 1, −2, 2 become 0, 1, 2, 3, 4) as a
varint, so most take one byte.

### Why it costs little memory

- The file is **memory-mapped** straight out of the APK rather than read into the heap. This only
  works because the build stores it uncompressed (`noCompress` in `app/build.gradle.kts`); a
  compressed asset can't be mapped. Don't remove that line.
- The name table is **binary-searched** on raw bytes, so nothing is decoded until a match.
- Only the appfilter lines for **installed apps** are kept: a few hundred entries instead of about
  50,000. The first icon seen for a package doubles as its fallback for activities not listed.

`ArcticonsPack.draw` decodes one icon and draws it with the text colour: fills first, then strokes
with round caps and joins, at the width stored for each shape.

### Apps Arcticons doesn't cover

With "Draw missing icons" on, `ArcticonsPack.generate` traces a line icon from the app's own icon;
otherwise the app's icon is shown in grey so it doesn't clash. It traces the cleanest source it can
find: the monochrome layer, else the adaptive foreground without its plate, else the whole icon.
The source is drawn at 128 px (96 px in animation-free mode), traced by `LineArt`, and fitted into
the same 37-unit content area real Arcticons use.

## Line tracing (`LineArt`)

Plain Java on an ARGB pixel array, so it runs in the off-device tests (`LineArtTest`). `trace`:

1. **Segment** (`segment`): pixels at least half opaque are ink. A monochrome source is one region;
   a colour icon is split into up to four colours with k-means on hue and saturation (brightness
   counts little, so a shaded plate stays one region while white details on it stay apart). Tiny
   specks and anti-aliasing fringes are cleaned away with a majority filter (`cleanup`). A large plate is treated as background, but its outline is
   kept, because it's part of the icon's identity.
2. **Split** each colour into connected pieces with a flood fill.
3. **Thin straight pieces** become a single centre line (`barLine`).
4. **Everything else** is outlined with marching squares (`contours`), simplified with
   Ramer–Douglas–Peucker (`simplify`), and softened with a round of Chaikin corner cutting
   (`smooth`). Outlines shorter than about a tenth of the icon are dropped.
5. **Keep the 24 longest lines**: Arcticons are sparse, and a busy trace looks wrong next to them.

## Updating Arcticons

See [[Common changes]].
