/*
 * Waterfall Launcher
 *
 * Built-in icon pack using Arcticons (https://github.com/Arcticons-Team/Arcticons) by
 * Arcticons-Team and contributors. The icons are licensed CC BY-SA 4.0 and are bundled in
 * converted form in assets/arcticons (see tools/arcticons/build_assets.py and NOTICE.md).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.util.Calendar;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.zip.GZIPInputStream;

/**
 * Arcticons line icons, drawn as vectors at whatever size is needed. The icon data is memory-mapped
 * from the APK rather than read into the heap, and only the mappings for installed apps are kept,
 * so the pack costs little memory even on low-end phones.
 */
final class ArcticonsPack {
    static final String ID = "builtin:arcticons";
    static final String LABEL = "Arcticons (built in)";

    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** Arcticons artwork sits in a 48-unit square. Generated icons use the same content area. */
    private static final float UNITS = 48f, CONTENT = 37f;

    private final ByteBuffer buf;
    private final int count;
    private final HashMap<String, String> byComponent = new HashMap<>();
    private final HashMap<String, String> byPackage = new HashMap<>();
    final HashSet<String> scannedPackages = new HashSet<>();

    // File layout (all integers big-endian; build_assets.py documents it byte by byte): a 12-byte
    // header {magic "ARC2", icon count, offset of the name block}, then one 14-byte table entry per
    // icon {name offset (4), name length (2), data offset (4), data length (4)}, sorted by name so
    // find() can binary-search it, then the names, then each icon's shape data.
    /** "ARC2": delta-coded points, see tools/arcticons/build_assets.py. */
    static final int MAGIC = 0x41524332;
    /** Coordinates are stored in 1/16 of a unit of the 48-unit icon box. */
    private static final float STEP = 1f / 16f;

    /** Receives an icon's shapes as they are decoded; coordinates are in icon units (0..48). */
    interface Sink {
        void shape(boolean stroke, boolean fill, float strokeWidth);

        void move(float x, float y);

        void line(float x, float y);

        void quad(float x1, float y1, float x2, float y2);

        void cubic(float x1, float y1, float x2, float y2, float x3, float y3);

        void close();

        void endShape();
    }

    /** For tests: wraps already-loaded icon data. */
    static ArcticonsPack fromBuffer(ByteBuffer b) {
        return b.getInt(0) == MAGIC ? new ArcticonsPack(b) : null;
    }

    int count() {
        return count;
    }

    /** Decodes table entry {@code idx}; pure Java, no Android drawing involved. */
    void decode(int idx, Sink sink) {
        // pos is a one-element array so the small readers below can advance it (Java has no
        // out-parameters). last holds the previous point, because every coordinate is stored as a
        // step from the one before, which keeps most numbers to a single byte.
        int[] pos = {buf.getInt(12 + idx * 14 + 6)};
        int[] last = {0, 0};
        int shapes = varint(pos);
        for (int i = 0; i < shapes; i++) {
            // Per shape: a flags byte (1 = stroke, 2 = fill), the stroke width in 1/16 units, the
            // number of path operations, then the operations.
            int flags = buf.get(pos[0]) & 0xFF;
            float sw = (buf.get(pos[0] + 1) & 0xFF) / 16f;
            pos[0] += 2;
            int ops = varint(pos);
            sink.shape((flags & 1) != 0, (flags & 2) != 0, sw);
            for (int k = 0; k < ops; k++) {
                // One operation: 0 moveTo, 1 lineTo, 2 quadTo, 3 cubicTo (1, 1, 2 and 3 points),
                // anything else closes the path.
                int op = buf.get(pos[0]++);
                switch (op) {
                    case 0:
                        sink.move(cx(pos, last), cy(pos, last));
                        break;
                    case 1:
                        sink.line(cx(pos, last), cy(pos, last));
                        break;
                    case 2: {
                        float x1 = cx(pos, last), y1 = cy(pos, last);
                        sink.quad(x1, y1, cx(pos, last), cy(pos, last));
                        break;
                    }
                    case 3: {
                        float x1 = cx(pos, last), y1 = cy(pos, last);
                        float x2 = cx(pos, last), y2 = cy(pos, last);
                        sink.cubic(x1, y1, x2, y2, cx(pos, last), cy(pos, last));
                        break;
                    }
                    default:
                        sink.close();
                        break;
                }
            }
            sink.endShape();
        }
    }

