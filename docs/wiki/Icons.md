# Icons

## Icons or text only

Settings → Look → **Show app icons**. With icons off, Waterfall shows names only and doesn't load
icons at all, which saves memory on older phones.

## Size and style

- **Icon size**: small, medium or large.
- **Icon style**:
  - *Original*: each app's own icon.
  - *Greyscale*: the app's own icon without colour.
  - *Themed outlines* (Android 13+): the single-colour icon apps provide for themed icons, in
    your text colour. Apps that don't provide one show their own icon in grey.

## Built-in Arcticons

Waterfall includes the whole [Arcticons](https://github.com/Arcticons-Team/Arcticons) line-icon
set, so you don't need to install an icon pack app. Choose Settings → Look → Icon pack →
**Arcticons (built in)**. The icons are drawn as vectors in your text colour, so they stay sharp
at any size and match light and dark wallpapers.

**Draw missing icons** (on by default): apps Arcticons doesn't have an icon for get one traced
from their own icon in the same thin-line style. The result is automatic and not always perfect.
Turn the switch off to show those apps' own icons in grey instead.

Arcticons is made by Arcticons-Team and contributors and licensed CC BY-SA 4.0. If you want an
icon added to Arcticons itself, ask the Arcticons project (not Waterfall); the next Waterfall
release that updates its copy will include it.

## Other icon packs

Waterfall reads icon packs in the common `appfilter.xml` format used by most packs made for
Nova, ADW and similar launchers. Install the pack, then choose it in Settings → Look → Icon pack.
Waterfall supports:

- the pack's icon for each app;
- the pack's generated icons for apps it doesn't cover (its own background, mask and scale);
- daily calendar icons that show today's date.

## Icons look out of date

Icons are saved after they are first drawn so that start-up stays fast. When an app is installed,
updated or removed, its saved icon is dropped and redrawn, and changing any icon setting starts a
fresh set. If an icon still looks wrong, switching the icon style or icon pack and back redraws
every icon.
