/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.io.ByteArrayOutputStream;
import java.util.Locale;

/** Turns bytes and offsets into hex text and back. */
public final class HexFormat {

    private HexFormat() {}

    private static final char[] UPPER = "0123456789ABCDEF".toCharArray();
    private static final char[] LOWER = "0123456789abcdef".toCharArray();

    /** Two hex digits for a byte. */
    public static String byteHex(int b, boolean upper) {
        char[] d = upper ? UPPER : LOWER;
        return new String(new char[]{d[(b >> 4) & 0xF], d[b & 0xF]});
    }

    /** The offset in hex with leading zeros up to {@code digits} digits. */
    public static String offsetHex(long offset, int digits, boolean upper) {
        String s = Long.toHexString(offset);
        if (upper) s = s.toUpperCase(Locale.ROOT);
        return s.length() >= digits ? s : "0".repeat(digits - s.length()) + s;
    }

    /** How many hex digits the offset column needs: 8, or 16 for content over 4 gigabytes. */
    public static int offsetDigits(long length) {
        return length > 0xFFFF_FFFFL ? 16 : 8;
    }

    /** Bytes as hex pairs separated by single spaces, such as {@code DE AD BE EF}. */
    public static String toHex(byte[] data, int off, int len, boolean upper) {
        StringBuilder sb = new StringBuilder(len * 3);
        for (int i = 0; i < len; i++) {
            if (i > 0) sb.append(' ');
            sb.append(byteHex(data[off + i], upper));
        }
        return sb.toString();
    }

    /**
     * Reads hex text such as {@code DE AD BE EF}, {@code deadbeef}, {@code 0xDE, 0xAD} or {@code \xDE\xAD}.
     * Returns null if it is not whole bytes of hex digits. Blank text gives an empty array.
     */
    public static byte[] parse(String text) {
        String[] tokens = text.strip().split("[\\s,;:\\-_]+");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (String raw : tokens) {
            if (raw.isEmpty()) continue;
            // "\xDE\xAD" is two tokens glued together
            for (String token : raw.split("(?=\\\\x)")) {
                String t = token;
                boolean prefixed = false;
                String lower = t.toLowerCase(Locale.ROOT);
                if (lower.startsWith("0x") || lower.startsWith("\\x")) {
                    t = t.substring(2);
                    prefixed = true;
                } else if (t.startsWith("$")) {
                    t = t.substring(1);
                    prefixed = true;
                }
                if (t.isEmpty()) return null;
                if (t.length() % 2 == 1) {
                    if (!prefixed) return null;
                    t = "0" + t;
                }
                for (int i = 0; i < t.length(); i += 2) {
                    int hi = Character.digit(t.charAt(i), 16);
                    int lo = Character.digit(t.charAt(i + 1), 16);
                    if (hi < 0 || lo < 0) return null;
                    out.write(hi << 4 | lo);
                }
            }
        }
        return out.toByteArray();
    }
}