    /**
     * Reads one variable-length unsigned integer (7 bits per byte, high bit set means more follow).
     */
    private int varint(int[] pos) {
        int result = 0, shift = 0;
        while (true) {
            int b = buf.get(pos[0]++) & 0xFF;
            result |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
        }
    }

    /** Next x: a zigzag-coded step from the previous x. */
    private float cx(int[] pos, int[] last) {
        int z = varint(pos);
        // Zigzag decoding: 0, 1, 2, 3, 4 stand for 0, -1, 1, -2, 2, so small steps in either
        // direction stay small.
        last[0] += (z >>> 1) ^ -(z & 1);
        return last[0] * STEP;
    }

    /** Next y: a zigzag-coded step from the previous y. */
    private float cy(int[] pos, int[] last) {
        int z = varint(pos);
        last[1] += (z >>> 1) ^ -(z & 1);
        return last[1] * STEP;
    }

    /** Wraps the memory-mapped icon data; use {@link #load} or {@link #fromBuffer}. */
    private ArcticonsPack(ByteBuffer buf) {
        this.buf = buf;
        this.count = buf.getInt(4);
    }

    /** Opens the icon data and reads mappings for the given installed apps. Background thread. */
    static ArcticonsPack load(Context c, Collection<AppEntry> apps) {
        AssetFileDescriptor fd = null;
        try {
            fd = c.getAssets().openFd("arcticons/icons.bin");
            FileChannel ch = new FileInputStream(fd.getFileDescriptor()).getChannel();
            // Memory-map the file straight out of the APK. This only works because the build stores
            // icons.bin uncompressed (aapt2 -0 bin); a compressed asset has no file descriptor and
            // openFd() would throw.
            ByteBuffer b = ch.map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getLength());
            if (b.getInt(0) != MAGIC) return null;
            ArcticonsPack p = new ArcticonsPack(b);
            p.scan(c, apps);
            return p;
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (fd != null) fd.close(); // the mapping stays valid after closing
            } catch (Throwable ignored) {
            }
        }
    }

    /** True when some installed package hasn't been looked up yet. */
    boolean needsScan(Collection<AppEntry> apps) {
        for (AppEntry e : apps) {
            if (!scannedPackages.contains(e.pkg)) return true;
        }
        return false;
    }

    /** Streams the 50,000-line mapping once, keeping only lines for installed packages. */
    void scan(Context c, Collection<AppEntry> apps) {
        HashSet<String> pkgs = new HashSet<>();
        for (AppEntry e : apps) pkgs.add(e.pkg);
        HashMap<String, String> comp = new HashMap<>();
        HashMap<String, String> pkg = new HashMap<>();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(c.getAssets().open("arcticons/appfilter.txt.gz"), 16384), UTF8), 16384);
            String line;
            while ((line = r.readLine()) != null) {
                int slash = line.indexOf('/');
                int tab = line.indexOf('\t');
                // Each line is "package/activity<TAB>icon name". Lines for apps that aren't
                // installed are skipped, so this keeps a few hundred entries instead of 50,000. The
                // first icon seen for a package also becomes its fallback, for activities the pack
                // doesn't list by name.
                if (slash <= 0 || tab <= slash) continue;
                String p = line.substring(0, slash);
                if (!pkgs.contains(p)) continue;
                String target = line.substring(tab + 1);
                comp.put(line.substring(0, tab), target);
                if (!pkg.containsKey(p)) pkg.put(p, target);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                if (r != null) r.close();
            } catch (Throwable ignored) {
            }
        }
        // Swap the new maps in at once: icon loads on other threads may be calling nameFor()
        // meanwhile.
        synchronized (this) {
            byComponent.clear();
            byComponent.putAll(comp);
            byPackage.clear();
            byPackage.putAll(pkg);
            scannedPackages.clear();
            scannedPackages.addAll(pkgs);
        }
    }

    /** The Arcticons icon name for an activity, falling back to another icon of the same app. */
    synchronized String nameFor(ComponentName cn) {
        String t = byComponent.get(cn.getPackageName() + "/" + cn.getClassName());
        if (t == null) t = byPackage.get(cn.getPackageName());
        // A name starting with "@" is a calendar icon family: "@calendar_" becomes "calendar_11" on
        // the 11th.
        if (t != null && t.startsWith("@")) {
            t = t.substring(1) + Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
        }
        return t;
    }

    /** Calendar icons show today's date. */
    synchronized boolean isCalendar(ComponentName cn) {
        String t = byComponent.get(cn.getPackageName() + "/" + cn.getClassName());
        if (t == null) t = byPackage.get(cn.getPackageName());
        return t != null && t.startsWith("@");
    }

    // ---- icon data ----------------------------------------------------------------------------

    /** Binary search over the sorted name table; returns the table index or -1. */
    int find(String name) {
        // Names are compared as raw UTF-8 bytes, the same order the build script sorted them in, so
        // nothing needs decoding until a match is found.
        byte[] key = name.getBytes(UTF8);
        int lo = 0, hi = count - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int e = 12 + mid * 14;
            int off = buf.getInt(e), len = buf.getShort(e + 4) & 0xFFFF;
            int cmp = compare(off, len, key);
            if (cmp == 0) return mid;
            if (cmp < 0) lo = mid + 1;
            else hi = mid - 1;
        }
        return -1;
    }

    private int compare(int off, int len, byte[] key) {
        int m = Math.min(len, key.length);
        for (int i = 0; i < m; i++) {
            int a = buf.get(off + i) & 0xFF, b = key[i] & 0xFF;
            if (a != b) return a - b;
        }
        return len - key.length;
    }

    /** Draws the pack's icon for this activity into a size x size area; false if not covered. */
    boolean draw(final Canvas c, ComponentName cn, int size, int color) {
        String name = nameFor(cn);
        if (name == null) return false;
        int idx = find(name);
        if (idx < 0) return false;
        // s converts icon units (0 to 48) to pixels. Shapes are drawn one at a time, fill first,
        // then the outline on top.
        final float s = size / UNITS;
        final Paint stroke = strokePaint(color, s);
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(color);
        final Path path = new Path();
        decode(idx, new Sink() {
            private boolean doStroke, doFill;

            @Override
            public void shape(boolean st, boolean fl, float sw) {
                doStroke = st;
                doFill = fl;
                stroke.setStrokeWidth(Math.max(1f, sw * s));
                path.rewind();
            }

            @Override
            public void move(float x, float y) {
                path.moveTo(x * s, y * s);
            }

            @Override
            public void line(float x, float y) {
                path.lineTo(x * s, y * s);
            }

            @Override
            public void quad(float x1, float y1, float x2, float y2) {
                path.quadTo(x1 * s, y1 * s, x2 * s, y2 * s);
            }

            @Override
            public void cubic(float x1, float y1, float x2, float y2, float x3, float y3) {
                path.cubicTo(x1 * s, y1 * s, x2 * s, y2 * s, x3 * s, y3 * s);
            }

            @Override
            public void close() {
                path.close();
            }

            @Override
            public void endShape() {
                if (doFill) c.drawPath(path, fill);
                if (doStroke) c.drawPath(path, stroke);
            }
        });
        return true;
    }

    /**
     * The Arcticons line style: round caps and joins, one icon unit wide but never thinner than a
     * pixel.
     */
    private static Paint strokePaint(int color, float unit) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(Math.max(1f, unit));
        return p;
    }

    // ---- generated icons for apps Arcticons doesn't cover -------------------------------------------

    /** Tracing resolution; animation-free mode uses a smaller one (about half the work). */
    private static final int TRACE = 128, TRACE_LITE = 96;

    /**
     * Draws an Arcticons-style line icon made from the app's own icon. Prefers the app's
     * monochrome themed-icon layer (Android 13+), then its adaptive foreground, then the whole icon.
     */
    static void generate(Context ctx, AppEntry e, Canvas c, int size, int color, boolean lite) {
        int dpi = ctx.getResources().getDisplayMetrics().densityDpi;
        final int TRACE = lite ? TRACE_LITE : ArcticonsPack.TRACE;
        Drawable src = null;
        int kind = LineArt.COLOR;
        boolean layer = false;
        try {
            // Pick the cleanest source to trace. The monochrome layer (the single-colour icon apps
            // supply for Android 13 themed icons) is already line-like, so it traces best; then the
            // adaptive foreground without its background plate; then the whole icon as a last
            // resort. Classes newer than API 23 are reached by name and reflection.
            Drawable base = e.info.getIcon(dpi);
            if (base != null && "android.graphics.drawable.AdaptiveIconDrawable".equals(base.getClass().getName())) {
                if (Build.VERSION.SDK_INT >= 33) {
                    try {
                        Method m = base.getClass().getMethod("getMonochrome");
                        src = (Drawable) m.invoke(base);
                        if (src != null) kind = LineArt.MONO;
                    } catch (Throwable ignored) {
                    }
                }
                if (src == null) {
                    try {
                        src = (Drawable) base.getClass().getMethod("getForeground").invoke(base);
                    } catch (Throwable ignored) {
                    }
                }
                layer = src != null;
            }
            if (src == null) src = base;
        } catch (Throwable ignored) {
        }
        LineArt.Result r = null;
        if (src != null) {
            try {
                Bitmap b = Bitmap.createBitmap(TRACE, TRACE, Bitmap.Config.ARGB_8888);
                Canvas bc = new Canvas(b);
                src = src.mutate();
                if (layer) {
                    int o = TRACE / 4; // adaptive layers are 108 units with a 72-unit visible window
                    src.setBounds(-o, -o, TRACE + o, TRACE + o);
                } else {
                    src.setBounds(0, 0, TRACE, TRACE);
                }
                src.draw(bc);
                int[] px = new int[TRACE * TRACE];
                b.getPixels(px, 0, TRACE, 0, 0, TRACE, TRACE);
                b.recycle();
                r = LineArt.trace(px, TRACE, kind);
            } catch (Throwable ignored) {
            }
        }
        float unit = size / UNITS;
        Paint p = strokePaint(color, unit);
        if (r == null || r.isEmpty()) {
            drawLetter(c, e.label, size, color, p);
            return;
        }
        float w = r.maxX - r.minX, h = r.maxY - r.minY;
        // Fit the traced lines into the same 37-unit content area real Arcticons use, centred, so
        // generated icons sit at the same size as the rest.
        float scale = (CONTENT * unit) / Math.max(1f, Math.max(w, h));
        float ox = (size - w * scale) / 2f - r.minX * scale;
        float oy = (size - h * scale) / 2f - r.minY * scale;
        Path path = new Path();
        for (int k = 0; k < r.lines.size(); k++) {
            float[] line = r.lines.get(k);
            path.rewind();
            path.moveTo(ox + line[0] * scale, oy + line[1] * scale);
            for (int i = 2; i < line.length; i += 2) path.lineTo(ox + line[i] * scale, oy + line[i + 1] * scale);
            if (r.closed.get(k)) path.close();
            c.drawPath(path, p);
        }
    }

    /** Last resort, in the Arcticons spirit: a circle with the app's initial. */
    private static void drawLetter(Canvas c, String label, int size, int color, Paint stroke) {
        float unit = size / UNITS;
        c.drawCircle(size / 2f, size / 2f, 18.5f * unit, stroke);
        String letter = label == null || label.length() == 0 ? "?" : label.substring(0, label.offsetByCodePoints(0, 1));
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        t.setTextSize(20f * unit);
        t.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = t.getFontMetrics();
        c.drawText(letter.toUpperCase(), size / 2f, size / 2f - (fm.ascent + fm.descent) / 2f, t);
    }
}
