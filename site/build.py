#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""
Builds the website into docs/: the front page from site/src/, and the wiki, changelog and download
pages from the repo's Markdown (see pages.py).

    python3 site/build.py            write the pages
    python3 site/build.py --check    fail if any page is out of date (tools/check.sh runs this)

Sources (see site/README.md):
  src/index.html       the page: words, sections, links. <phone> tags mark the phone mockups.
  src/style.css        how it looks.
  src/wallpapers/      the mockups' wallpapers, one SVG each.
  src/icons.json       line icons for the mockups (48-unit SVG paths, Arcticons style).
  src/favicon.svg      the tab icon.

This script only puts them together: it puts the stylesheet and fonts inside the front page, so it
loads in one go, and draws each <phone> tag with phone() below, as plain HTML and CSS, so the page needs
no script and no images. Fonts are served from docs/fonts/ rather than a font service, so visiting
the site sends nothing to a third party, in keeping with the app.
"""
import html
import json
import math
import os
import re
import sys

from pages import pages

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(HERE), 'docs', 'index.html')


def read(name):
    with open(os.path.join(HERE, 'src', name), encoding='utf-8') as f:
        return f.read()


IC = json.loads(read('icons.json'))
src = read('index.html')

# Wallpapers: the inside of each src/wallpapers/<name>.svg, reused as a symbol. "black" has no file:
# it is a plain black screen.
walls = {}
for file in sorted(os.listdir(os.path.join(HERE, 'src', 'wallpapers'))):
    if file.endswith('.svg'):
        svg = read(os.path.join('wallpapers', file))
        walls[file[:-4]] = re.search(r'<svg[^>]*>(.*)</svg>', svg, re.S).group(1).strip()

def esc(s):
    return html.escape(s, quote=True)


def icon(name, size=46, color='currentColor', stroke='1.05'):
    """An app icon from icons.json, drawn from its symbol in the sprite."""
    return (f'<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 48 48" '
            f'style="color:{color};flex:none"><use href="#i-{name}" stroke-width="{stroke}"></use></svg>')


def glyph(path, color, size=22, stroke='1.8'):
    """A small line symbol on a 24 x 24 grid (play, close, search...)."""
    return (f'<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" '
            f'stroke="{color}" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round">{path}</svg>')


class Colours:
    """
    The colours Waterfall itself would pick on this wallpaper: light text on dark wallpapers, dark
    text on the light ones (sand and mist), each with a faint dim behind it.
    """

    def __init__(self, wall):
        light = wall not in ('sand', 'mist')
        self.text = '#ffffff' if light else '#101418'
        self.rgb = '255,255,255' if light else '16,20,24'  # the text colour, for rgba()
        self.accent = '#6ec6ff' if light else '#3c6d8c'
        self.sub = f'rgba({self.rgb},{"0.78" if light else "0.72"})'
        self.pressed = f'rgba({self.rgb},0.16)'
        self.shadow = '0 1px 4px rgba(0,0,0,0.35)' if light and wall != 'black' else 'none'
        self.dim = 'transparent' if wall == 'black' else ('rgba(0,0,0,0.2)' if light else 'rgba(255,255,255,0.2)')


def phone(screen, wall):
    """One phone mockup, 380 x 800 px, as HTML: the screen named by `screen` on wallpaper `wall`."""
    c = Colours(wall)
    out = ['<div class="ph"><div class="ph-s">']
    if wall != 'black':
        out.append(f'<svg aria-hidden="true" class="ph-w" viewBox="0 0 360 780"><use href="#w-{wall}"></use></svg>')
    out.append(f'<div class="ph-l" style="background:{c.dim}"></div>')
    if screen in ('pick', 'grid', 'search'):
        out.append(app_list(screen, c))
    else:
        out.append(home_screen(screen, c))
    if screen == 'search':
        out.append(keyboard())
    out.append(alphabet(screen, c))
    if screen == 'pick':
        out.append('<div class="ph-touch"></div>')  # the thumb
    if screen == 'menu':
        out.append(app_menu())
    out.append('</div></div>')
    return ''.join(out)


def home_screen(screen, c):
    """Clock, date and glance rows, music (on 'home'), then the favorites lower down."""
    mirrored = screen == 'simple'  # the left-handed, text-only home screen
    menu = screen == 'menu'
    pad_left, pad_right = (52, 18) if mirrored else (18, 52)  # 52: room for the alphabet strip
    align = 'right' if mirrored else 'left'
    justify = 'flex-end' if mirrored else 'flex-start'
    out = [f'<div class="ph-l ph-home" style="padding:56px {pad_right}px 20px {pad_left}px;color:{c.text};'
           f'text-shadow:{c.shadow};text-align:{align}">',
           '<div class="ph-clock">7:42</div>']
    bar = '<span class="ph-bar">|</span>'
    out.append(f'<div class="ph-row" style="justify-content:{justify};margin-top:10px">'
               f'<span>Friday, December 11</span>{bar}<span>82%</span></div>')
    out.append(f'<div class="ph-row" style="justify-content:{justify}">'
               f'<span>Alarm 7:30</span>{bar}<span>Team sync 10:00</span></div>')
    if screen == 'home':
        out.append(music(c))
    out.append('<div style="flex:1"></div>')  # pushes the favorites down, as in the app

    message = ('messages', 'Messages', 'Sam: Still on for 7 tonight?')
    favorites = [('phone', 'Phone'), message, ('browser', 'Browser'), ('camera', 'Camera'),
                 ('music', 'Music'), ('maps', 'Maps')]
    if menu:
        favorites += [('notes', 'Notes')]
    if mirrored:
        favorites += [('notes', 'Notes'), ('calendar', 'Calendar'), ('podcasts', 'Podcasts')]
    for fav in favorites:
        name, label = fav[0], fav[1]
        preview = fav[2] if len(fav) > 2 else None  # a notification under the name
        background = c.pressed if (menu and preview) else 'transparent'  # the one whose menu is open
        out.append(f'<div class="ph-fav" style="flex-direction:{"row-reverse" if mirrored else "row"};'
                   f'background:{background}">')
        if not mirrored:  # the text-only screen has no icons
            dot = f'<span class="ph-dot" style="background:{c.accent}"></span>' if preview else ''
            out.append('<div style="position:relative;width:46px;height:46px;flex:none">'
                       + icon(name, color=c.text) + dot + '</div>')
        under = f'<div class="ph-prev" style="color:{c.sub}">{esc(preview)}</div>' if preview else ''
        out.append(f'<div style="min-width:0;flex:1"><div style="font-size:23px;line-height:1.2">{label}</div>'
                   + under + '</div></div>')
    out.append('<div style="flex:0.8"></div></div>')
    return ''.join(out)


def music(c):
    """The now-playing block: title, artist and five buttons (previous, pause, next, like, save)."""
    def button(path):
        return f'<span class="ph-btn">{glyph(path, c.text)}</span>'
    buttons = [
        '<path d="M6 5v14M18 6l-9 6 9 6z"/>',
        '<path d="M9 5v14M15 5v14"/>',
        '<path d="M18 5v14M6 6l9 6-9 6z"/>',
        '<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"/>',
        '<circle cx="12" cy="12" r="8.5"/><path d="M12 8v8M8 12h8"/>',
    ]
    return ('<div style="padding:14px 6px 0"><div style="font-size:17px;font-weight:500">Low Tide</div>'
            f'<div style="font-size:15px;color:{c.sub};margin-top:2px">Harbor Lights</div>'
            '<div style="display:flex;gap:2px;margin:6px 0 0 -12px">'
            + ''.join(button(p) for p in buttons) + '</div></div>')


def app_list(screen, c):
    """The search box and app list: as a list ('pick'), a grid ('grid') or search results ('search')."""
    search = screen == 'search'
    out = [f'<div class="ph-l" style="padding:52px 52px 0 20px;color:{c.text};text-shadow:{c.shadow}">']
    query = '80+15%' if search else 'Search apps'
    query_colour = c.text if search else f'rgba({c.rgb},0.55)'
    magnifier = ('<svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" '
                 f'stroke="{c.sub}" stroke-width="1.8" stroke-linecap="round">'
                 '<circle cx="10.5" cy="10.5" r="6"/><path d="M15 15l4.5 4.5"/></svg>')
    close = ('<svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" '
             f'stroke="{c.sub}" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>')
    out.append(f'<div class="ph-box" style="background:rgba({c.rgb},0.13)">{magnifier}'
               f'<span style="flex:1;padding:0 6px 0 10px;font-size:16px;color:{query_colour}">{query}</span>'
               f'<span class="ph-btn" style="width:42px">{close}</span></div>')

    def header(letter):
        return f'<div class="ph-hdr" style="color:{c.accent}">{letter}</div>'

    def row(name, label, highlighted=False):
        return (f'<div class="ph-item" style="background:{c.pressed if highlighted else "transparent"}">'
                f'{icon(name, color=c.text)}<span style="font-size:20px">{label}</span></div>')

    if screen == 'pick':  # Notes is highlighted under the thumb
        out.append('<div style="padding-top:12px">'
                   + header('M') + row('maps', 'Maps') + row('messages', 'Messages') + row('music', 'Music')
                   + header('N') + row('notes', 'Notes', True)
                   + header('P') + row('passwords', 'Passwords') + row('phone', 'Phone') + row('podcasts', 'Podcasts')
                   + header('R') + row('recorder', 'Recorder') + '</div>')
    if screen == 'grid':
        sections = [
            ('A', [('store', 'App store')]),
            ('B', [('books', 'Books'), ('browser', 'Browser')]),
            ('C', [('calculator', 'Calculator'), ('calendar', 'Calendar'), ('camera', 'Camera'),
                   ('clock', 'Clock'), ('contacts', 'Contacts')]),
            ('F', [('files', 'Files')]),
            ('G', [('gallery', 'Gallery')]),
            ('M', [('mail', 'Mail'), ('maps', 'Maps'), ('messages', 'Messages'), ('music', 'Music')]),
        ]
        out.append('<div style="padding-top:10px">')
        for letter, apps in sections:
            cells = ''.join(f'<div class="ph-cell">{icon(name, color=c.text)}'
                            f'<span style="font-size:13px">{label}</span></div>' for name, label in apps)
            out.append(f'<div class="ph-hdr" style="color:{c.accent};height:auto;padding:6px 10px 2px">{letter}</div>'
                       f'<div class="ph-grid">{cells}</div>')
        out.append('</div>')
    if search:  # a sum answered, then the web search
        out.append(f'<div style="padding-top:12px"><div class="ph-item">{icon("calculator", color=c.text)}'
                   f'<div><div style="font-size:20px">= 92</div>'
                   f'<div style="font-size:14px;color:{c.sub};margin-top:2px">80+15%  ·  tap to copy</div></div></div>'
                   f'<div class="ph-item">{icon("browser", color=c.text)}'
                   '<span style="font-size:20px">Search the web for “80+15%”</span></div></div>')
    out.append('</div>')
    return ''.join(out)


def keyboard():
    """A plain keyboard, as on the search screen."""
    def key(label, width=1, dark=False, size=20):
        return (f'<span class="ph-key" style="flex:{width};background:{"#2b2d31" if dark else "#3c4043"};'
                f'font-size:{size}px">{label}</span>')
    rows = [  # (side padding, keys)
        (0, [key(k) for k in 'qwertyuiop']),
        (16, [key(k) for k in 'asdfghjkl']),
        (0, [key('⇧', 1.5, True, 18)] + [key(k) for k in 'zxcvbnm'] + [key('⌫', 1.5, True, 18)]),
        (0, [key('?123', 1.5, True, 14), key(',', 1, True), key('', 5), key('.', 1, True), key('Go', 1.5, False, 15)]),
    ]
    return ('<div class="ph-kb" aria-hidden="true">'
            + ''.join(f'<div style="display:flex;gap:5px;padding:0 {pad}px">{"".join(keys)}</div>'
                      for pad, keys in rows)
            + '</div>')


def alphabet(screen, c):
    """
    The alphabet strip at the edge. On 'pick' the thumb is on N and the letters bulge around it
    with the app's real wave (AlphabetView: out by 60 px at most, spread 50 px, letters up to 1.9
    times their size).
    """
    mirrored = screen == 'simple'
    top, step, selected, thumb_y = 108, 25, -1, 0
    if screen == 'pick':
        selected, thumb_y = 13, 378
        top = 378 - 13 * step
    if screen == 'search':  # squeezed above the keyboard
        top, step = 120, 15
    out = ['<div aria-hidden="true">']
    for i, letter in enumerate('ABCDEFGHIJKLMNOPQRSTUVWXYZ'):
        y = top + i * step
        wave = math.exp(-0.5 * ((y - thumb_y) / 50) ** 2) if selected >= 0 else 0
        size = 11.5 * (1 + 0.9 * wave)
        x = 20 + 60 * wave  # distance in from the edge
        is_selected = i == selected
        alpha = 1 if is_selected else 0.6 + 0.4 * wave
        left = round(x - 12 if mirrored else 360 - x - 12)
        colour = c.accent if is_selected else f'rgba({c.rgb},{alpha:.2f})'
        out.append(f'<span class="ph-let" style="top:{round(y - size / 2)}px;left:{left}px;font-size:{size:.1f}px;'
                   f'line-height:{size:.1f}px;font-weight:{700 if is_selected else 400};color:{colour};'
                   f'text-shadow:{c.shadow}">{letter}</span>')
    out.append('</div>')
    return ''.join(out)


def app_menu():
    """The long-press menu for Messages: two notifications, two shortcuts, then the app actions."""
    close = ('<svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" '
             'stroke="rgba(16,20,24,0.55)" stroke-width="1.8" stroke-linecap="round">'
             '<path d="M6 6l12 12M18 6L6 18"/></svg>')

    def notification(who, what):
        return ('<div style="display:flex;align-items:center;padding:8px 12px"><div style="flex:1">'
                f'<div style="font-size:16px">{who}</div>'
                f'<div style="font-size:14px;color:rgba(16,20,24,0.62);margin-top:2px">{what}</div></div>{close}</div>')

    def action(label):
        return f'<div style="font-size:16px;padding:11px 12px">{label}</div>'

    line = '<div style="height:1px;background:rgba(0,0,0,0.1);margin:6px 12px"></div>'
    title = ('<div style="display:flex;align-items:center;gap:12px;padding:10px 12px">'
             f'{icon("messages", 30, "#14171a", "1.4")}'
             '<span style="font-size:17px;font-weight:500">Messages</span></div>')
    actions = ['Remove from favorites', 'Move to folder…', 'Rename', 'Hide from app list', 'App info']
    return ('<div class="ph-l" style="background:rgba(0,0,0,0.25)"></div><div class="ph-sheet">' + title
            + notification('Sam', 'Still on for 7 tonight?') + notification('Alex', 'Sent a photo') + line
            + action('New message') + action('Search conversations') + line
            + ''.join(action(a) for a in actions) + '</div>')


# Alt text for each screen, for screen readers.
labels = {
    'pick': 'Picking an app with the thumb from the alphabet strip',
    'home': 'Waterfall home screen with clock, music controls and favorites',
    'search': 'Search answering 80+15% with 92',
    'menu': 'An app menu with notifications, shortcuts and options',
    'grid': 'The app list in grid mode with built-in line icons',
    'simple': 'A text-only, left-handed home screen',
}

SIZES = ('large', 'medium', 'small', 'tiny')  # frame classes in style.css: .phone-large etc.


def expand_phone(m):
    """<phone screen="home" wall="dusk" size="medium" class="..."></phone> -> the drawn phone."""
    attrs = dict(re.findall(r'(\w+)="([^"]*)"', m.group(1)))
    screen, wall, size = attrs['screen'], attrs['wall'], attrs['size']
    assert screen in labels, f'unknown phone screen "{screen}"; one of {sorted(labels)}'
    assert wall in walls or wall == 'black', f'unknown wallpaper "{wall}"; add src/wallpapers/{wall}.svg'
    assert size in SIZES, f'unknown phone size "{size}"; one of {SIZES}'
    alt = labels[screen] + ('' if screen != 'home' else f' on the {wall} wallpaper')
    classes = ' '.join(['phone-frame', 'phone-' + size] + attrs.get('class', '').split())
    return (f'<div class="{classes}"><div class="phone-scale"><div role="img" aria-label="{esc(alt)}">'
            f'{phone(screen, wall)}</div></div></div>')


# Icons and wallpapers once, as symbols the phones refer to, instead of a copy in every phone.
sprite = ['<svg aria-hidden="true" width="0" height="0" style="position:absolute"><defs>']
for k, d in IC.items():
    sprite.append(f'<symbol id="i-{k}" viewBox="0 0 48 48"><path d="{d}" fill="none" stroke="currentColor" '
                  f'stroke-linecap="round" stroke-linejoin="round"/></symbol>')
for k, b in walls.items():
    sprite.append(f'<symbol id="w-{k}" viewBox="0 0 360 780">{b}</symbol>')
sprite.append('</defs></svg>')

# Self-hosted variable fonts (Latin, every weight in one file each), from Fontsource. The
# unicode-range matches Google Fonts' Latin subset, so other characters fall back the same way.
FONTS = [('Space Grotesk', 'space-grotesk'), ('Inter', 'inter'), ('Roboto', 'roboto')]
LATIN = ('U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+0304,U+0308,U+0329,'
         'U+2000-206F,U+20AC,U+2122,U+2191,U+2193,U+2212,U+2215,U+FEFF,U+FFFD')
font_faces = '\n'.join(
    f"@font-face{{font-family:'{family}';font-style:normal;font-display:swap;font-weight:100 900;"
    f"src:url(fonts/{file}.woff2) format('woff2');unicode-range:{LATIN}}}" for family, file in FONTS)
# All three are used in the first screenful (heading, text, phone), so fetch them straight away.
preloads = '\n'.join(f'<link rel="preload" href="fonts/{file}.woff2" as="font" type="font/woff2" crossorigin>'
                      for _, file in FONTS)

page = re.sub(r'<!--.*?-->\s*', '', src, flags=re.S)  # comments are for editors, not visitors
link = '<link rel="stylesheet" href="style.css">'
assert link in page, 'src/index.html must link style.css'
page = re.sub(r'<phone\b([^>]*)></phone>', expand_phone, page)
assert '<phone' not in page, 'a <phone> tag must be written as <phone ...></phone>'
page = page.replace(link, f'{preloads}\n<style>\n{font_faces}\n{read("style.css")}</style>')
page = page.replace('<body>', '<body>\n' + ''.join(sprite), 1)

DOCS = os.path.dirname(OUT)
outputs = {
    'index.html': page,
    'favicon.svg': read('favicon.svg'),
    'style.css': f'{font_faces}\n{read("style.css")}',
    '.nojekyll': '',  # tells GitHub Pages to serve the files as they are
}
outputs.update(pages())
# Pages whose Markdown was renamed or removed.
stale = [f for f in os.listdir(os.path.join(DOCS, 'wiki')) if f.endswith('.html') and 'wiki/' + f not in outputs]
if '--check' in sys.argv[1:]:
    for name, text in outputs.items():
        path = os.path.join(DOCS, name)
        if not os.path.exists(path) or open(path, encoding='utf-8').read() != text:
            sys.exit(f'docs/{name} is out of date: run python3 site/build.py')
    if stale:
        sys.exit(f'docs/wiki/{stale[0]} has no Markdown page any more: run python3 site/build.py')
    print('docs/ is up to date')
else:
    for name in stale:
        os.remove(os.path.join(DOCS, 'wiki', name))
    for name, text in outputs.items():
        with open(os.path.join(DOCS, name), 'w', encoding='utf-8') as f:
            f.write(text)
    print(f'wrote {len(outputs)} files into docs/')
