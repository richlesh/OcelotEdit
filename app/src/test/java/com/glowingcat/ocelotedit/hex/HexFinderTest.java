/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class HexFinderTest {

    private static final java.util.function.BooleanSupplier NEVER = () -> false;

    private static PieceTable table(String s) {
        return new PieceTable(new ArrayByteSource(s.getBytes()));
    }

    @Test
    public void searchWrapsAroundInBothDirections() {
        PieceTable t = table("..ab....ab..");
        HexFinder.Result r = HexFinder.find(t, "ab".getBytes(), 3, true, false, NEVER);
        assertEquals(8, r.offset());
        assertFalse(r.wrapped());
        r = HexFinder.find(t, "ab".getBytes(), 9, true, false, NEVER);
        assertEquals(2, r.offset());
        assertTrue(r.wrapped());
        r = HexFinder.find(t, "ab".getBytes(), 7, false, false, NEVER);
        assertEquals(2, r.offset());
        assertFalse(r.wrapped());
        r = HexFinder.find(t, "ab".getBytes(), 1, false, false, NEVER);
        assertEquals(8, r.offset());
        assertTrue(r.wrapped());
        r = HexFinder.find(t, "ab".getBytes(), -1, false, false, NEVER);
        assertEquals(8, r.offset());
        assertTrue(r.wrapped());
    }

    @Test
    public void noMatchAnywhereGivesNull() {
        PieceTable t = table("abcdef");
        assertNull(HexFinder.find(t, "xyz".getBytes(), 0, true, false, NEVER));
        assertNull(HexFinder.find(t, "xyz".getBytes(), 3, false, false, NEVER));
        assertNull(HexFinder.find(t, new byte[0], 0, true, false, NEVER));
        assertNull(HexFinder.find(t, "abcdefg".getBytes(), 0, true, false, NEVER));
        assertNull(HexFinder.find(table(""), "a".getBytes(), 0, true, false, NEVER));
    }

    @Test
    public void aCancelledSearchGivesNullWithoutWrapping() {
        PieceTable t = table("..ab..");
        assertNull(HexFinder.find(t, "ab".getBytes(), 4, true, false, () -> true));
        assertNotNull(HexFinder.find(t, "ab".getBytes(), 4, true, false, NEVER));
    }

    @Test
    public void aLoneMatchIsFoundFromWithinItself() {
        PieceTable t = table("xxabxx");
        HexFinder.Result r = HexFinder.find(t, "ab".getBytes(), 3, true, false, NEVER);
        assertEquals(2, r.offset());
        assertTrue(r.wrapped());
    }

    @Test
    public void patternsFromHexAndText() {
        assertArrayEquals(new byte[]{(byte) 0xDE, (byte) 0xAD}, HexFinder.hexPattern("de ad"));
        assertNull(HexFinder.hexPattern(""));
        assertNull(HexFinder.hexPattern("xyz"));
        assertArrayEquals("hi".getBytes(), HexFinder.textPattern("hi", StandardCharsets.US_ASCII));
        assertNull(HexFinder.textPattern("caf\u00e9", StandardCharsets.US_ASCII));
        assertArrayEquals("caf\u00e9".getBytes(StandardCharsets.UTF_8), HexFinder.textPattern("caf\u00e9", StandardCharsets.UTF_8));
        assertArrayEquals(new byte[]{'h', 0, 'i', 0}, HexFinder.textPattern("hi", StandardCharsets.UTF_16LE));
        assertNull(HexFinder.textPattern("", StandardCharsets.UTF_8));
    }
}
