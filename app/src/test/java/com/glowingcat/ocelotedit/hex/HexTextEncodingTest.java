/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class HexTextEncodingTest {

    private static String shown(HexTextEncoding e, byte[] data, int start, int count) {
        StringBuilder sb = new StringBuilder();
        for (HexTextEncoding.Cell c : e.decode(data, start, count)) sb.append(c.continuation() ? "_" : c.glyph());
        return sb.toString();
    }

    private static String shown(HexTextEncoding e, byte[] data) {
        return shown(e, data, 0, data.length);
    }

    private static byte[] b(int... v) {
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (byte) v[i];
        return out;
    }

    @Test
    public void asciiShowsPrintableCharactersAndDotsForTheRest() {
        assertEquals("Hi!\u00b7\u00b7\u00b7 ~\u00b7", shown(HexTextEncoding.ASCII, b('H', 'i', '!', 0, 10, 0x7F, ' ', '~', 0xE9)));
        // Bytes above 127 are not ASCII
        assertEquals("\u00b7", shown(HexTextEncoding.ASCII, b(0xE9)));
    }

    @Test
    public void oneByteCharacterSetsMapTheUpperHalf() {
        HexTextEncoding latin1 = HexTextEncoding.forCharset(StandardCharsets.ISO_8859_1);
        HexTextEncoding cp1252 = HexTextEncoding.forCharset(Charset.forName("windows-1252"));
        assertEquals("caf\u00e9", shown(latin1, b('c', 'a', 'f', 0xE9)));
        // Windows-1252 has the euro sign where Latin-1 has a control character
        assertEquals("\u20ac", shown(cp1252, b(0x80)));
        assertEquals("\u00b7", shown(latin1, b(0x80)));
        // A no-break space and a soft hyphen are not shown as blanks
        assertEquals("\u00b7\u00b7", shown(latin1, b(0xA0, 0xAD)));
        assertEquals("\u0416", shown(HexTextEncoding.forCharset(Charset.forName("windows-1251")), b(0xC6)));
    }

    @Test
    public void utf8ShowsACharacterInItsFirstCellAndMarksTheRestAsContinuations() {
        byte[] data = "a\u00e9\u65e5\ud83d\ude00z".getBytes(StandardCharsets.UTF_8);
        // a, e-acute (2 bytes), a CJK character (3), an emoji (4), z
        assertEquals("a\u00e9_\u65e5__\ud83d\ude00___z", shown(HexTextEncoding.UTF_8, data));
        assertEquals(11, data.length);
    }

    @Test
    public void utf8CharactersThatCrossARowEdgeAreStillRecognized() {
        byte[] data = "AB\u65e5CD".getBytes(StandardCharsets.UTF_8); // A B e6 97 a5 C D
        // A row that begins with the continuation bytes of a character that started before it
        assertEquals("__CD", shown(HexTextEncoding.UTF_8, data, 3, 4));
        assertEquals("_CD", shown(HexTextEncoding.UTF_8, data, 4, 3));
        // A row that ends with the first byte of a character whose rest is in the next row
        assertEquals("AB\u65e5", shown(HexTextEncoding.UTF_8, data, 0, 3));
        // Without the bytes around the row, the lone pieces are not characters
        byte[] lone = {(byte) 0x97, (byte) 0xA5};
        assertEquals("\u00b7\u00b7", shown(HexTextEncoding.UTF_8, lone));
    }

    @Test
    public void invalidUtf8IsShownAsDots() {
        assertEquals("\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0xFF, 0xFE)));
        assertEquals("\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0xC0, 0x80)));            // overlong NUL
        assertEquals("\u00b7\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0xE0, 0x80, 0x80)));  // overlong
        assertEquals("\u00b7\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0xED, 0xA0, 0x80)));  // a surrogate
        assertEquals("\u00b7\u00b7\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0xF4, 0x90, 0x80, 0x80))); // too big
        assertEquals("\u00b7", shown(HexTextEncoding.UTF_8, b(0xE6)));                          // cut off at the end
        assertEquals("\u00b7x", shown(HexTextEncoding.UTF_8, b(0xC3, 'x')));                    // not followed by a continuation
        assertEquals("\u00b7\u00b7\u00b7", shown(HexTextEncoding.UTF_8, b(0, 1, 0x7F)));         // controls
    }

    @Test
    public void utf8CharactersThatAreNotPrintableAreDotsInTheirFirstCell() {
        // U+00A0 no-break space, then 'x'; U+200B zero width space
        assertEquals("\u00b7_x", shown(HexTextEncoding.UTF_8, b(0xC2, 0xA0, 'x')));
        assertEquals("\u00b7__", shown(HexTextEncoding.UTF_8, b(0xE2, 0x80, 0x8B)));
    }

    @Test
    public void utf16ShowsACharacterEveryTwoBytes() {
        byte[] le = "Hi\u65e5".getBytes(StandardCharsets.UTF_16LE);
        assertEquals("H_i_\u65e5_", shown(HexTextEncoding.UTF_16LE, le));
        byte[] be = "Hi\u65e5".getBytes(StandardCharsets.UTF_16BE);
        assertEquals("H_i_\u65e5_", shown(HexTextEncoding.UTF_16BE, be));
        // Read the wrong way round, the same bytes are different characters or dots
        assertFalse(shown(HexTextEncoding.UTF_16BE, le).startsWith("H"));
    }

    @Test
    public void utf16SurrogatePairsAndOddEndsAreHandled() {
        byte[] pair = "\ud83d\ude00".getBytes(StandardCharsets.UTF_16LE);
        assertEquals("\ud83d\ude00___", shown(HexTextEncoding.UTF_16LE, pair));
        byte[] lone = b(0x3D, 0xD8); // U+D83D, an unpaired high surrogate
        assertEquals("\u00b7\u00b7", shown(HexTextEncoding.UTF_16LE, lone));
        assertEquals("\u00b7", shown(HexTextEncoding.UTF_16LE, b('A'))); // half a unit at the end
        // The low half of a pair at the start of a row, with its high half in the bytes before
        byte[] data = "x\ud83d\ude00".getBytes(StandardCharsets.UTF_16LE);
        assertEquals("__", shown(HexTextEncoding.UTF_16LE, data, 4, 2));
        // A byte order mark is not shown as a character
        assertEquals("\u00b7\u00b7", shown(HexTextEncoding.UTF_16LE, b(0xFF, 0xFE)));
    }

    @Test
    public void choicesAndLookup() {
        assertEquals(HexTextEncoding.ASCII, HexTextEncoding.choices().get(0));
        assertTrue(HexTextEncoding.choices().contains(HexTextEncoding.UTF_8));
        assertEquals(HexTextEncoding.UTF_8, HexTextEncoding.byId("UTF-8"));
        assertEquals(HexTextEncoding.UTF_16BE, HexTextEncoding.byId("utf-16be"));
        assertNull(HexTextEncoding.byId("nonsense"));
        assertNull(HexTextEncoding.byId(null));
        assertEquals(HexTextEncoding.UTF_8, HexTextEncoding.forCharset(StandardCharsets.UTF_8));
        assertEquals(HexTextEncoding.ASCII, HexTextEncoding.forCharset(Charset.forName("Shift_JIS")));
        assertEquals("UTF-8", HexTextEncoding.UTF_8.id().toUpperCase());
        assertEquals(3, HexTextEncoding.UTF_8.lookBehind());
        assertEquals(0, HexTextEncoding.ASCII.lookBehind());
    }

    @Test
    public void typedCharactersBecomeBytes() {
        assertEquals(1, HexTextEncoding.ASCII.encode('a').length);
        assertNull(HexTextEncoding.ASCII.encode(0xE9));
        assertNull(HexTextEncoding.ASCII.encode('\n'));
        assertNull(HexTextEncoding.ASCII.encode(0x7F));
        HexTextEncoding latin1 = HexTextEncoding.forCharset(StandardCharsets.ISO_8859_1);
        assertEquals(0xE9, latin1.encode(0xE9)[0] & 0xFF);
        assertNull(latin1.encode(0x65e5));
        assertEquals(3, HexTextEncoding.UTF_8.encode(0x65e5).length);
        assertEquals(4, HexTextEncoding.UTF_8.encode(0x1F600).length);
        assertEquals(2, HexTextEncoding.UTF_16LE.encode(0x65e5).length);
        assertEquals(0x65, HexTextEncoding.UTF_16BE.encode(0x65e5)[0] & 0xFF);
        assertEquals(4, HexTextEncoding.UTF_16LE.encode(0x1F600).length);
        assertNotNull(HexTextEncoding.UTF_8.encode(' '));
    }
}
