#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""Checks the things a compiler doesn't, so the code stays easy to maintain by hand.

Run it from anywhere:   python3 tools/lint.py            (code and docs)
                        python3 tools/lint.py --release  (also checks version numbers line up)

Errors make it exit with status 1. Warnings are printed but don't fail the run.

Errors:
  - a Java file without an SPDX-License-Identifier line
  - a class, interface or enum without a doc comment
  - an unused import
  - tab characters or trailing spaces
  - a comment pointing at a member that doesn't exist ("see HomeActions.runAction",
    {@link Prefs#version}) because the code moved or was renamed
  - a [[wiki link]] or relative Markdown link that points at a file that doesn't exist, or at a
    heading anchor (#like-this) that file doesn't have
  - a `Class.member` in Markdown code that doesn't exist in the source
  - a class missing from README's "How the code is laid out" table
  - (--release) version numbers that disagree between build.sh, app/build.gradle,
    CHANGELOG.md and the F-Droid changelog

Warnings:
  - a method of 25 or more lines with no comment at all, inside or above it
  - lines longer than 120 characters
  - TODO / FIXME / XXX notes (listed so they don't get forgotten)

Only Python's standard library is used.
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAVA_DIRS = ['app/src/main/java', 'tests']
DOC_DIRS = ['.', 'docs/wiki']
LONG_METHOD = 25
MAX_LINE = 120
# Written by bump_version.py into new changelog entries; a release must replace it.
PLACEHOLDER = 'Describe the changes in this release.'

errors = []
warnings = []


def err(path, line, msg):
    errors.append(f'{path}:{line}: {msg}')


def warn(path, line, msg):
    warnings.append(f'{path}:{line}: {msg}')


def rel(p):
    return os.path.relpath(p, ROOT)


def java_files():
    for d in JAVA_DIRS:
        for base, _, files in os.walk(os.path.join(ROOT, d)):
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


TYPE_DECL = re.compile(r'^\s*(?:(?:public|private|protected|static|final|abstract)\s+)*(class|interface|enum)\s+(\w+)')
METHOD_DECL = re.compile(
    r'^\s*(?:(?:public|private|protected|static|final|synchronized|abstract)\s+)*'
    r'[\w<>\[\], .?]+\s+(\w+)\s*\([^;]*\)\s*(?:throws [\w, .]+)?\s*\{\s*$')
NOT_METHOD = ('if', 'for', 'while', 'switch', 'return', 'new', 'else', 'catch', 'synchronized', 'try')


def has_doc_above(lines, i):
    """True if the nearest non-annotation line above line i ends a comment."""
    j = i - 1
    while j >= 0 and lines[j].strip().startswith('@'):
        j -= 1
    if j < 0:
        return False
    s = lines[j].strip()
    return s.endswith('*/') or s.startswith('//')


def check_java(path):
    src = open(path, encoding='utf-8').read()
    lines = src.split('\n')
    p = rel(path)

    if 'SPDX-License-Identifier:' not in '\n'.join(lines[:15]):
        err(p, 1, 'missing SPDX-License-Identifier in the file header')

    for n, line in enumerate(lines, 1):
        if '\t' in line:
            err(p, n, 'tab character (use four spaces)')
        if line != line.rstrip():
            err(p, n, 'trailing whitespace')
        if len(line) > MAX_LINE:
            warn(p, n, f'line is {len(line)} characters (aim for {MAX_LINE} or fewer)')
        m = re.search(r'\b(TODO|FIXME|XXX)\b(.*)', line)
        if m:
            warn(p, n, f'{m.group(1)}{m.group(2)}')

    code = code_only(src)
    clines = code.split('\n')

    # Unused imports: the simple name must appear somewhere in the code outside import lines.
    body = '\n'.join(l for l in clines if not l.strip().startswith('import '))
    for n, line in enumerate(clines, 1):
        m = re.match(r'\s*import\s+(?:static\s+)?([\w.]+)\s*;', line)
        if m and not m.group(1).endswith('*'):
            name = m.group(1).split('.')[-1]
            if not re.search(r'\b' + re.escape(name) + r'\b', body):
                err(p, n, f'unused import {m.group(1)}')

    is_test = os.sep + 'tests' + os.sep in path
    for i, line in enumerate(clines):
        m = TYPE_DECL.match(line)
        if m and not is_test and not has_doc_above(lines, i):
            err(p, i + 1, f'{m.group(1)} {m.group(2)} has no doc comment saying what it is for')

    # Long methods with no comment anywhere in or directly above them.
    i = 0
    while i < len(clines):
        m = METHOD_DECL.match(clines[i])
        if not m or clines[i].strip().split('(')[0].split()[-1] in NOT_METHOD or \
                clines[i].strip().startswith(NOT_METHOD):
            i += 1
            continue
        depth, j, code_lines = 0, i, 0
        while j < len(clines):
            depth += clines[j].count('{') - clines[j].count('}')
            if clines[j].strip() not in ('', '{', '}', '};'):
                code_lines += 1
            j += 1
            if depth <= 0:
                break
        commented = has_doc_above(lines, i) or any('//' in l or '/*' in l for l in lines[i:j])
        if code_lines >= LONG_METHOD and not commented and not is_test:
            warn(p, i + 1, f'{m.group(1)}() has {code_lines} lines and no comments')
        i = j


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
    files = {os.path.basename(p)[:-5]: p for p in java_files() if os.sep + 'tests' + os.sep not in p}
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


WIKI_LINK = re.compile(r'\[\[([^\]|]+)(?:\|[^\]]+)?\]\]')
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
                if line.rstrip('\n') != line.rstrip('\n').rstrip():
                    err(p, n, 'trailing whitespace')
                # Code spans are examples or names, not links, but a `Class.member` in one must
                # still exist: the developer pages name code that can be renamed or removed.
                for span in CODE_SPAN.findall(line):
                    for target, name in DOT_REF.findall(span):
                        if target in codes and not declares(codes[target], name):
                            err(p, n, f'{span} refers to {target}.{name}, which does not exist')
                line = CODE_SPAN.sub('', line)
                if d == 'docs/wiki':
                    for m in WIKI_LINK.finditer(line):
                        target = m.group(1).strip().replace(' ', '-')
                        if target not in pages:
                            err(p, n, f'wiki link [[{m.group(1)}]] has no page docs/wiki/{target}.md')
                for m in MD_LINK.finditer(line):
                    target = m.group(1)
                    if re.match(r'^[a-z]+:', target):
                        continue  # web links aren't checked
                    target, _, anchor = target.partition('#')
                    full = os.path.normpath(os.path.join(folder, target)) if target else path
                    if not os.path.exists(full):
                        err(p, n, f'link to {m.group(1)}, which does not exist')
                    elif anchor and full.endswith('.md') and anchor not in anchors(full):
                        err(p, n, f'link to {m.group(1)}: no heading with that anchor')


def check_class_list():
    """README's "How the code is laid out" table must name every class, so it stays a complete
    map of the code."""
    readme = open(os.path.join(ROOT, 'README.md'), encoding='utf-8').read()
    start = readme.find('## How the code is laid out')
    if start < 0:
        err('README.md', 1, 'no "How the code is laid out" section')
        return
    end = readme.find('\n## ', start + 1)
    named = set(re.findall(r'`(\w+)`', readme[start:end if end > 0 else None]))
    line = readme.count('\n', 0, start) + 1
    for path in java_files():
        cls = os.path.basename(path)[:-5]
        if os.sep + 'tests' + os.sep not in path and cls not in named:
            err('README.md', line, f'{cls} is missing from the "How the code is laid out" table')


def check_versions():
    build = open(os.path.join(ROOT, 'build.sh'), encoding='utf-8').read()
    gradle = open(os.path.join(ROOT, 'app', 'build.gradle'), encoding='utf-8').read()
    name = re.search(r'^VERSION_NAME="([^"]+)"', build, re.M)
    code = re.search(r'^VERSION_CODE="(\d+)"', build, re.M)
    if not name or not code:
        err('build.sh', 1, 'VERSION_NAME / VERSION_CODE not found')
        return
    name, code = name.group(1), code.group(1)
    if f'versionName "{name}"' not in gradle:
        err('app/build.gradle', 1, f'versionName does not match build.sh ({name})')
    if f'versionCode {code}' not in gradle:
        err('app/build.gradle', 1, f'versionCode does not match build.sh ({code})')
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


# Hand-edited sources other than Java: the website, scripts and build files. Generated or vendored
# files (docs/index.html, fonts, icons.json, the wallpapers) are left alone.
OTHER_SOURCES = [('site', ('.py', '.css', '.html', '.md')), ('tools', ('.py', '.sh')), ('tests', ('.sh',)),
                 ('.', ('build.sh',))]


def check_other_sources():
    """Tabs, trailing spaces and long lines in the website, scripts and build files, as for Java."""
    for d, endings in OTHER_SOURCES:
        top = os.path.join(ROOT, d)
        for base, dirs, files in os.walk(top):
            if d == '.':
                dirs[:] = []  # only the top-level files named above
            for f in sorted(files):
                if not f.endswith(endings) or '/src/wallpapers' in base:
                    continue
                path = os.path.join(base, f)
                for n, line in enumerate(open(path, encoding='utf-8').read().split('\n'), 1):
                    if '\t' in line:
                        err(rel(path), n, 'tab character (use spaces)')
                    if line != line.rstrip():
                        err(rel(path), n, 'trailing whitespace')
                    if len(line) > MAX_LINE and not f.endswith('.html'):  # HTML holds long sentences
                        warn(rel(path), n, f'line is {len(line)} characters (aim for {MAX_LINE} or fewer)')


def main():
    for f in java_files():
        check_java(f)
    check_references()
    check_docs()
    check_class_list()
    check_other_sources()
    if '--release' in sys.argv:
        check_versions()
    for w in warnings:
        print('warning: ' + w)
    for e in errors:
        print('error:   ' + e)
    print(f'lint: {len(errors)} error(s), {len(warnings)} warning(s)')
    sys.exit(1 if errors else 0)


if __name__ == '__main__':
    main()
