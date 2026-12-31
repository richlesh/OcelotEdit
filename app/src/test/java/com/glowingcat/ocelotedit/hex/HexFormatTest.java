/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class HexFormatTest {

    private static byte[] b(int... v) {
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (byte) v[i];
        return out;
    }

    @Test
    public void formatsBytesAndOffsets() {
        assertEquals("0A", HexFormat.byteHex(10, true));
        assertEquals("ff", HexFormat.byteHex(255, false));
        assertEquals("00", HexFormat.byteHex(0, true));
        assertEquals("0000001F", HexFormat.offsetHex(31, 8, true));
        assertEquals("0000001f", HexFormat.offsetHex(31, 8, false));
        assertEquals("00000001FFFFFFFF", HexFormat.offsetHex(0x1FFFFFFFFL, 16, true));
        assertEquals("123456789", HexFormat.offsetHex(0x123456789L, 8, true));
        assertEquals(8, HexFormat.offsetDigits(0));
        assertEquals(8, HexFormat.offsetDigits(0xFFFF_FFFFL));
        assertEquals(16, HexFormat.offsetDigits(0x1_0000_0000L));
        assertEquals("DE AD BE EF", HexFormat.toHex(b(0xDE, 0xAD, 0xBE, 0xEF), 0, 4, true));
        assertEquals("ad be", HexFormat.toHex(b(0xDE, 0xAD, 0xBE, 0xEF), 1, 2, false));
        assertEquals("", HexFormat.toHex(b(1), 0, 0, true));
    }

    @Test
    public void parsesTheWaysPeopleWriteHex() {
        byte[] expected = b(0xDE, 0xAD, 0xBE, 0xEF);
        assertArrayEquals(expected, HexFormat.parse("DE AD BE EF"));
        assertArrayEquals(expected, HexFormat.parse("deadbeef"));
        assertArrayEquals(expected, HexFormat.parse("  de ad,be:ef\n"));
        assertArrayEquals(expected, HexFormat.parse("0xDE, 0xAD, 0xBE, 0xEF"));
        assertArrayEquals(expected, HexFormat.parse("\\xDE\\xAD\\xBE\\xEF"));
        assertArrayEquals(expected, HexFormat.parse("DE-AD-BE-EF"));
        assertArrayEquals(expected, HexFormat.parse("$DE $AD $BE $EF"));
        assertArrayEquals(b(0x05), HexFormat.parse("0x5"));
        assertArrayEquals(new byte[0], HexFormat.parse("   "));
    }

    @Test
    public void rejectsWhatIsNotWholeBytesOfHex() {
        assertNull(HexFormat.parse("DEA"));
        assertNull(HexFormat.parse("xyz"));
        assertNull(HexFormat.parse("DE AD G0"));
        assertNull(HexFormat.parse("0x"));
        assertNull(HexFormat.parse("A B"));
    }

    @Test
    public void goToOffsetUnderstandsDecimalHexAndRelativeValues() {
        assertEquals(Long.valueOf(1024), HexOffsets.parse("1024", 0, 5000));
        assertEquals(Long.valueOf(0x400), HexOffsets.parse("0x400", 0, 5000));
        assertEquals(Long.valueOf(0x400), HexOffsets.parse("$400", 0, 5000));
        assertEquals(Long.valueOf(0x4A0), HexOffsets.parse("4A0", 0, 5000));
        assertEquals(Long.valueOf(110), HexOffsets.parse("+10", 100, 5000));
        assertEquals(Long.valueOf(90), HexOffsets.parse("-10", 100, 5000));
        assertEquals(Long.valueOf(0), HexOffsets.parse("-1000", 100, 5000));
        assertEquals(Long.valueOf(5000), HexOffsets.parse("99999", 0, 5000));
        assertEquals(Long.valueOf(1000000), HexOffsets.parse("1,000,000", 0, 5_000_000));
        assertEquals(Long.valueOf(0x1_0000_0000L), HexOffsets.parse("0x100000000", 0, 0x2_0000_0000L));
        assertNull(HexOffsets.parse("", 0, 10));
        assertNull(HexOffsets.parse("abc!", 0, 10));
        assertNull(HexOffsets.parse("+", 0, 10));
        assertNull(HexOffsets.parse("0x", 0, 10));
        assertNull(HexOffsets.parse(null, 0, 10));
    }
}
