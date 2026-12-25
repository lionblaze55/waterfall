/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;

/** The bundled Arcticons file (assets/arcticons/icons.bin, made by tools/arcticons). */
public class ArcticonsTest {
    private ArcticonsPack pack;

    @Before
    public void open() throws Exception {
        // tools/test.sh runs the tests from the top folder of the project.
        pack = ArcticonsPack.fromBuffer(ByteBuffer.wrap(
                Files.readAllBytes(Paths.get("app/src/main/assets/arcticons/icons.bin"))));
        assertNotNull("not an icons.bin file", pack);
    }

    @Test
    public void findsIconsByName() {
        assertEquals(15459, pack.count());
        assertTrue(pack.find("firefox") >= 0);
        assertTrue(pack.find("calendar_10") >= 0);
        assertTrue(pack.find("no_such_icon_xyz") < 0);
    }

    @Test
    public void everyIconCanBeDrawn() {
        for (int i = 0; i < pack.count(); i++) pack.decode(i, new Checker(i));
    }

    /** Stands in for the canvas: every shape must be visible and near its 48 x 48 square. */
    private static final class Checker implements ArcticonsPack.Sink {
        private final int icon;

        Checker(int icon) {
            this.icon = icon;
        }

        private void point(float x, float y) {
            assertTrue("icon " + icon + " draws at " + x + "," + y, x >= -24 && y >= -24 && x <= 72 && y <= 72);
        }

        @Override
        public void shape(boolean stroke, boolean fill, float width) {
            assertFalse("icon " + icon + " has an invisible shape", !stroke && !fill);
        }

        @Override
        public void move(float x, float y) {
            point(x, y);
        }

        @Override
        public void line(float x, float y) {
            point(x, y);
        }

        @Override
        public void quad(float x1, float y1, float x2, float y2) {
            point(x1, y1);
            point(x2, y2);
        }

        @Override
        public void cubic(float x1, float y1, float x2, float y2, float x3, float y3) {
            point(x1, y1);
            point(x2, y2);
            point(x3, y3);
        }

        @Override
        public void close() {
        }

        @Override
        public void endShape() {
        }
    }
}
