/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.math.BigDecimal;

/** Quick answers in search: sums, timers and phone numbers. */
public class CalculatorTest {
    /** The answer as shown, or null when the text isn't a sum. */
    private static String answer(String text) {
        BigDecimal v = Calculator.compute(text);
        return v == null ? null : Calculator.format(v);
    }

    @Test
    public void sums() {
        assertEquals("36", answer("12*3"));
        assertEquals("times before plus", "14", answer("2 + 3 * 4"));
        assertEquals("20", answer("(2+3)*4"));
        assertEquals("1024", answer("2^10"));
        assertEquals("2.5", answer("10/4"));
        assertEquals("0.3333333333333333", answer("1/3"));
        assertEquals("-3", answer("-5+2"));
        assertEquals("comma as decimal point", "3", answer("1,5*2"));
        assertEquals("a percentage of what came before", "92", answer("80+15%"));
    }

    @Test
    public void notSums() {
        for (String text : new String[]{"12345", "(2+3", "1/0", "maps"}) assertNull(text, answer(text));
    }

    @Test
    public void timers() {
        assertEquals(300, Calculator.timerSeconds("5m"));
        assertEquals(5400, Calculator.timerSeconds("1h 30m"));
        assertEquals(45, Calculator.timerSeconds("45 s"));
        assertEquals(120, Calculator.timerSeconds("2 min"));
        assertEquals("not a timer", -1, Calculator.timerSeconds("maps"));
        assertEquals("no unit", -1, Calculator.timerSeconds("5"));
    }

    @Test
    public void phoneNumbers() {
        assertTrue(Calculator.isPhoneNumber("+1 555 123 4567"));
        assertTrue(Calculator.isPhoneNumber("*#06#"));
        assertFalse(Calculator.isPhoneNumber("12*3+4"));
        assertFalse(Calculator.isPhoneNumber("signal"));
    }
}
