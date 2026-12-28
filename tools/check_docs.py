#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""Checks that the docs still match the code. Android lint and the compiler check the code itself.

    python3 tools/check_docs.py            (what tools/check.sh runs)
    python3 tools/check_docs.py --release  (also checks that the version numbers line up)

It reports:
  - a comment pointing at a member that doesn't exist ("see HomeActions.runAction",
    {@link Prefs#version}) because the code moved or was renamed
  - a `Class.member` in a Markdown file that doesn't exist in the source
  - a [[wiki link]] or relative Markdown link to a file, or a heading in it, that doesn't exist
  - a link to a page of the website that isn't in docs/
  - a file or folder named in a Markdown file (`tools/check.sh`) that doesn't exist
  - a class missing from the table in docs/wiki/Architecture.md, or a setting key missing from
    docs/wiki/How-data-is-stored.md
  - (--release) version numbers that disagree between AndroidManifest.xml, CHANGELOG.md and the
    F-Droid changelog

Only Python's standard library is used.
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAVA_DIR = 'app/src/main/java'
DOC_DIRS = ['.', 'docs/wiki']
SITE = 'https://lionblaze55.github.io/waterfall/'  # served from docs/
# Written by bump_version.py into new changelog entries; a release must replace it.
PLACEHOLDER = 'Describe the changes in this release.'

errors = []


def err(path, line, msg):
    errors.append(f'{path}:{line}: {msg}')


def rel(p):
    return os.path.relpath(p, ROOT)


def java_files():
    for base, _, files in os.walk(os.path.join(ROOT, JAVA_DIR)):
        for f in sorted(files):
            if f.endswith('.java'):
                yield os.path.join(base, f)


# Strips comments and string contents so the checks below don't trip over code-like text in them.
STRIP = re.compile(r'"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'|/\*.*?\*/|//[^\n]*', re.S)


def code_only(src):
    def keep_lines(m):
        s = m.group(0)
        if s[0] in '"\'':
            return s[0] * 2  # an empty literal, so the text inside can't look like code
        return '\n' * s.count('\n')  # comments vanish but line numbers stay right
    return STRIP.sub(keep_lines, src)


LINK_REF = re.compile(r'\{@link\s+(\w*)#(\w+)')
DOT_REF = re.compile(r'\b([A-Z]\w+)\.([a-z]\w*|[A-Z][A-Z0-9_]+)\b')


def declares(code, name):
    """Whether this class's code declares a method, field, constant or nested type called name."""
    if name in ('this', 'class', 'super', 'java'):  # "Prefs.java" names the file
        return True
    return re.search(r'(?:[\w>\]]\s+|,\s*|^\s*)' + re.escape(name) + r'\s*(?:\(|=|;|,)', code, re.M) or \
        re.search(r'\b(?:class|interface|enum)\s+' + re.escape(name) + r'\b', code)


def class_codes():
    """Each main source class name mapped to its code with comments and strings removed."""
    files = {os.path.basename(p)[:-5]: p for p in java_files()}
    return files, {k: code_only(open(p, encoding='utf-8').read()) for k, p in files.items()}


def check_references():
    """Comments that point at a member of one of our classes ("see HomeActions.runAction",
    {@link Prefs#version}) must still be right: code moves, and stale pointers mislead."""
    files, codes = class_codes()
    for cls, path in files.items():
        src = open(path, encoding='utf-8').read()
        for m in STRIP.finditer(src):
            text = m.group(0)
            if text[0] in '"\'':
                continue  # a string or char literal, not a comment
            line = src.count('\n', 0, m.start()) + 1
            refs = [(t or cls, n) for t, n in LINK_REF.findall(text)] + DOT_REF.findall(text)
            for target, name in refs:
                if target in codes and not declares(codes[target], name):
                    err(rel(path), line, f'comment refers to {target}.{name}, which does not exist')


# [[Page]] or [[words|Page]]
WIKI_LINK = re.compile(r'\[\[(?:[^\]|]+\|)?([^\]|]+)\]\]')
MD_LINK = re.compile(r'\]\(([^)\s]+)\)')


def anchors(path):
    """The #anchors GitHub makes for a Markdown file's headings: lower case, punctuation dropped,
    spaces to hyphens, and -1, -2... added to repeats."""
    seen, out, fence = {}, set(), False
    for line in open(path, encoding='utf-8'):
        if line.lstrip().startswith('```'):
            fence = not fence
        m = None if fence else re.match(r'#{1,6}\s+(.*)', line)
        if not m:
            continue
        slug = re.sub(r'[^\w\- ]', '', m.group(1).strip().lower()).replace(' ', '-')
        out.add(slug if slug not in seen else f'{slug}-{seen[slug]}')
        seen[slug] = seen.get(slug, 0) + 1
    return out


CODE_SPAN = re.compile(r'`[^`\n]+`')
# A path in the repository, in a code span. Paths with <placeholders> or * don't match.
REPO_PATH = re.compile(r'`((?:app|docs|fastlane|site|tools|\.github)/[\w./-]+)`')



def check_docs():
    """Wiki links, relative links and `Class.member` mentions in the Markdown files."""
    _, codes = class_codes()
    wiki = os.path.join(ROOT, 'docs', 'wiki')
    pages = {f[:-3] for f in os.listdir(wiki) if f.endswith('.md')} if os.path.isdir(wiki) else set()
    for d in DOC_DIRS:
        folder = os.path.join(ROOT, d)
        for f in sorted(os.listdir(folder)):
            if not f.endswith('.md'):
                continue
            path = os.path.join(folder, f)
            p = rel(path)
            in_fence = False
            for n, line in enumerate(open(path, encoding='utf-8'), 1):
                if line.lstrip().startswith('```'):
                    in_fence = not in_fence
                if in_fence:
                    continue
                # Code spans are examples or names, not links, but a `Class.member` in one must
                # still exist: the developer pages name code that can be renamed or removed.
                for span in CODE_SPAN.findall(line):
                    for target, name in DOT_REF.findall(span):
                        if target in codes and not declares(codes[target], name):
                            err(p, n, f'{span} refers to {target}.{name}, which does not exist')
                for target in REPO_PATH.findall(line):
                    if not os.path.exists(os.path.join(ROOT, target)):
                        err(p, n, f'{target} does not exist')
                line = CODE_SPAN.sub('', line)
                if d == 'docs/wiki':
                    for m in WIKI_LINK.finditer(line):
                        target = m.group(1).strip().replace(' ', '-')
                        if target not in pages:
                            err(p, n, f'wiki link [[{m.group(1)}]] has no page docs/wiki/{target}.md')
                for m in MD_LINK.finditer(line):
                    target = m.group(1)
                    if target.startswith(SITE):
                        built = target[len(SITE):].partition('#')[0]
                        if not os.path.exists(os.path.join(ROOT, 'docs', built)):
                            err(p, n, f'link to {target}, which the website does not have')
                    if re.match(r'^[a-z]+:', target):
                        continue  # web links aren't checked
                    target, _, anchor = target.partition('#')
                    full = os.path.normpath(os.path.join(folder, target)) if target else path
                    if not os.path.exists(full):
                        err(p, n, f'link to {m.group(1)}, which does not exist')
                    elif anchor and full.endswith('.md') and anchor not in anchors(full):
                        err(p, n, f'link to {m.group(1)}: no heading with that anchor')


def check_lists():
    """Two tables in the wiki promise to be complete: every class, and every stored setting."""
    page = os.path.join('docs', 'wiki', 'Architecture.md')
    text = open(os.path.join(ROOT, page), encoding='utf-8').read()
    named = set(re.findall(r'`(\w+)`', text[text.index('## Every file'):]))
    for path in java_files():
        cls = os.path.basename(path)[:-5]
        if cls not in named:
            err(page, 1, f'{cls} is missing from the "Every file" table')

    page = os.path.join('docs', 'wiki', 'How-data-is-stored.md')
    text = open(os.path.join(ROOT, page), encoding='utf-8').read()
    prefs = open(os.path.join(ROOT, JAVA_DIR, 'app/waterfall/launcher/Prefs.java'), encoding='utf-8').read()
    for key in re.findall(r'static final String \w+ = "(\w+)";', prefs):
        if f'`{key}`' not in text:
            err(page, 1, f'the setting key {key} is not described')


def check_versions():
    manifest = open(os.path.join(ROOT, 'app/src/main/AndroidManifest.xml'), encoding='utf-8').read()
    name = re.search(r'versionName="([^"]+)"', manifest).group(1)
    code = re.search(r'versionCode="(\d+)"', manifest).group(1)
    changelog = open(os.path.join(ROOT, 'CHANGELOG.md'), encoding='utf-8').read()
    if not re.search(r'^## ' + re.escape(name) + r' \(' + code + r'\)', changelog, re.M):
        err('CHANGELOG.md', 1, f'no "## {name} ({code})" section')
    if PLACEHOLDER in changelog:
        err('CHANGELOG.md', 1, 'still has the placeholder text from bump_version.py')
    fl = os.path.join(ROOT, 'fastlane', 'metadata', 'android', 'en-US', 'changelogs', code + '.txt')
    if not os.path.exists(fl):
        err(rel(fl), 1, 'missing F-Droid changelog for this versionCode')
    else:
        text = open(fl, encoding='utf-8').read()
        if len(text) > 500:
            err(rel(fl), 1, 'F-Droid changelogs must be 500 characters or fewer')
        if PLACEHOLDER in text:
            err(rel(fl), 1, 'still has the placeholder text from bump_version.py')


def main():
    check_references()
    check_docs()
    check_lists()
    if '--release' in sys.argv:
        check_versions()
    for e in errors:
        print('error: ' + e)
    print(f'docs: {len(errors)} error(s)')
    sys.exit(1 if errors else 0)


if __name__ == '__main__':
    main()
