# The Waterfall website

The site is served by GitHub Pages from `docs/`. The HTML there is generated: the front page and
the download page from the files here, and the wiki and changelog from the same Markdown you read on
GitHub. Edit those, then run (it needs `python3-markdown`):

```sh
python3 site/build.py
```

`tools/check.sh` fails if any page is out of date, so run it after changing the wiki or changelog too.

## Where to change what

| To change | Edit |
| --- | --- |
| Front page: words, links, sections, title and description | `src/index.html` |
| Download page | `src/download.html`. The newest version and its notes come from `CHANGELOG.md` |
| Changelog page | `CHANGELOG.md` |
| Wiki pages | `docs/wiki/*.md`. The page list at the side is `docs/wiki/_Sidebar.md` |
| Header and footer | `src/index.html` for the front page, `src/page.html` for all the others |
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

The mockups are plain HTML and CSS drawn by `build.py`, so the front page loads no scripts or images.

## Checking a change

Open `docs/index.html` in a browser after building. Opening `src/index.html` directly also works
for checking words and styles, but the phones are empty there, because `build.py` draws them.
