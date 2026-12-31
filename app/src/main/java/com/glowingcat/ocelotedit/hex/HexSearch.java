/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.util.function.BooleanSupplier;

/** Finds a byte pattern in the content, a block at a time, so it works on files that are not loaded. */
public final class HexSearch {

    private HexSearch() {}

    private static final int CHUNK = 1 << 16;

    /**
     * Finds the first match that starts at or after {@code from}. Returns its offset, or -1 if there is
     * none or {@code cancelled} turned true.
     *
     * @param ignoreCase treat ASCII letters as equal whatever their case
     */
    public static long findForward(PieceTable table, byte[] pattern, long from, boolean ignoreCase, BooleanSupplier cancelled) {
        int m = pattern.length;
        long length = table.length();
        if (m == 0 || from < 0 || from > length - m) return -1;
        byte[] pat = ignoreCase ? lower(pattern) : pattern;
        byte[] buf = new byte[Math.max(CHUNK, m * 2)];
        long pos = from;
        while (pos <= length - m) {
            if (cancelled.getAsBoolean()) return -1;
            int n = table.read(pos, buf, 0, (int) Math.min(buf.length, length - pos));
            int idx = indexOf(buf, n, pat, ignoreCase);
            if (idx >= 0) return pos + idx;
            if (pos + n >= length) break;
            pos += n - (m - 1);
        }
        return -1;
    }

    /** Finds the last match that starts at or before {@code from}. Returns its offset, or -1. */
    public static long findBackward(PieceTable table, byte[] pattern, long from, boolean ignoreCase, BooleanSupplier cancelled) {
        int m = pattern.length;
        long length = table.length();
        if (m == 0 || from < 0 || length < m) return -1;
        byte[] pat = ignoreCase ? lower(pattern) : pattern;
        int chunk = Math.max(CHUNK, m * 2);
        byte[] buf = new byte[chunk];
        long hi = Math.min(from + m, length); // a match must end at or before here
        while (hi >= m) {
            if (cancelled.getAsBoolean()) return -1;
            long lo = Math.max(0, hi - chunk);
            int n = (int) (hi - lo);
            table.read(lo, buf, 0, n);
            int idx = lastIndexOf(buf, n, pat, ignoreCase);
            if (idx >= 0) return lo + idx;
            if (lo == 0) break;
            hi = lo + (m - 1);
        }
        return -1;
    }

    private static byte[] lower(byte[] in) {
        byte[] out = new byte[in.length];
        for (int i = 0; i < in.length; i++) out[i] = lower(in[i]);
        return out;
    }

    private static byte lower(byte b) {
        return b >= 'A' && b <= 'Z' ? (byte) (b + 32) : b;
    }

    private static int indexOf(byte[] buf, int n, byte[] pat, boolean ignoreCase) {
        int m = pat.length;
        for (int i = 0; i <= n - m; i++) {
            if (matches(buf, i, pat, ignoreCase)) return i;
        }
        return -1;
    }

    private static int lastIndexOf(byte[] buf, int n, byte[] pat, boolean ignoreCase) {
        int m = pat.length;
        for (int i = n - m; i >= 0; i--) {
            if (matches(buf, i, pat, ignoreCase)) return i;
        }
        return -1;
    }

    private static boolean matches(byte[] buf, int at, byte[] pat, boolean ignoreCase) {
        for (int j = 0; j < pat.length; j++) {
            byte b = ignoreCase ? lower(buf[at + j]) : buf[at + j];
            if (b != pat[j]) return false;
        }
        return true;
    }
}
