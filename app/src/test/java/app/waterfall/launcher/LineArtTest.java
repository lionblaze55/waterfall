/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Tracing line icons from simple drawings. Pictures are 128 x 128 pixels, colours 0xAARRGGBB. */
public class LineArtTest {
    private static final int N = 128;

    private static int[] disk() {
        int[] px = new int[N * N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (Math.hypot(x - 64, y - 64) < 40) px[y * N + x] = 0xFF2266DD;
            }
        }
        return px;
    }

    private static void fill(int[] px, int left, int top, int right, int bottom, int color) {
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) px[y * N + x] = color;
        }
    }

    @Test
    public void anEmptyIconGivesNothing() {
        assertTrue(LineArt.trace(new int[N * N], N, LineArt.COLOR).isEmpty());
    }

    @Test
    public void aDiskBecomesOneClosedOutline() {
        LineArt.Result r = LineArt.trace(disk(), N, LineArt.COLOR);
        assertEquals(1, r.lines.size());
        assertTrue(r.closed.get(0));
        assertEquals("as wide as the disk", 79, r.maxX - r.minX, 3);
    }

    @Test
    public void aThinBarBecomesOneOpenLine() {
        int[] px = new int[N * N];
        fill(px, 20, 60, 108, 66, 0xFFEE3333);
        LineArt.Result r = LineArt.trace(px, N, LineArt.COLOR);
        assertEquals(1, r.lines.size());
        assertFalse(r.closed.get(0));
    }

    @Test
    public void shadowsAreNotOutlined() {
        // A blue plate, half of it in shadow (same colour, darker), with a white square on top. Only
        // the plate and the square should be drawn.
        int[] px = new int[N * N];
        for (int y = 4; y < 124; y++) {
            for (int x = 4; x < 124; x++) px[y * N + x] = x + y > 128 ? 0xFF1A4FA0 : 0xFF2E7BE6;
        }
        fill(px, 45, 45, 84, 84, 0xFFFFFFFF);
        assertEquals(2, LineArt.trace(px, N, LineArt.COLOR).lines.size());
    }

    @Test
    public void singleColourLayersAreTraced() {
        assertEquals(1, LineArt.trace(disk(), N, LineArt.MONO).lines.size());
    }
}
