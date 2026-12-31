/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.util.Locale;

/** Reads what the user types into Go to Offset. */
public final class HexOffsets {

    private HexOffsets() {}

    /**
     * Understands a decimal number ({@code 1024}), hex with a prefix ({@code 0x400} or {@code $400}) or
     * with letters in it ({@code 4A0}), and {@code +n} or {@code -n} from the current offset. The result
     * is kept inside the content, from 0 to {@code length} inclusive. Returns null if the text is not a number.
     */
    public static Long parse(String text, long current, long length) {
        String s = text == null ? "" : text.strip().replace("_", "").replace(",", "");
        if (s.isEmpty()) return null;
        int sign = 0;
        if (s.charAt(0) == '+' || s.charAt(0) == '-') {
            sign = s.charAt(0) == '-' ? -1 : 1;
            s = s.substring(1).strip();
            if (s.isEmpty()) return null;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        int radix = 10;
        if (lower.startsWith("0x")) {
            radix = 16;
            lower = lower.substring(2);
        } else if (lower.startsWith("$")) {
            radix = 16;
            lower = lower.substring(1);
        } else if (lower.matches(".*[a-f].*")) {
            radix = 16;
        }
        if (lower.isEmpty()) return null;
        long value;
        try {
            value = Long.parseLong(lower, radix);
        } catch (NumberFormatException e) {
            return null;
        }
        if (value < 0) return null;
        long target = sign == 0 ? value : current + sign * value;
        return Math.max(0, Math.min(target, length));
    }
}
