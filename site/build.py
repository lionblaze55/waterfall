#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""
Builds the website, docs/index.html, from the sources in site/src/.

    python3 site/build.py            write docs/index.html
    python3 site/build.py --check    fail if docs/index.html is out of date (tools/check.sh runs this)

Sources:
  src/Main.dc.html   the page: text, sections and layout. Edit the words here.
  src/Phone.dc.html  the phone-screen design; only its wallpaper drawings are used.
  src/icons.json     line icons for the phone mockups (48-unit SVG paths, Arcticons style).

The phone mockups are drawn by phone() below as plain HTML and CSS, so the page needs no script
and no images. Fonts are served from docs/fonts/ rather than a font service, so visiting the site
sends nothing to a third party, in keeping with the app.
"""
import html
import json
import math
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(HERE), 'docs', 'index.html')


def read(name):
    with open(os.path.join(HERE, 'src', name), encoding='utf-8') as f:
        return f.read()


IC = json.loads(read('icons.json'))
src = read('Main.dc.html')
phone_src = read('Phone.dc.html')

# Wallpaper SVG bodies, lifted from the component, as reusable symbols.
walls = {}
for name in ['dusk', 'aurora', 'forest', 'sand', 'mist']:
    m = re.search(r'<sc-if value="\{\{ w\.%s \}\}"[^>]*>\s*<svg[^>]*>(.*?)</svg>' % name, phone_src, re.S)
    walls[name] = m.group(1)

def esc(s): return html.escape(s, quote=True)

def icon(k, size=46, color='currentColor', sw='1.05'):
    return f'<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 48 48" style="color:{color};flex:none"><use href="#i-{k}" stroke-width="{sw}"></use></svg>'

def phone(screen, wall):
    light = wall not in ('sand', 'mist')
    t = '#ffffff' if light else '#101418'
    rgb = '255,255,255' if light else '16,20,24'
    acc = '#6ec6ff' if light else '#3c6d8c'
    sub = f'rgba({rgb},{"0.78" if light else "0.72"})'
    press = f'rgba({rgb},0.16)'
    shadow = '0 1px 4px rgba(0,0,0,0.35)' if light and wall != 'black' else 'none'
    scrim = 'transparent' if wall == 'black' else ('rgba(0,0,0,0.2)' if light else 'rgba(255,255,255,0.2)')
    mirrored = screen == 'simple'
    pick, grid, search, menu = screen == 'pick', screen == 'grid', screen == 'search', screen == 'menu'
    drawer = pick or grid or search
    o = []
    o.append('<div class="ph"><div class="ph-s">')
    if wall != 'black':
        o.append(f'<svg aria-hidden="true" class="ph-w" viewBox="0 0 360 780"><use href="#w-{wall}"></use></svg>')
    o.append(f'<div class="ph-l" style="background:{scrim}"></div>')
    if not drawer:
        pl, pr = (52, 18) if mirrored else (18, 52)
        align = 'right' if mirrored else 'left'
        just = 'flex-end' if mirrored else 'flex-start'
        o.append(f'<div class="ph-l ph-home" style="padding:56px {pr}px 20px {pl}px;color:{t};text-shadow:{shadow};text-align:{align}">')
        o.append('<div class="ph-clock">7:42</div>')
        bar = '<span class="ph-bar">|</span>'
        o.append(f'<div class="ph-row" style="justify-content:{just};margin-top:10px"><span>Friday, December 11</span>{bar}<span>82%</span></div>')
        o.append(f'<div class="ph-row" style="justify-content:{just}"><span>Alarm 7:30</span>{bar}<span>Team sync 10:00</span></div>')
        if screen == 'home':
            g = lambda d, extra='': f'<span class="ph-btn"><svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="{t}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">{d}</svg></span>'
            o.append(f'<div style="padding:14px 6px 0"><div style="font-size:17px;font-weight:500">Low Tide</div><div style="font-size:15px;color:{sub};margin-top:2px">Harbor Lights</div><div style="display:flex;gap:2px;margin:6px 0 0 -12px">'
                     + g('<path d="M6 5v14M18 6l-9 6 9 6z"/>') + g('<path d="M9 5v14M15 5v14"/>') + g('<path d="M18 5v14M6 6l9 6-9 6z"/>')
                     + g('<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"/>') + g('<circle cx="12" cy="12" r="8.5"/><path d="M12 8v8M8 12h8"/>') + '</div></div>')
        o.append('<div style="flex:1"></div>')
        msg = ('messages', 'Messages', True, 'Sam: Still on for 7 tonight?')
        if mirrored:
            favs = [('phone','Phone'), msg, ('browser','Browser'), ('camera','Camera'), ('music','Music'), ('maps','Maps'), ('notes','Notes'), ('calendar','Calendar'), ('podcasts','Podcasts')]
        elif menu:
            favs = [('phone','Phone'), msg, ('browser','Browser'), ('camera','Camera'), ('music','Music'), ('maps','Maps'), ('notes','Notes')]
        else:
            favs = [('phone','Phone'), msg, ('browser','Browser'), ('camera','Camera'), ('music','Music'), ('maps','Maps')]
        for f in favs:
            k, l = f[0], f[1]
            dot = len(f) > 2
            bg = press if (menu and dot) else 'transparent'
            o.append(f'<div class="ph-fav" style="flex-direction:{"row-reverse" if mirrored else "row"};background:{bg}">')
            if not mirrored:
                o.append('<div style="position:relative;width:46px;height:46px;flex:none">' + icon(k, color=t)
                         + (f'<span class="ph-dot" style="background:{acc}"></span>' if dot else '') + '</div>')
            o.append(f'<div style="min-width:0;flex:1"><div style="font-size:23px;line-height:1.2">{l}</div>'
                     + (f'<div class="ph-prev" style="color:{sub}">{esc(f[3])}</div>' if dot else '') + '</div></div>')
        o.append('<div style="flex:0.8"></div></div>')
    else:
        o.append(f'<div class="ph-l" style="padding:52px 52px 0 20px;color:{t};text-shadow:{shadow}">')
        q = '80+15%' if search else 'Search apps'
        qc = t if search else f'rgba({rgb},0.55)'
        o.append(f'<div class="ph-box" style="background:rgba({rgb},0.13)"><svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="{sub}" stroke-width="1.8" stroke-linecap="round"><circle cx="10.5" cy="10.5" r="6"/><path d="M15 15l4.5 4.5"/></svg>'
                 f'<span style="flex:1;padding:0 6px 0 10px;font-size:16px;color:{qc}">{q}</span><span class="ph-btn" style="width:42px"><svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="{sub}" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg></span></div>')
        hdr = lambda c: f'<div class="ph-hdr" style="color:{acc}">{c}</div>'
        rowf = lambda k, l, hi=False: f'<div class="ph-item" style="background:{press if hi else "transparent"}">{icon(k, color=t)}<span style="font-size:20px">{l}</span></div>'
        if pick:
            o.append('<div style="padding-top:12px">' + hdr('M') + rowf('maps','Maps') + rowf('messages','Messages') + rowf('music','Music') + hdr('N') + rowf('notes','Notes',True)
                     + hdr('P') + rowf('passwords','Passwords') + rowf('phone','Phone') + rowf('podcasts','Podcasts') + hdr('R') + rowf('recorder','Recorder') + '</div>')
        if grid:
            secs = [('A',[('store','App store')]),('B',[('books','Books'),('browser','Browser')]),('C',[('calculator','Calculator'),('calendar','Calendar'),('camera','Camera'),('clock','Clock'),('contacts','Contacts')]),('F',[('files','Files')]),('G',[('gallery','Gallery')]),('M',[('mail','Mail'),('maps','Maps'),('messages','Messages'),('music','Music')])]
            o.append('<div style="padding-top:10px">')
            for c, apps in secs:
                o.append(f'<div class="ph-hdr" style="color:{acc};height:auto;padding:6px 10px 2px">{c}</div><div class="ph-grid">'
                         + ''.join(f'<div class="ph-cell">{icon(k, color=t)}<span style="font-size:13px">{l}</span></div>' for k, l in apps) + '</div>')
            o.append('</div>')
        if search:
            o.append(f'<div style="padding-top:12px"><div class="ph-item">{icon("calculator", color=t)}<div><div style="font-size:20px">= 92</div><div style="font-size:14px;color:{sub};margin-top:2px">80+15%  ·  tap to copy</div></div></div>'
                     f'<div class="ph-item">{icon("browser", color=t)}<span style="font-size:20px">Search the web for “80+15%”</span></div></div>')
        o.append('</div>')
    if search:
        def key(c, grow=1, dark=False, size=20):
            return f'<span class="ph-key" style="flex:{grow};background:{"#2b2d31" if dark else "#3c4043"};font-size:{size}px">{c}</span>'
        rows = [(0, [key(c) for c in 'qwertyuiop']), (16, [key(c) for c in 'asdfghjkl']),
                (0, [key('⇧', 1.5, True, 18)] + [key(c) for c in 'zxcvbnm'] + [key('⌫', 1.5, True, 18)]),
                (0, [key('?123', 1.5, True, 14), key(',', 1, True), key('', 5), key('.', 1, True), key('Go', 1.5, False, 15)])]
        o.append('<div class="ph-kb" aria-hidden="true">' + ''.join(f'<div style="display:flex;gap:5px;padding:0 {p}px">{"".join(ks)}</div>' for p, ks in rows) + '</div>')
    # Alphabet strip with the app's real wave: amp 60, sigma 50, letters grow up to 1.9x.
    top, step, sel, ty = 108, 25, -1, 0
    if pick: sel, ty = 13, 378; top = 378 - 13 * step
    if search: top, step = 120, 15
    o.append('<div aria-hidden="true">')
    for i, c in enumerate('ABCDEFGHIJKLMNOPQRSTUVWXYZ'):
        y = top + i * step
        g = math.exp(-0.5 * ((y - ty) / 50) ** 2) if sel >= 0 else 0
        size = 11.5 * (1 + 0.9 * g); x = 20 + 60 * g; s = i == sel
        a = 1 if s else 0.6 + 0.4 * g
        left = round(x - 12 if mirrored else 360 - x - 12)
        col = acc if s else f'rgba({rgb},{a:.2f})'
        o.append(f'<span class="ph-let" style="top:{round(y - size / 2)}px;left:{left}px;font-size:{size:.1f}px;line-height:{size:.1f}px;font-weight:{700 if s else 400};color:{col};text-shadow:{shadow}">{c}</span>')
    o.append('</div>')
    if pick:
        o.append('<div class="ph-touch"></div>')
    if menu:
        x = '<svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="rgba(16,20,24,0.55)" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>'
        n = lambda who, what: f'<div style="display:flex;align-items:center;padding:8px 12px"><div style="flex:1"><div style="font-size:16px">{who}</div><div style="font-size:14px;color:rgba(16,20,24,0.62);margin-top:2px">{what}</div></div>{x}</div>'
        line = '<div style="height:1px;background:rgba(0,0,0,0.1);margin:6px 12px"></div>'
        act = lambda s: f'<div style="font-size:16px;padding:11px 12px">{s}</div>'
        o.append('<div class="ph-l" style="background:rgba(0,0,0,0.25)"></div><div class="ph-sheet">'
                 f'<div style="display:flex;align-items:center;gap:12px;padding:10px 12px">{icon("messages", 30, "#14171a", "1.4")}<span style="font-size:17px;font-weight:500">Messages</span></div>'
                 + n('Sam', 'Still on for 7 tonight?') + n('Alex', 'Sent a photo') + line + act('New message') + act('Search conversations') + line
                 + ''.join(act(s) for s in ['Remove from favorites', 'Move to folder…', 'Rename', 'Hide from app list', 'App info']) + '</div>')
    o.append('</div></div>')
    return ''.join(o)

labels = {'pick': 'Picking an app with the thumb from the alphabet strip', 'home': 'Waterfall home screen with clock, music controls and favorites',
          'search': 'Search answering 80+15% with 92', 'menu': 'An app menu with notifications, shortcuts and options',
          'grid': 'The app list in grid mode with built-in line icons', 'simple': 'A text-only, left-handed home screen'}

def replace_import(m):
    screen, wall = m.group(1), m.group(2)
    alt = labels[screen] + ('' if screen != 'home' else f' on the {wall} wallpaper')
    return f'<div role="img" aria-label="{esc(alt)}">{phone(screen, wall)}</div>'

body = re.search(r'<x-dc>.*?</helmet>\s*(.*)</x-dc>', src, re.S).group(1)
body = re.sub(r'<dc-import name="Phone" screen="(\w+)" wall="(\w+)"[^>]*></dc-import>', replace_import, body)
assert 'dc-import' not in body and '{{' not in body

sprite = ['<svg aria-hidden="true" width="0" height="0" style="position:absolute"><defs>']
for k, d in IC.items():
    sprite.append(f'<symbol id="i-{k}" viewBox="0 0 48 48"><path d="{d}" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"/></symbol>')
for k, b in walls.items():
    sprite.append(f'<symbol id="w-{k}" viewBox="0 0 360 780">{b}</symbol>')
sprite.append('</defs></svg>')

helmet_style = re.search(r'<style>(.*?)</style>', src, re.S).group(1).strip()
favicon = "data:image/svg+xml," + "%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 108 108'%3E%3Crect width='108' height='108' rx='26' fill='%230c3547'/%3E%3Cpath d='M41 37v22M54 31v41M67 41v24' stroke-width='7' stroke-linecap='round' stroke='%238fddf5'/%3E%3C/svg%3E"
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
desc = 'A free, open-source Android launcher you can use with one hand. Your favorite apps in one list, and everything else a quick slide along the alphabet. No ads, no tracking, no internet access.'
page = f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Waterfall: a one-handed launcher for Android</title>
<meta name="description" content="{desc}">
<meta property="og:title" content="Waterfall: a one-handed launcher for Android">
<meta property="og:description" content="{desc}">
<meta property="og:type" content="website">
<meta name="theme-color" content="#0a121b">
<link rel="icon" href="{favicon}">
{preloads}
<style>
{font_faces}
{helmet_style}
html{{scroll-behavior:smooth}}
.ph{{width:380px;height:800px;box-sizing:border-box;padding:10px;border-radius:54px;background:#0b0d10;box-shadow:0 0 0 1px #2a2f36 inset,0 30px 60px rgba(4,10,18,.35);font-family:Roboto,system-ui,sans-serif;line-height:normal;text-align:left}}
.ph-s{{position:relative;width:360px;height:780px;border-radius:44px;overflow:hidden;background:#000}}
.ph-w{{position:absolute;inset:0;width:360px;height:780px}}
.ph-l{{position:absolute;inset:0;box-sizing:border-box}}
.ph-home{{display:flex;flex-direction:column}}
.ph-clock{{font-size:64px;font-weight:500;letter-spacing:-.02em;line-height:1;padding:0 6px}}
.ph-row{{display:flex;font-size:17px;font-weight:500}}.ph-row span{{padding:4px 6px}}.ph-row .ph-bar{{padding:4px 2px;font-weight:400;opacity:.45}}
.ph-btn{{width:46px;height:42px;display:flex;align-items:center;justify-content:center}}
.ph-fav{{display:flex;align-items:center;gap:16px;padding:9px 10px;border-radius:16px}}
.ph-dot{{position:absolute;top:0;right:0;width:10px;height:10px;border-radius:5px}}
.ph-prev{{font-size:14px;padding-top:3px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}}
.ph-box{{height:48px;border-radius:24px;display:flex;align-items:center;padding:0 4px 0 14px;text-shadow:none}}
.ph-hdr{{font-size:14px;font-weight:500;padding:6px 10px 4px;height:18px}}
.ph-item{{display:flex;align-items:center;gap:16px;padding:7px 10px;border-radius:16px}}
.ph-grid{{display:grid;grid-template-columns:repeat(4,minmax(0,1fr))}}
.ph-cell{{display:flex;flex-direction:column;align-items:center;gap:6px;padding:8px 0 10px}}
.ph-kb{{position:absolute;left:0;right:0;bottom:0;height:262px;background:#202124;box-sizing:border-box;padding:10px 4px 26px;display:flex;flex-direction:column;gap:8px}}
.ph-key{{height:42px;border-radius:6px;color:#e8eaed;display:flex;align-items:center;justify-content:center}}
.ph-let{{position:absolute;width:24px;text-align:center}}
.ph-touch{{position:absolute;left:196px;top:350px;width:56px;height:56px;border-radius:28px;background:rgba(255,255,255,.18);box-shadow:0 0 0 2px rgba(255,255,255,.35)}}
.ph-sheet{{position:absolute;left:16px;right:16px;top:196px;background:rgba(255,255,255,.98);border-radius:24px;padding:8px;box-shadow:0 12px 32px rgba(0,0,0,.22);color:#14171a}}
</style>
</head>
<body>
{"".join(sprite)}
{body.strip()}
</body>
</html>
'''

if '--check' in sys.argv[1:]:
    with open(OUT, encoding='utf-8') as f:
        if f.read() != page:
            sys.exit('docs/index.html is out of date: run python3 site/build.py')
    print('docs/index.html is up to date')
else:
    with open(OUT, 'w', encoding='utf-8') as f:
        f.write(page)
    print(f'wrote docs/index.html ({len(page):,} bytes)')
