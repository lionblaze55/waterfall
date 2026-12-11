#!/usr/bin/env python3
"""
Converts the Arcticons icon set into Waterfall's built-in icon pack assets.

    pip install svgelements
    git clone --depth 1 https://github.com/Arcticons-Team/Arcticons.git
    python3 tools/arcticons/build_assets.py path/to/Arcticons

Writes app/src/main/assets/arcticons/:
  icons.bin       every icons/white/*.svg as compact vector data (see format below)
  appfilter.txt.gz  "package/activity<TAB>icon" per line ("@prefix" for calendar icons)
  SOURCE.txt      upstream commit and licence

Arcticons icons are CC BY-SA 4.0 (Arcticons-Team, https://github.com/Arcticons-Team/Arcticons).

icons.bin (big-endian):
  "ARC2", u32 count, u32 namesOffset
  count x (u32 nameOffset, u16 nameLen, u32 dataOffset, u32 dataLen)   sorted by name bytes
  names block (UTF-8, no separators), then icon data blocks
icon data:
  varint shapes; per shape: u8 flags (1 stroke, 2 fill), u8 strokeWidth*16, varint ops, then ops:
  u8 op (0 move, 1 line, 2 quad, 3 cubic, 4 close) and its points. Coordinates are in 1/16 of a
  unit of the 48-unit box, each stored as the zigzag-varint difference from the previous
  coordinate on the same axis (both start at 0 for every icon). Small steps take one byte.
"""
import gzip, os, re, struct, subprocess, sys
from multiprocessing import Pool

import svgelements as se

SCALE = 16


def q(v):
    return int(round(v * SCALE))


def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def zigzag(n):
    return (n << 1) ^ (n >> 63)


def convert(path):
    try:
        svg = se.SVG.parse(path, reify=True)
    except Exception as e:
        return None
    vb = svg.viewbox
    sx = 48.0 / vb.width if vb is not None and vb.width else 1.0
    sy = 48.0 / vb.height if vb is not None and vb.height else 1.0
    ox = -vb.x if vb is not None else 0.0
    oy = -vb.y if vb is not None else 0.0
    out = bytearray()
    shapes = 0
    last = [0, 0]  # previous x and y, for delta coding across the whole icon
    for el in svg.elements():
        if not isinstance(el, se.Shape) or isinstance(el, se.SVG):
            continue
        if el.values.get('visibility') == 'hidden' or el.values.get('display') == 'none':
            continue
        stroke = el.stroke is not None and el.stroke.value is not None and el.stroke.alpha != 0
        fill = el.fill is not None and el.fill.value is not None and el.fill.alpha != 0
        try:
            sw = float(el.implicit_stroke_width)
        except Exception:
            sw = float(el.stroke_width or 1.0)
        if sw <= 0:
            stroke = False
        if not stroke and not fill:
            continue
        p = se.Path(el)
        try:
            p.approximate_arcs_with_cubics()
        except Exception:
            pass
        ops = bytearray()
        n = 0

        def pt(point):
            x, y = q((point.x + ox) * sx), q((point.y + oy) * sy)
            b = varint(zigzag(x - last[0])) + varint(zigzag(y - last[1]))
            last[0], last[1] = x, y
            return b

        for seg in p.segments():
            if isinstance(seg, se.Move):
                if seg.end is None:
                    continue
                ops += bytes([0]) + pt(seg.end)
            elif isinstance(seg, se.Close):
                ops += bytes([4])
            elif isinstance(seg, se.Line):
                ops += bytes([1]) + pt(seg.end)
            elif isinstance(seg, se.QuadraticBezier):
                ops += bytes([2]) + pt(seg.control) + pt(seg.end)
            elif isinstance(seg, se.CubicBezier):
                ops += bytes([3]) + pt(seg.control1) + pt(seg.control2) + pt(seg.end)
            elif isinstance(seg, se.Arc):
                ops += bytes([1]) + pt(seg.end)  # only if cubic approximation failed
            else:
                continue
            n += 1
        if n == 0:
            continue
        flags = (1 if stroke else 0) | (2 if fill else 0)
        out += struct.pack('>BB', flags, max(0, min(255, int(round(sw * sx * 16))))) + varint(n) + ops
        shapes += 1
    if shapes == 0:
        return None
    return varint(shapes) + bytes(out)


