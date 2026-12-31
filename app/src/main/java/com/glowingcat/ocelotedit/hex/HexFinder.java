/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.function.BooleanSupplier;

/** Find Next and Find Previous with wrap-around, and turning what the user typed into a byte pattern. */
public final class HexFinder {

    private HexFinder() {}

    /** Where a match was found, and whether the search had to start over from the other end to find it. */
    public record Result(long offset, boolean wrapped) { }

    /**
     * Searches from {@code from} in one direction, and if nothing is found carries on from the other end of
     * the content. Returns null if there is no match anywhere, or the search was cancelled.
     */
    public static Result find(PieceTable table, byte[] pattern, long from, boolean forward, boolean ignoreCase,
                              BooleanSupplier cancelled) {
        long length = table.length();
        if (pattern.length == 0 || length < pattern.length) return null;
        long hit = forward
                ? HexSearch.findForward(table, pattern, Math.max(0, from), ignoreCase, cancelled)
                : (from < 0 ? -1 : HexSearch.findBackward(table, pattern, from, ignoreCase, cancelled));
        if (hit >= 0) return new Result(hit, false);
        if (cancelled.getAsBoolean()) return null;
        hit = forward
                ? HexSearch.findForward(table, pattern, 0, ignoreCase, cancelled)
                : HexSearch.findBackward(table, pattern, length, ignoreCase, cancelled);
        return hit >= 0 ? new Result(hit, true) : null;
    }

    /** Hex pairs typed by the user as bytes, or null if they are not whole bytes of hex or are empty. */
    public static byte[] hexPattern(String text) {
        byte[] b = HexFormat.parse(text);
        return b == null || b.length == 0 ? null : b;
    }

    /** Text as the bytes it has in {@code charset}, or null if it is empty or a character does not exist in it. */
    public static byte[] textPattern(String text, Charset charset) {
        if (text.isEmpty()) return null;
        CharsetEncoder enc = charset.newEncoder();
        if (!enc.canEncode(text)) return null;
        return text.getBytes(charset);
    }
}
