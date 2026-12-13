# The Waterfall website

The site is one page, `docs/index.html`, served by GitHub Pages. It is generated from the files
here, so edit these and then run:

```sh
python3 site/build.py
```

`tools/check.sh` fails if `docs/index.html` is out of date with these files.

## Where to change what

| To change | Edit |
| --- | --- |
| Words, links, sections, the page title and description | `src/index.html` |
| Colours, fonts, sizes, spacing | `src/style.css`. Colours and fonts are variables at the top |
| Which phone mockup appears where | the `<phone>` tags in `src/index.html` |
| What the phone mockups show | `phone()` in `build.py` |
| A wallpaper in the mockups | `src/wallpapers/<name>.svg`, 360 × 780 |
| The icons inside the mockups | `src/icons.json` (Arcticons-style paths on a 48 × 48 grid) |
| The tab icon | `src/favicon.svg` |
| The fonts | `docs/fonts/`, credited in `NOTICE.md` |

## Phone mockups

A tag like this draws a phone:

```html
<phone screen="search" wall="aurora" size="medium"></phone>
```

- `screen`: `home`, `search`, `pick` (picking an app with the thumb), `grid`, `menu` (an app's
  menu) or `simple` (a text-only, left-handed home screen).
- `wall`: a file name from `src/wallpapers/` without `.svg`, or `black`.
- `size`: `large`, `medium`, `small` or `tiny`. The sizes are defined under "Phone mockups" in
  `style.css`.
- `class="..."` adds classes to the phone's frame, for placing it (see the hero phones).

The mockups are plain HTML and CSS drawn by `build.py`, so the page loads no scripts or images.

## Checking a change

Open `docs/index.html` in a browser after building. Opening `src/index.html` directly also works
for checking words and styles, but the phones are empty there, because `build.py` draws them.
