# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""
The website's other pages, made from Markdown that already exists in the repo. build.py calls
pages() and writes the result into docs/.

    download.html    src/download.html, with the newest version's notes from CHANGELOG.md
    changelog.html   CHANGELOG.md
    wiki/*.html      docs/wiki/*.md (Home.md becomes wiki/index.html). The list down the side is
                     docs/wiki/_Sidebar.md

Every page is src/page.html (header, footer) with {{body}} filled in. Needs python3-markdown.
"""
import html
import os
import re

import markdown

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
REPO = 'https://github.com/lionblaze55/waterfall'


def read(*path):
    with open(os.path.join(ROOT, *path), encoding='utf-8') as f:
        return f.read()


def source(name):
    """A file from site/src/, without the comments, which are for editors rather than visitors."""
    return re.sub(r'<!--.*?-->\s*', '', read('site', 'src', name), flags=re.S)


def deepen(text):
    """
    Prepares what belongs to a list item (sub-lists and code examples under a numbered step) for
    python3-markdown. GitHub lines it up with the item's text, 2 or 3 spaces in. python3-markdown wants
    4, an empty line before it, and code marked by 4 more spaces instead of by ``` lines.
    """
    out, fence = [], None
    item = 0  # how far in the text of the current list item starts, or 0 outside a list
    nested = False  # whether that item has a sub-list or code
    for line in text.split('\n'):
        indent = len(line) - len(line.lstrip())
        marker = re.match(r'(\d+\. |- )', line)
        if fence is None and marker:
            if nested:
                out.append('')  # or the next item would join the sub-list
            item, nested = len(marker.group(1)), False
        elif fence is None and line and indent == 0:
            item, nested = 0, False
        if fence is None and (not item or not line or indent < item):
            out.append(line)
            # A ``` block outside a list is left alone, whatever it contains.
            if line.startswith('```'):
                fence = 'plain'
        elif fence == 'plain':
            out.append(line)
            if line.startswith('```'):
                fence = None
        elif line.strip().startswith('```'):
            out.append('')
            nested = True
            fence = None if fence == 'code' else 'code'
        elif fence == 'code':
            out.append(' ' * 8 + line[item:] if line else '')
        else:
            if line[item:].startswith('- ') and not nested:
                out.append('')
                nested = True
            out.append(' ' * 4 + line[item:])
    return '\n'.join(out)


def to_html(text):
    """Markdown to HTML. Headings get ids, so links like Settings.html#backup work."""
    text = deepen(text)
    # GitHub starts a list right under a line of text; this converter wants an empty line between.
    text = re.sub(r'^((?!\s*[-|#]|\s*\d+\. | ).+)\n(?=(- |1\. ))', r'\1\n\n', text, flags=re.M)
    out = markdown.markdown(text, extensions=['tables', 'fenced_code', 'toc', 'sane_lists'])
    # Wide tables scroll sideways inside a box instead of stretching the page on phones.
    return out.replace('<table>', '<div class="table"><table>').replace('</table>', '</table></div>')


def wiki_file(title):
    """The page a wiki title lives on: "How search works" -> "How-search-works.html"."""
    name = title.strip().replace(' ', '-')
    return 'index.html' if name == 'Home' else name + '.html'


def wiki_links(text):
    """[[Page]], [[Page#section]] and [[words|Page]] -> Markdown links to the built pages."""
    def link(m):
        words, _, target = m.group(1).rpartition('|')
        title, _, anchor = target.partition('#')
        return f'[{words or title}]({wiki_file(title)}{"#" + anchor if anchor else ""})'
    return re.sub(r'\[\[([^\]]+)\]\]', link, text)


def render(title, body, depth=0, description=''):
    """Puts a page's body into src/page.html. depth is how many folders down the page is."""
    values = {'title': html.escape(title), 'body': body, 'base': '../' * depth,
              'description': html.escape(description or title)}
    return re.sub(r'\{\{(\w+)\}\}', lambda m: values[m.group(1)], source('page.html'))


def newest(changelog):
    """The newest version's number and notes, from the first "## 1.9.0 (18): title" section."""
    m = re.search(r'^## ([\d.]+) \(\d+\)[^\n]*\n(.*?)(?=^## |\Z)', changelog, re.M | re.S)
    return m.group(1), m.group(2).strip()


def pages():
    """Every page as {path inside docs/: text}."""
    out = {}
    changelog = read('CHANGELOG.md')

    version, notes = newest(changelog)
    body = source('download.html').replace('{{version}}', version).replace('{{notes}}', to_html(notes))
    out['download.html'] = render('Download Waterfall', body, 0,
                                  f'Download Waterfall {version} for Android 8.0 or newer.')
    out['changelog.html'] = render('Waterfall changelog', f'<main class="doc doc-single">{to_html(changelog)}</main>')

    sidebar = to_html(wiki_links(read('docs', 'wiki', '_Sidebar.md')))
    for file in sorted(os.listdir(os.path.join(ROOT, 'docs', 'wiki'))):
        if not file.endswith('.md') or file.startswith('_'):
            continue
        text = read('docs', 'wiki', file)
        target = wiki_file(file[:-3])
        heading = re.search(r'^# (.+)$', text, re.M)
        title = heading.group(1) if heading else file[:-3].replace('-', ' ')
        side = sidebar.replace(f'<a href="{target}">', f'<a href="{target}" aria-current="page">')
        body = (f'<div class="wiki"><nav class="wiki-nav" aria-label="Wiki pages">{side}</nav>\n'
                f'<main class="doc">{to_html(wiki_links(text))}\n'
                f'<p class="doc-edit"><a href="{REPO}/edit/main/docs/wiki/{file}">Edit this page on GitHub</a></p>'
                f'</main></div>')
        out['wiki/' + target] = render(f'{title} - Waterfall wiki', body, 1)
    return out
