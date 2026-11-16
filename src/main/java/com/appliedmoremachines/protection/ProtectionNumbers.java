package com.appliedmoremachines.protection;

import java.util.Locale;
import java.util.OptionalLong;

/** Decimal integer quantities; never parse through a floating point value. */
public final class ProtectionNumbers {
    private ProtectionNumbers() {}
    public static OptionalLong parse(String text) {
        if (text == null || !text.matches("[0-9]{1,19}[kKmMgGtTeE]?")) return OptionalLong.empty();
        String value = text.toLowerCase(Locale.ROOT);
        char last = value.charAt(value.length() - 1);
        long multiplier = switch (last) {
            case 'k' -> 1_000L; case 'm' -> 1_000_000L; case 'g' -> 1_000_000_000L;
            case 't' -> 1_000_000_000_000L; case 'e' -> 1_000_000_000_000_000_000L; default -> 1;
        };
        try {
            long number = Long.parseLong(multiplier == 1 ? value : value.substring(0, value.length() - 1));
            return OptionalLong.of(Math.multiplyExact(number, multiplier));
        } catch (NumberFormatException | ArithmeticException ex) { return OptionalLong.empty(); }
    }
    public static long add(long a, long b) { return b > Long.MAX_VALUE - a ? Long.MAX_VALUE : a + b; }
}
