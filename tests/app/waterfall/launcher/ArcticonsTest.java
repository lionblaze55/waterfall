/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Decodes every bundled Arcticons icon and checks the data is sane. Run with tests/run.sh. */
public class ArcticonsTest {
    public static void main(String[] a) throws Exception {
        RandomAccessFile f = new RandomAccessFile("../app/src/main/assets/arcticons/icons.bin", "r");
        ByteBuffer b = f.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, f.length());
        ArcticonsPack p = ArcticonsPack.fromBuffer(b);
        if (p == null) throw new AssertionError("bad magic");
        final int[] bad = {0};
        final float[] range = {Float.MAX_VALUE, -Float.MAX_VALUE};
        final int[] ops = {0}, shapes = {0};
        for (int i = 0; i < p.count(); i++) {
            p.decode(i, new ArcticonsPack.Sink() {
                void pt(float x, float y) {
                    ops[0]++;
                    range[0] = Math.min(range[0], Math.min(x, y));
                    range[1] = Math.max(range[1], Math.max(x, y));
                    if (x < -24 || y < -24 || x > 72 || y > 72 || Float.isNaN(x) || Float.isNaN(y)) bad[0]++;
                }

                public void shape(boolean stroke, boolean fill, float sw) {
                    shapes[0]++;
                    if (!stroke && !fill) bad[0]++;
                }

                public void move(float x, float y) { pt(x, y); }

                public void line(float x, float y) { pt(x, y); }

                public void quad(float x1, float y1, float x2, float y2) { pt(x1, y1); pt(x2, y2); }

                public void cubic(float x1, float y1, float x2, float y2, float x3, float y3) {
                    pt(x1, y1); pt(x2, y2); pt(x3, y3);
                }

                public void close() { }

                public void endShape() { }
            });
        }
        boolean found = p.find("firefox") >= 0 && p.find("signal") >= 0 && p.find("calendar_10") >= 0
                && p.find("no_such_icon_xyz") < 0;
        System.out.printf("decoded %d icons, %d shapes, %d points, coords %.1f..%.1f, out of range %d, lookup %s%n",
                p.count(), shapes[0], ops[0], range[0], range[1], bad[0], found ? "ok" : "FAIL");
        if (bad[0] > 0 || !found || p.count() != 15459) {
            System.out.println("FAILED");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