def work(args):
    name, path = args
    return name, convert(path)


COMP = re.compile(r'ComponentInfo\{\{?([^/}]+)/([^}]+)\}')


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    repo = sys.argv[1]
    here = os.path.dirname(os.path.abspath(__file__))
    dest = os.path.join(here, '..', '..', 'app', 'src', 'main', 'assets', 'arcticons')
    os.makedirs(dest, exist_ok=True)

    icon_dir = os.path.join(repo, 'icons', 'white')
    files = sorted(f for f in os.listdir(icon_dir) if f.endswith('.svg'))
    jobs = [(f[:-4], os.path.join(icon_dir, f)) for f in files]
    with Pool() as pool:
        results = pool.map(work, jobs, chunksize=64)
    icons = {n: d for n, d in results if d}
    failed = [n for n, d in results if not d]
    print(f'converted {len(icons)} icons, skipped {len(failed)}')

    names = sorted(icons, key=lambda s: s.encode('utf-8'))
    header = 12 + 14 * len(names)
    name_block = bytearray()
    name_offsets = []
    for n in names:
        b = n.encode('utf-8')
        name_offsets.append((header + len(name_block), len(b)))
        name_block += b
    data_start = header + len(name_block)
    table = bytearray()
    data = bytearray()
    for i, n in enumerate(names):
        d = icons[n]
        table += struct.pack('>IHII', name_offsets[i][0], name_offsets[i][1], data_start + len(data), len(d))
        data += d
    with open(os.path.join(dest, 'icons.bin'), 'wb') as f:
        f.write(b'ARC2' + struct.pack('>II', len(names), header) + table + name_block + data)

    # appfilter: the asset copy is the complete one shipped by the Arcticons app.
    appfilter = subprocess.run(['git', '-C', repo, 'show', 'HEAD:app/src/main/assets/appfilter.xml'],
                               capture_output=True, text=True).stdout
    if not appfilter:
        appfilter = open(os.path.join(repo, 'app', 'src', 'main', 'assets', 'appfilter.xml'), encoding='utf-8').read()
    lines, seen = [], set()
    for m in re.finditer(r'<(item|calendar)\s+([^>]*)/?>', appfilter):
        attrs = dict(re.findall(r'(\w+)="([^"]*)"', m.group(2)))
        cm = COMP.search(attrs.get('component', ''))
        if not cm:
            continue
        comp = cm.group(1).strip() + '/' + cm.group(2).strip()
        if m.group(1) == 'calendar':
            target = '@' + attrs.get('prefix', '')
        else:
            target = attrs.get('drawable', '')
            if target not in icons:
                continue
        if comp in seen or not target:
            continue
        seen.add(comp)
        lines.append(comp + '\t' + target)
    lines.sort()
    with gzip.open(os.path.join(dest, 'appfilter.txt.gz'), 'wt', encoding='utf-8', compresslevel=9) as f:
        f.write('\n'.join(lines) + '\n')

    commit = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip()
    with open(os.path.join(dest, 'SOURCE.txt'), 'w') as f:
        f.write('Arcticons by Arcticons-Team and contributors\n'
                'https://github.com/Arcticons-Team/Arcticons\n'
                f'Commit: {commit}\n'
                'Icons licensed under CC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/\n'
                'Converted from SVG to a compact vector format by tools/arcticons/build_assets.py.\n'
                f'{len(icons)} icons, {len(lines)} app mappings.\n')
    print(f'{len(lines)} mappings; icons.bin {os.path.getsize(os.path.join(dest, "icons.bin")) // 1024} KiB')


if __name__ == '__main__':
    main()
