/*
 * Waterfall Launcher
 *
 * Adapted from KISS Launcher (https://github.com/Neamar/KISS): utils/calculator/Tokenizer,
 * ShuntingYard and Calculator, dataprovider/simpleprovider/CalculatorProvider and TimerProvider,
 * and the phone pattern in utils/PhoneUtils.
 * Copyright (C) Neamar and KISS contributors, GPL-3.0-or-later.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Quick answers typed into search: arithmetic, timer durations and phone numbers. */
final class Calculator {
    private Calculator() {}

    private static final Pattern COMPUTABLE = Pattern.compile("^[\\-.,\\d+*×x/÷^'()%]+$");
    private static final Pattern NUMBER_ONLY = Pattern.compile("^\\+?[.,()\\d]+$");
    private static final Pattern TRAILING_PERCENT = Pattern.compile("^([^%]+?)([+\\-])(\\d+(?:[.,]\\d+)?)%$");
    private static final Pattern TIMER = Pattern.compile(
            "^(?:\\s*([0-9]*\\.?[0-9]+)\\s*h)?"
                    + "(?:\\s*([0-9]*\\.?[0-9]+)\\s*m(?:in)?)?"
                    + "(?:\\s*([0-9]*\\.?[0-9]+)\\s*s)?\\s*$",
            Pattern.CASE_INSENSITIVE);
    // '+' only at the start or right after '*' / '#', so 12*3+4 is not a phone number.
    private static final Pattern PHONE = Pattern.compile("^(?=.{3,}$)\\+?(?:[0-9 ]|[*#]\\+?)+$");
    private static final BigDecimal HUNDRED = new BigDecimal(100);

    // ---- arithmetic --------------------------------------------------------------------------

    /** @return the value of an arithmetic query, or null if the query is not arithmetic */
    static BigDecimal compute(String query) {
        // Cheap filters first, so ordinary searches never reach the parser: at least three
        // characters, only calculator characters, and not just a number on its own (that would turn
        // every phone number or year into a "result").
        String q = query.replaceAll("\\s+", "");
        if (q.length() < 3 || !COMPUTABLE.matcher(q).matches() || NUMBER_ONLY.matcher(q).matches()) return null;
        // Shop-style percentages: "80+15%" means 80 plus 15% of 80 (92), not 80 + (15 mod ...).
        // Only a final "+n%" or "-n%" is read this way; a % anywhere else is the remainder
        // operator.
        Matcher pm = TRAILING_PERCENT.matcher(q);
        if (pm.matches()) {
            BigDecimal base = evaluate(pm.group(1));
            if (base == null) return null;
            BigDecimal pct = new BigDecimal(pm.group(3).replace(',', '.'));
            BigDecimal delta = base.multiply(pct).divide(HUNDRED, MathContext.DECIMAL32);
            return "+".equals(pm.group(2)) ? base.add(delta) : base.subtract(delta);
        }
        return evaluate(q);
    }

    /**
     * Rounds to 16 significant digits and drops trailing zeros: "2.5", "1024",
     * "0.3333333333333333".
     */
    static String format(BigDecimal v) {
        // stripTrailingZeros turns 1000 into 1E+3, so whole numbers that still fit in 16 digits are
        // put back to scale 0. Only huge values keep scientific notation.
        BigDecimal r = v.round(MathContext.DECIMAL64).stripTrailingZeros();
        if (r.scale() < 0 && r.precision() - r.scale() <= 16) r = r.setScale(0);
        String s = r.abs().compareTo(new BigDecimal("1e16")) >= 0 ? r.toString() : r.toPlainString();
        return s;
    }

    private static final int SUM = 0, SUB = 1, MUL = 2, DIV = 3, EXP = 4, MOD = 5, UPLUS = 8, UMINUS = 9,
            NUM = 16, OPEN = 17, CLOSE = 18;

    /** A number, operator or bracket. Unary plus and minus are separate operator types. */
    private static final class Token {
        final int type;
        final BigDecimal number;

        Token(int type, BigDecimal number) {
            this.type = type;
            this.number = number;
        }

