/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * Turns an app icon into Arcticons-style line art: the icon is split into a few flat colour
 * regions, the outline of each region is traced (marching squares), simplified and smoothed, and
 * the result is drawn later as thin round-capped strokes. Pure Java on an ARGB pixel array, so it
 * can be tested off-device.
 */
final class LineArt {
    private LineArt() {}

    /** Source kinds: a monochrome (themed-icon) layer, or a full-colour icon or layer. */
    static final int MONO = 0, COLOR = 1;

    /** Arcticons rarely use more lines than this; extra lines would only be noise. */
    private static final int MAX_LINES = 24;

    /** Traced outlines: closed polylines as {x0,y0,x1,y1,...} in source-pixel units. */
    static final class Result {
        final ArrayList<float[]> lines = new ArrayList<>();
        /** Parallel to lines: closed outline (true) or open centre line of a thin bar (false). */
        final ArrayList<Boolean> closed = new ArrayList<>();
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        boolean isEmpty() {
            return lines.isEmpty();
        }
    }

    /**
     * Traces an n by n icon. For colour icons a large plate is treated as background but its
     * outline kept; thin straight parts become single centre lines; the 24 longest lines are kept.
     */
    static Result trace(int[] argb, int n, int kind) {
        // The pipeline: segment the icon into a few flat colour regions, then turn each region into
        // lines. Thin straight regions become one centre line; everything else becomes its traced
        // outline. Finally keep only the longest lines, because Arcticons are sparse and a busy
        // trace looks wrong next to them.
        boolean[] plate = new boolean[1];
        int[] label = segment(argb, n, kind, plate);
        int maxLabel = 0;
        for (int v : label) maxLabel = Math.max(maxLabel, v);
        ArrayList<float[]> all = new ArrayList<>();
        ArrayList<Boolean> allClosed = new ArrayList<>();
        boolean[] mask = new boolean[n * n];

        if (plate[0]) {
            // The plate itself is background, but its silhouette is part of the icon's identity
            // (Arcticons keep the circle of Spotify, the bubble of WhatsApp...).
            for (int i = 0; i < mask.length; i++) mask[i] = (argb[i] >>> 24) >= 128;
            for (float[] poly : contours(mask, n)) addOutline(poly, n, all, allClosed);
        }

        int[] comp = new int[n * n];
        int[] stack = new int[n * n];
        // For each colour, split its pixels into connected pieces with a flood fill (4-neighbour,
        // using an explicit stack rather than recursion, which would overflow on large regions).
        // Each piece is either a bar or part of the mask whose outlines get traced.
        ArrayList<Integer> members = new ArrayList<>();
        for (int c = 1; c <= maxLabel; c++) {
            java.util.Arrays.fill(mask, false);
            java.util.Arrays.fill(comp, 0);
            boolean any = false;
            for (int start = 0; start < n * n; start++) {
                if (label[start] != c || comp[start] != 0) continue;
                members.clear();
                int sp = 0;
                stack[sp++] = start;
                comp[start] = 1;
                while (sp > 0) {
                    int i = stack[--sp];
                    members.add(i);
                    int x = i % n, y = i / n;
                    if (x > 0 && label[i - 1] == c && comp[i - 1] == 0) { comp[i - 1] = 1; stack[sp++] = i - 1; }
                    if (x < n - 1 && label[i + 1] == c && comp[i + 1] == 0) { comp[i + 1] = 1; stack[sp++] = i + 1; }
                    if (y > 0 && label[i - n] == c && comp[i - n] == 0) { comp[i - n] = 1; stack[sp++] = i - n; }
                    if (y < n - 1 && label[i + n] == c && comp[i + n] == 0) { comp[i + n] = 1; stack[sp++] = i + n; }
                }
                float[] bar = barLine(members, n);
                if (bar != null) {
                    all.add(bar);
                    allClosed.add(Boolean.FALSE);
                } else {
                    for (int i : members) mask[i] = true;
                    any = true;
                }
            }
            if (!any) continue;
            for (float[] poly : contours(mask, n)) addOutline(poly, n, all, allClosed);
        }

        // Arcticons are sparse: keep the strongest lines.
        Integer[] order = new Integer[all.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        final ArrayList<float[]> fAll = all;
        // Sort line indices by length, longest first, and keep the first MAX_LINES; then work out
        // the bounding box so the caller can centre the result.
        java.util.Arrays.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Float.compare(length(fAll.get(b)), length(fAll.get(a)));
            }
        });
        Result r = new Result();
        for (int k = 0; k < order.length && k < MAX_LINES; k++) {
            float[] p = all.get(order[k]);
            r.lines.add(p);
            r.closed.add(allClosed.get(order[k]));
            for (int j = 0; j < p.length; j += 2) {
                r.minX = Math.min(r.minX, p[j]);
                r.maxX = Math.max(r.maxX, p[j]);
                r.minY = Math.min(r.minY, p[j + 1]);
                r.maxY = Math.max(r.maxY, p[j + 1]);
            }
        }
        return r;
    }

    /**
     * Simplifies and smooths a traced outline and keeps it unless it is shorter than about a tenth
     * of the icon's width.
     */
    private static void addOutline(float[] poly, int n, List<float[]> out, List<Boolean> closed) {
        // Simplify to within ~1% of the icon width, round the corners twice, and drop outlines
        // shorter than 9% of the width (specks and anti-aliasing leftovers).
        float[] s = smooth(smooth(simplify(poly, n * 0.009f)));
        if (s.length >= 6 && perimeter(s) >= n * 0.09f) {
            out.add(s);
            closed.add(Boolean.TRUE);
        }
    }

    /**
     * A line's length for ranking; open centre lines count double, like the two sides of a thin
     * shape.
     */
    private static float length(float[] p) {
        return p.length == 4 ? 2f * (float) Math.hypot(p[2] - p[0], p[3] - p[1]) : perimeter(p);
    }

    /**
     * A thin, straight, filled component (a text line, a stripe) becomes one centre line, the way
     * Arcticons draws such details, instead of a long narrow outline. Null if it isn't a bar.
     */
    static float[] barLine(List<Integer> px, int n) {
        int a = px.size();
        if (a < 4) return null;
        double mx = 0, my = 0;
        for (int i : px) {
            mx += i % n;
            my += i / n;
        }
        mx /= a;
        my /= a;
        // Principal axis of the piece: the covariance of its pixel positions gives the direction it
        // is longest in (th). Then measure its extent along that axis (u, the length) and across it
        // (v, the width).
        double cxx = 0, cyy = 0, cxy = 0;
        for (int i : px) {
            double dx = i % n - mx, dy = i / n - my;
            cxx += dx * dx;
            cyy += dy * dy;
            cxy += dx * dy;
        }
        double th = 0.5 * Math.atan2(2 * cxy, cxx - cyy);
        double ux = Math.cos(th), uy = Math.sin(th);
        double minU = 1e9, maxU = -1e9, minV = 1e9, maxV = -1e9;
        for (int i : px) {
            double dx = i % n - mx, dy = i / n - my;
            double u = dx * ux + dy * uy, v = -dx * uy + dy * ux;
            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }
        double len = maxU - minU + 1, wid = maxV - minV + 1;
        // A bar is narrow (at most 6.5% of the icon), at least 2.5 times longer than wide, and
        // fills at least 70% of its own bounding box, so curves and L-shapes don't count. The line
        // is pulled in by a quarter of the width at each end so round caps end where the bar did.
        if (wid > n * 0.065 || len < wid * 2.5 || a < 0.7 * len * wid) return null;
        double half = wid / 2, vc = (minV + maxV) / 2;
        double u0 = minU + half * 0.5, u1 = maxU - half * 0.5;
        double bx = mx - uy * vc, by = my + ux * vc;
        return new float[]{(float) (bx + ux * u0 + 0.5), (float) (by + uy * u0 + 0.5),
                (float) (bx + ux * u1 + 0.5), (float) (by + uy * u1 + 0.5)};
    }

    // ---- segmentation ------------------------------------------------------------------------------

    /** 0 = background; 1..k = flat colour regions. */
    static int[] segment(int[] px, int n, int kind, boolean[] plateOut) {
        int[] label = new int[n * n];
        int opaque = 0;
        for (int i = 0; i < px.length; i++) {
            // Pixels at least half opaque are "ink"; everything else is background (label 0).
            if ((px[i] >>> 24) >= 128) {
                label[i] = 1;
                opaque++;
            }
        }
        if (opaque == 0) return label;
        // Monochrome themed-icon layers have one colour by definition: no clustering needed.
        if (kind == MONO) {
            cleanup(label, n, 1);
            return label;
        }
        // Cluster on hue and saturation with brightness counting little, so a shaded or
        // gradient plate stays one region while white, grey or black details on it stay apart.
        int[] orig = px;
        int[] q = new int[px.length];
        float[] hsv = new float[3];
        for (int i = 0; i < px.length; i++) {
            int r = (px[i] >> 16) & 255, g = (px[i] >> 8) & 255, b = px[i] & 255;
            rgbToHsv(r, g, b, hsv);
            double h = Math.toRadians(hsv[0]);
            float sat = hsv[1] * Math.min(1f, hsv[2] * 3f); // near-black colours carry no hue
            // Brightness gets a 0..70 range, colour 18..238 on two axes: hue and saturation
            // dominate the distance, brightness only breaks ties.
            int c0 = clamp(Math.round(hsv[2] * 70f));
            int c1 = clamp(Math.round(128 + 110 * sat * (float) Math.cos(h)));
            int c2 = clamp(Math.round(128 + 110 * sat * (float) Math.sin(h)));
            q[i] = (c0 << 16) | (c1 << 8) | c2;
        }
        px = q;
        // k-means on the opaque pixels, up to 4 colours.
        int k = 4;
        float[][] centers = new float[k][3];
        int[] seedIdx = new int[k];
        int first = -1;
        for (int i = 0; i < px.length; i++) {
            if (label[i] != 0) {
                first = i;
                break;
            }
        }
        seedIdx[0] = first;
        setCenter(centers[0], px[first]);
        int used = 1;
        for (; used < k; used++) {
            // farthest-point seeding
            float best = -1;
            int bi = -1;
            for (int i = 0; i < px.length; i += 3) {
                if (label[i] == 0) continue;
                float d = Float.MAX_VALUE;
                for (int c = 0; c < used; c++) d = Math.min(d, dist(centers[c], px[i]));
                if (d > best) {
                    best = d;
                    bi = i;
                }
            }
            if (bi < 0 || best < 28 * 28) break; // no pixel is clearly a new colour: stop adding
            setCenter(centers[used], px[bi]);
        }
        k = used;
        // Six rounds of k-means: assign every pixel to its nearest centre, move each centre to the
        // mean of its pixels. Six is enough for icons, which have few, flat colours.
        int[] cls = new int[n * n];
        for (int it = 0; it < 6; it++) {
            float[][] sum = new float[k][3];
            int[] cnt = new int[k];
            for (int i = 0; i < px.length; i++) {
                if (label[i] == 0) continue;
                int c = nearest(centers, k, px[i]);
                cls[i] = c;
                sum[c][0] += (px[i] >> 16) & 255;
                sum[c][1] += (px[i] >> 8) & 255;
                sum[c][2] += px[i] & 255;
                cnt[c]++;
            }
            for (int c = 0; c < k; c++) {
                if (cnt[c] == 0) continue;
                centers[c][0] = sum[c][0] / cnt[c];
                centers[c][1] = sum[c][1] / cnt[c];
                centers[c][2] = sum[c][2] / cnt[c];
            }
        }
        int[] count = new int[k];
        for (int i = 0; i < px.length; i++) if (label[i] != 0) count[cls[i]]++;
        // Shading: two clearly coloured clusters of the same hue are one surface (long shadows,
        // highlights, gradients). Fold the smaller into the larger.
        float[][] avg = new float[k][3];
        for (int i = 0; i < px.length; i++) {
            if (label[i] == 0) continue;
            int o = orig[i];
            avg[cls[i]][0] += (o >> 16) & 255;
            avg[cls[i]][1] += (o >> 8) & 255;
            avg[cls[i]][2] += o & 255;
        }
        float[][] chsv = new float[k][3];
        for (int c = 0; c < k; c++) {
            if (count[c] == 0) continue;
            rgbToHsv(Math.round(avg[c][0] / count[c]), Math.round(avg[c][1] / count[c]),
                    Math.round(avg[c][2] / count[c]), chsv[c]);
        }
        int[] into = new int[k];
        for (int c = 0; c < k; c++) into[c] = c;
        for (int a1 = 0; a1 < k; a1++) {
            for (int b1 = a1 + 1; b1 < k; b1++) {
                if (count[a1] == 0 || count[b1] == 0) continue;
                boolean colourful = chsv[a1][1] > 0.3f && chsv[b1][1] > 0.3f
                        && chsv[a1][2] > 0.2f && chsv[b1][2] > 0.2f;
                float dh = Math.abs(chsv[a1][0] - chsv[b1][0]);
                dh = Math.min(dh, 360f - dh);
                // Shadows change brightness; pale details (a light-blue picture on a blue page) change
                // saturation and must stay.
                boolean sameSat = Math.abs(chsv[a1][1] - chsv[b1][1]) < 0.22f;
                // Two vivid clusters within 22 degrees of hue are one colour in light and shade.
                if (colourful && sameSat && dh < 22f) {
                    int big = count[a1] >= count[b1] ? a1 : b1, small = big == a1 ? b1 : a1;
                    into[small] = into[big];
                }
            }
        }
        for (int i = 0; i < px.length; i++) {
            if (label[i] != 0) cls[i] = into[cls[i]];
        }
        java.util.Arrays.fill(count, 0);
        for (int i = 0; i < px.length; i++) if (label[i] != 0) count[cls[i]]++;
        // A full-bleed icon whose biggest colour covers most of it is a plate: treat as background.
        int biggest = 0;
        for (int c = 1; c < k; c++) if (count[c] > count[biggest]) biggest = c;
        // Many icons are a symbol on a coloured disc or rounded square. If the icon fills most of
        // the canvas and one colour covers at least 40% of it, that colour is the plate: treat it
        // as background so the symbol on it gets traced, not the plate.
        boolean plate = opaque > n * n * 0.5f && count[biggest] > opaque * 0.4f;
        if (plateOut != null) plateOut[0] = plate;
        for (int i = 0; i < px.length; i++) {
            if (label[i] == 0) continue;
            label[i] = plate && cls[i] == biggest ? 0 : cls[i] + 1;
        }
        cleanup(label, n, k + 1);
        return label;
    }

    /** Standard RGB to HSV: hue in degrees, saturation and value from 0 to 1. */
    private static void rgbToHsv(int r, int g, int b, float[] out) {
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0;
        if (d > 0) {
            if (max == r) h = 60f * (((g - b) / d) % 6f);
            else if (max == g) h = 60f * ((b - r) / d + 2f);
            else h = 60f * ((r - g) / d + 4f);
        }
        if (h < 0) h += 360f;
        out[0] = h;
        out[1] = max == 0 ? 0 : d / max;
        out[2] = max / 255f;
    }

    /** Clamps to 0..255. */
    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    private static void setCenter(float[] c, int p) {
        c[0] = (p >> 16) & 255;
        c[1] = (p >> 8) & 255;
        c[2] = p & 255;
    }

    /** Squared colour distance between a cluster centre and a pixel. */
    private static float dist(float[] c, int p) {
        float r = ((p >> 16) & 255) - c[0], g = ((p >> 8) & 255) - c[1], b = (p & 255) - c[2];
        return r * r + g * g + b * b;
    }

    /** Index of the cluster centre closest to a pixel. */
    private static int nearest(float[][] centers, int k, int p) {
        int best = 0;
        float bd = Float.MAX_VALUE;
        for (int c = 0; c < k; c++) {
            float d = dist(centers[c], p);
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    /** Majority filter, then folds specks smaller than ~0.4% of the icon into their surroundings. */
    private static void cleanup(int[] label, int n, int labels) {
        // Pass 1, majority filter: a pixel takes the label most of its 3x3 neighbourhood has, if at
        // least 5 of 9 agree. This removes anti-aliasing fringes and single stray pixels. It reads
        // from a copy so results don't feed into their neighbours.
        int[] copy = label.clone();
        int[] votes = new int[labels + 1];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                java.util.Arrays.fill(votes, 0);
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        int v = xx < 0 || yy < 0 || xx >= n || yy >= n ? 0 : copy[yy * n + xx];
                        votes[v]++;
                    }
                }
                int best = copy[y * n + x];
                for (int v = 0; v <= labels; v++) if (votes[v] > votes[best]) best = v;
                label[y * n + x] = votes[best] >= 5 ? best : copy[y * n + x]; // 5 of the 9 pixels
            }
        }
        // Pass 2: flood-fill each connected piece, counting the labels around its edge (the image
        // border counts as background). Pieces smaller than minArea take on the label they touch
        // most, so specks merge into whatever surrounds them.
        int minArea = Math.max(6, Math.round(n * n * 0.004f));
        int[] comp = new int[n * n];
        java.util.Arrays.fill(comp, -1);
        int[] stack = new int[n * n];
        ArrayList<Integer> members = new ArrayList<>();
        for (int start = 0; start < n * n; start++) {
            if (comp[start] >= 0 || label[start] == 0) continue;
            int lab = label[start];
            members.clear();
            int sp = 0;
            stack[sp++] = start;
            comp[start] = start;
            int[] around = new int[labels + 1];
            while (sp > 0) {
                int i = stack[--sp];
                members.add(i);
                int x = i % n, y = i / n;
                int[] nb = {x > 0 ? i - 1 : -1, x < n - 1 ? i + 1 : -1, y > 0 ? i - n : -1, y < n - 1 ? i + n : -1};
                for (int j : nb) {
                    if (j < 0) {
                        around[0]++;
                        continue;
                    }
                    if (label[j] == lab) {
                        if (comp[j] < 0) {
                            comp[j] = start;
                            stack[sp++] = j;
                        }
                    } else {
                        around[label[j]]++;
                    }
                }
            }
            if (members.size() < minArea) {
                int to = 0;
                for (int v = 0; v <= labels; v++) if (v != lab && around[v] > around[to]) to = v;
                for (int i : members) label[i] = to;
            }
        }
    }

    // ---- contours (marching squares) -----------------------------------------------------------------

    /**
     * Marching squares: the outlines of the true areas in a mask, as closed polylines through edge
     * midpoints. The mask is treated as padded with false, so every outline closes.
     */
    static List<float[]> contours(boolean[] mask, int n) {
        int w = n + 3; // key space covers the one-pixel padding on every side
        HashMap<Integer, int[]> adj = new HashMap<>();
        for (int y = -1; y < n; y++) {
            for (int x = -1; x < n; x++) {
                int tl = at(mask, n, x, y), tr = at(mask, n, x + 1, y);
                int br = at(mask, n, x + 1, y + 1), bl = at(mask, n, x, y + 1);
                int c = tl * 8 + tr * 4 + br * 2 + bl;
                if (c == 0 || c == 15) continue;
                int t = hKey(w, x, y), b = hKey(w, x, y + 1), l = vKey(w, x, y), r = vKey(w, x + 1, y);
                switch (c) {
                    case 1: link(adj, l, b); break;
                    case 2: link(adj, b, r); break;
                    case 3: link(adj, l, r); break;
                    case 4: link(adj, t, r); break;
                    case 5: link(adj, l, b); link(adj, t, r); break;
                    case 6: link(adj, t, b); break;
                    case 7: link(adj, t, l); break;
                    case 8: link(adj, t, l); break;
                    case 9: link(adj, t, b); break;
                    case 10: link(adj, t, l); link(adj, b, r); break;
                    case 11: link(adj, t, r); break;
                    case 12: link(adj, l, r); break;
                    case 13: link(adj, b, r); break;
                    case 14: link(adj, l, b); break;
                    default: break;
                }
            }
        }
        ArrayList<float[]> out = new ArrayList<>();
        HashMap<Integer, Boolean> seen = new HashMap<>();
        for (Integer startKey : adj.keySet()) {
            if (seen.containsKey(startKey)) continue;
            ArrayList<Integer> chain = new ArrayList<>();
            int prev = Integer.MIN_VALUE, cur = startKey;
            while (true) {
                seen.put(cur, Boolean.TRUE);
                chain.add(cur);
                int[] nb = adj.get(cur);
                int next = nb[0] != prev ? nb[0] : nb[1];
                if (nb[1] == Integer.MIN_VALUE) break; // open end (should not happen with padding)
                if (next == startKey || seen.containsKey(next)) break;
                prev = cur;
                cur = next;
            }
            float[] poly = new float[chain.size() * 2];
            for (int i = 0; i < chain.size(); i++) {
                int key = chain.get(i);
                boolean vertical = (key & 1) == 1;
                int cell = key >> 1;
                int cx = cell % w - 1, cy = cell / w - 1;
                poly[2 * i] = vertical ? cx : cx + 0.5f;
                poly[2 * i + 1] = vertical ? cy + 0.5f : cy;
            }
            out.add(poly);
        }
        return out;
    }

    /** 1 inside the mask, 0 inside or outside the padding. */
    private static int at(boolean[] m, int n, int x, int y) {
        return x < 0 || y < 0 || x >= n || y >= n || !m[y * n + x] ? 0 : 1;
    }

    /** Midpoint of the horizontal edge from (x,y) to (x+1,y). */
    private static int hKey(int w, int x, int y) {
        return ((y + 1) * w + (x + 1)) << 1;
    }

    /** Midpoint of the vertical edge from (x,y) to (x,y+1). */
    private static int vKey(int w, int x, int y) {
        return (((y + 1) * w + (x + 1)) << 1) | 1;
    }

    /** Joins two edge midpoints with a line segment. */
    private static void link(HashMap<Integer, int[]> adj, int a, int b) {
        add(adj, a, b);
        add(adj, b, a);
    }

    /** Records {@code b} as a neighbour of {@code a}; every midpoint has exactly two. */
    private static void add(HashMap<Integer, int[]> adj, int a, int b) {
        int[] nb = adj.get(a);
        if (nb == null) {
            nb = new int[]{b, Integer.MIN_VALUE};
            adj.put(a, nb);
        } else {
            nb[1] = b;
        }
    }

    // ---- simplify and smooth ------------------------------------------------------------------------

    /** Ramer-Douglas-Peucker on a closed polyline. */
    static float[] simplify(float[] p, float eps) {
        int n = p.length / 2;
        if (n < 4) return p;
        boolean[] keep = new boolean[n];
        // split the loop at its two farthest-apart points
        int far = 0;
        float fd = -1;
        for (int i = 1; i < n; i++) {
            float dx = p[2 * i] - p[0], dy = p[2 * i + 1] - p[1];
            if (dx * dx + dy * dy > fd) {
                fd = dx * dx + dy * dy;
                far = i;
            }
        }
        keep[0] = keep[far] = true;
        rdp(p, 0, far, eps, keep, n);
        rdp(p, far, n, eps, keep, n);
        int m = 0;
        for (boolean k : keep) if (k) m++;
        float[] out = new float[m * 2];
        int j = 0;
        for (int i = 0; i < n; i++) {
            if (!keep[i]) continue;
            out[j++] = p[2 * i];
            out[j++] = p[2 * i + 1];
        }
        return out;
    }

    /**
     * Recursive step of Ramer-Douglas-Peucker: keeps the point farthest from the a-b chord if it is
     * more than eps away, then repeats on both halves.
     */
    private static void rdp(float[] p, int a, int b, float eps, boolean[] keep, int n) {
        if (b - a < 2) return;
        float ax = p[2 * a], ay = p[2 * a + 1];
        float bx = p[2 * (b % n)], by = p[2 * (b % n) + 1];
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float best = -1;
        int bi = -1;
        for (int i = a + 1; i < b; i++) {
            float px = p[2 * i] - ax, py = p[2 * i + 1] - ay;
            float d = len < 1e-4f ? (float) Math.sqrt(px * px + py * py) : Math.abs(px * dy - py * dx) / len;
            if (d > best) {
                best = d;
                bi = i;
            }
        }
        if (best > eps) {
            keep[bi] = true;
            rdp(p, a, bi, eps, keep, n);
            rdp(p, bi, b, eps, keep, n);
        }
    }

    /** One round of Chaikin corner cutting on a closed polyline: softens the pixel staircase. */
    static float[] smooth(float[] p) {
        int n = p.length / 2;
        if (n < 3) return p;
        float[] out = new float[n * 4];
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float x0 = p[2 * i], y0 = p[2 * i + 1], x1 = p[2 * j], y1 = p[2 * j + 1];
            out[4 * i] = 0.75f * x0 + 0.25f * x1;
            out[4 * i + 1] = 0.75f * y0 + 0.25f * y1;
            out[4 * i + 2] = 0.25f * x0 + 0.75f * x1;
            out[4 * i + 3] = 0.25f * y0 + 0.75f * y1;
        }
        return out;
    }

    /** Length of a closed polyline. */
    static float perimeter(float[] p) {
        float s = 0;
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float dx = p[2 * j] - p[2 * i], dy = p[2 * j + 1] - p[2 * i + 1];
            s += (float) Math.sqrt(dx * dx + dy * dy);
        }
        return s;
    }
}
