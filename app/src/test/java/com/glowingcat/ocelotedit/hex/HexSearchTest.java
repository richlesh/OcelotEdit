/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class HexSearchTest {

    private static final java.util.function.BooleanSupplier NEVER = () -> false;

    private static PieceTable table(byte[] data) {
        return new PieceTable(new ArrayByteSource(data));
    }

    private static byte[] filled(int n) {
        byte[] b = new byte[n];
        Arrays.fill(b, (byte) '.');
        return b;
    }

    private static void put(byte[] data, int at, String s) {
        System.arraycopy(s.getBytes(), 0, data, at, s.length());
    }

    @Test
    public void findsTheFirstMatchAtOrAfterAnOffset() {
        byte[] d = filled(100);
        put(d, 10, "abc");
        put(d, 50, "abc");
        PieceTable t = table(d);
        assertEquals(10, HexSearch.findForward(t, "abc".getBytes(), 0, false, NEVER));
        assertEquals(10, HexSearch.findForward(t, "abc".getBytes(), 10, false, NEVER));
        assertEquals(50, HexSearch.findForward(t, "abc".getBytes(), 11, false, NEVER));
        assertEquals(-1, HexSearch.findForward(t, "abc".getBytes(), 51, false, NEVER));
        assertEquals(-1, HexSearch.findForward(t, "zzz".getBytes(), 0, false, NEVER));
        assertEquals(-1, HexSearch.findForward(t, new byte[0], 0, false, NEVER));
        assertEquals(97, HexSearch.findForward(table(filled(100)), new byte[]{'.', '.', '.'}, 97, false, NEVER));
    }

    @Test
    public void findsTheLastMatchAtOrBeforeAnOffset() {
        byte[] d = filled(100);
        put(d, 10, "abc");
        put(d, 50, "abc");
        PieceTable t = table(d);
        assertEquals(50, HexSearch.findBackward(t, "abc".getBytes(), 99, false, NEVER));
        assertEquals(50, HexSearch.findBackward(t, "abc".getBytes(), 50, false, NEVER));
        assertEquals(10, HexSearch.findBackward(t, "abc".getBytes(), 49, false, NEVER));
        assertEquals(10, HexSearch.findBackward(t, "abc".getBytes(), 10, false, NEVER));
        assertEquals(-1, HexSearch.findBackward(t, "abc".getBytes(), 9, false, NEVER));
        assertEquals(-1, HexSearch.findBackward(t, "zzz".getBytes(), 99, false, NEVER));
    }

    @Test
    public void matchesThatCrossTheInternalBlockBoundaryAreFound() {
        int size = 300_000;
        for (int at : new int[]{65535 - 1, 65536 - 2, 65536 - 3, 65536 + 5, 2 * 65536 - 10, 131070, 131071, 262140}) {
            byte[] d = filled(size);
            put(d, at, "NEEDLE");
            PieceTable t = table(d);
            assertEquals("forward at " + at, at, HexSearch.findForward(t, "NEEDLE".getBytes(), 0, false, NEVER));
            assertEquals("backward at " + at, at, HexSearch.findBackward(t, "NEEDLE".getBytes(), size - 1, false, NEVER));
        }
    }

    @Test
    public void asciiCaseCanBeIgnored() {
        byte[] d = filled(50);
        put(d, 20, "HeLLo");
        PieceTable t = table(d);
        assertEquals(-1, HexSearch.findForward(t, "hello".getBytes(), 0, false, NEVER));
        assertEquals(20, HexSearch.findForward(t, "hello".getBytes(), 0, true, NEVER));
        assertEquals(20, HexSearch.findForward(t, "HELLO".getBytes(), 0, true, NEVER));
        assertEquals(20, HexSearch.findBackward(t, "hello".getBytes(), 49, true, NEVER));
    }

    @Test
    public void searchesTheEditedContentNotTheOriginal() {
        PieceTable t = table("abcdef".getBytes());
        t.insert(3, "XYZ".getBytes(), false);
        assertEquals(2, HexSearch.findForward(t, "cXY".getBytes(), 0, false, NEVER));
        t.delete(0, 3, false);
        assertEquals(0, HexSearch.findForward(t, "XYZ".getBytes(), 0, false, NEVER));
        assertEquals(-1, HexSearch.findForward(t, "abc".getBytes(), 0, false, NEVER));
    }

    @Test
    public void cancellingStopsTheSearch() {
        AtomicInteger calls = new AtomicInteger();
        PieceTable t = table(filled(1_000_000));
        long found = HexSearch.findForward(t, "zzz".getBytes(), 0, false, () -> calls.incrementAndGet() > 3);
        assertEquals(-1, found);
        assertEquals(4, calls.get());
    }

    @Test
    public void anEarlyMatchInAHugeSourceIsFoundWithoutReadingItAll() {
        long size = 8L * 1024 * 1024 * 1024;
        ByteSource huge = new ByteSource() {
            @Override public long length() { return size; }
            @Override
            public int read(long offset, byte[] dst, int off, int len) {
                int n = (int) Math.min(len, size - offset);
                Arrays.fill(dst, off, off + n, (byte) '.');
                if (offset <= 1000 && offset + n > 1000) dst[off + (int) (1000 - offset)] = 'Q';
                return n;
            }
        };
        PieceTable t = new PieceTable(huge);
        assertEquals(1000, HexSearch.findForward(t, "Q".getBytes(), 0, false, NEVER));
        assertEquals(1000, HexSearch.findBackward(t, "Q".getBytes(), 2000, false, NEVER));
    }
}