        /**
         * Binding strength for the shunting-yard algorithm: unary signs, then powers, then * / %,
         * then + -.
         */
        int precedence() {
            switch (type) {
                case UPLUS:
                case UMINUS:
                    return 4;
                case SUM:
                case SUB:
                    return 1;
                case MUL:
                case DIV:
                case MOD:
                    return 2;
                case EXP:
                    return 3;
                default:
                    return -1;
            }
        }

        /** Unary signs group right to left ("--5" is 5); everything else groups left to right. */
        boolean rightAssoc() {
            return type == UPLUS || type == UMINUS;
        }
    }

    /**
     * Tokenises, converts to postfix and runs an expression; null if it is malformed or divides by
     * zero.
     */
    private static BigDecimal evaluate(String expr) {
        try {
            ArrayDeque<Token> infix = tokenize(expr);
            if (infix == null) return null;
            ArrayDeque<Token> postfix = toPostfix(infix);
            if (postfix == null) return null;
            return run(postfix);
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }

    /** Digits, decimal points (either "." or ","), exponent "E" and the "'" thousands separator. */
    private static boolean partOfNumber(char c) {
        return Character.isDigit(c) || c == '.' || c == ',' || c == 'E' || c == '\'';
    }

    /**
     * Splits an expression into tokens. A + or - is unary when nothing that ends a value comes
     * before it.
     */
    private static ArrayDeque<Token> tokenize(String e) {
        ArrayDeque<Token> out = new ArrayDeque<>();
        for (int i = 0; i < e.length(); i++) {
            char c = e.charAt(i);
            Token last = out.peekLast();
            // A sign is binary ("5-3") only when it follows a number or ")". Otherwise it is a
            // unary sign ("-3", "2*-3", "(-3)").
            boolean afterValue = last != null && (last.type == NUM || last.type == CLOSE);
            Token t;
            switch (c) {
                case '+':
                    t = new Token(afterValue ? SUM : UPLUS, null);
                    break;
                case '-':
                    t = new Token(afterValue ? SUB : UMINUS, null);
                    break;
                case '*':
                    // "**" is an alternative way to write a power.
                    if (i + 1 < e.length() && e.charAt(i + 1) == '*') {
                        i++;
                        t = new Token(EXP, null);
                    } else {
                        t = new Token(MUL, null);
                    }
                    break;
                case '×':
                case 'x':
                    t = new Token(MUL, null);
                    break;
                case '/':
                case '÷':
                    t = new Token(DIV, null);
                    break;
                case '^':
                    t = new Token(EXP, null);
                    break;
                case '%':
                    t = new Token(MOD, null);
                    break;
                case '(':
                    t = new Token(OPEN, null);
                    break;
                case ')':
                    t = new Token(CLOSE, null);
                    break;
                default: {
                    // Anything else must start a number. Read the whole run of number characters,
                    // drop "'" thousands separators and accept "," as the decimal point. Two
                    // decimal points ("1.2.3") is not a number.
                    if (!partOfNumber(c)) return null;
                    StringBuilder b = new StringBuilder().append(c);
                    while (i + 1 < e.length() && partOfNumber(e.charAt(i + 1))) b.append(e.charAt(++i));
                    String n = b.toString().replace("'", "").replace(',', '.');
                    if (n.indexOf('.') != n.lastIndexOf('.')) return null;
                    t = new Token(NUM, new BigDecimal(n));
                }
            }
            out.addLast(t);
        }
        return out;
    }

    /**
     * Dijkstra's shunting-yard algorithm: infix tokens to postfix (reverse Polish), or null if
     * brackets don't match.
     */
    private static ArrayDeque<Token> toPostfix(ArrayDeque<Token> infix) {
        ArrayDeque<Token> out = new ArrayDeque<>();
        ArrayDeque<Token> ops = new ArrayDeque<>();
        for (Token t : infix) {
            if (t.type == NUM) {
                out.add(t);
            } else if (t.type == OPEN) {
                ops.push(t);
            // Pop operators until the matching "(". Running out first means an unmatched ")".
            } else if (t.type == CLOSE) {
                if (ops.isEmpty()) return null;
                while (ops.peek().type != OPEN) {
                    out.add(ops.pop());
                    if (ops.isEmpty()) return null;
                }
                ops.pop();
            } else {
                // Before pushing an operator, move to the output every stacked operator that binds
                // at least as tightly (left-associative) or strictly more tightly
                // (right-associative). Note that ^ is treated as left-associative here, so 2^3^2 is
                // (2^3)^2 = 64, and unary minus binds tighter than ^, so -2^2 is 4.
                while (!ops.isEmpty() && ops.peek().type != OPEN) {
                    int p1 = t.precedence(), p2 = ops.peek().precedence();
                    if ((!t.rightAssoc() && p1 <= p2) || (t.rightAssoc() && p1 < p2)) out.add(ops.pop());
                    else break;
                }
                ops.push(t);
            }
        }
        while (!ops.isEmpty()) {
            Token t = ops.pop();
            // A "(" left on the stack at the end was never closed.
            if (t.type == OPEN) return null;
            out.add(t);
        }
        return out;
    }

    private static BigDecimal run(ArrayDeque<Token> postfix) {
        // Standard postfix evaluation with a value stack. BigDecimal keeps 0.1+0.2 exact; division
        // and remainder round to 16 significant digits (DECIMAL64), and powers go through double
        // because BigDecimal has no fractional power.
        ArrayDeque<BigDecimal> st = new ArrayDeque<>();
        for (Token t : postfix) {
            if (t.type == NUM) {
                st.push(t.number);
                continue;
            }
            if (t.type == UPLUS || t.type == UMINUS) {
                if (st.isEmpty()) return null;
                if (t.type == UMINUS) st.push(st.pop().negate());
                continue;
            }
            if (st.size() < 2) return null;
            BigDecimal b = st.pop(), a = st.pop();
            switch (t.type) {
                case SUM:
                    st.push(a.add(b));
                    break;
                case SUB:
                    st.push(a.subtract(b));
                    break;
                case MUL:
                    st.push(a.multiply(b));
                    break;
                case DIV:
                    st.push(a.divide(b, MathContext.DECIMAL64));
                    break;
                case MOD:
                    st.push(a.remainder(b, MathContext.DECIMAL64));
                    break;
                case EXP: {
                    double p = StrictMath.pow(a.doubleValue(), b.doubleValue());
                    if (Double.isNaN(p) || Double.isInfinite(p)) return null;
                    st.push(new BigDecimal(p));
                    break;
                }
                default:
                    return null;
            }
        }
        // Exactly one value left means the expression was complete ("3 4" or "3+" leave the wrong
        // count).
        return st.size() == 1 ? st.pop() : null;
    }

    // ---- timers and phone numbers ----------------------------------------------------------------

    /** "5m", "1h 30m", "45s", "2 min" in seconds, or -1. */
    static int timerSeconds(String query) {
        if (query == null || query.trim().length() == 0) return -1;
        // Each of the hours, minutes and seconds parts is optional, but at least one must be
        // present. Fractions are allowed ("1.5h") and rounded up to whole seconds. Android timers
        // top out at 24 hours, so longer ones are rejected.
        Matcher m = TIMER.matcher(query.trim());
        if (!m.matches() || (m.group(1) == null && m.group(2) == null && m.group(3) == null)) return -1;
        try {
            double h = m.group(1) == null ? 0 : Double.parseDouble(m.group(1));
            double min = m.group(2) == null ? 0 : Double.parseDouble(m.group(2));
            double s = m.group(3) == null ? 0 : Double.parseDouble(m.group(3));
            long total = (long) Math.ceil(h * 3600 + min * 60 + s);
            return total <= 0 || total > 24L * 3600L ? -1 : (int) total;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** "1 h 30 min", "45 s": how a timer length is shown in search. */
    static String formatDuration(int seconds) {
        int h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        StringBuilder b = new StringBuilder();
        if (h > 0) b.append(h).append(" h ");
        if (m > 0) b.append(m).append(" min ");
        if (s > 0) b.append(s).append(" s");
        return b.toString().trim();
    }

    /**
     * True for something dialable: at least 3 characters of digits and spaces, optionally starting
     * with +, with * and # allowed for service codes such as *#06#.
     */
    static boolean isPhoneNumber(String q) {
        return q != null && PHONE.matcher(q.trim()).matches();
    }
}
