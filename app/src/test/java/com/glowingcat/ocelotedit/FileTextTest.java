/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class FileTextTest {

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    @Test
    public void plainUtf8HasNoBomAndKeepsItsLineEnding() {
        FileText.Decoded d = FileText.decode("a\r\nb\r\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("a\nb\n", d.text());
        assertEquals(TextEncoding.UTF_8, d.encoding());
        assertEquals(FileText.CRLF, d.lineEnding());
        assertEquals(FileText.LF, FileText.decode("a\nb".getBytes()).lineEnding());
        assertEquals(FileText.CR, FileText.decode("a\rb".getBytes()).lineEnding());
    }

    @Test
    public void aFileWithoutLineBreaksGetsTheSystemLineEnding() {
        assertEquals(FileText.systemLineEnding(), FileText.decode("one line".getBytes()).lineEnding());
    }

    @Test
    public void everyByteOrderMarkIsRecognizedDroppedFromTheTextAndWrittenBack() {
        byte[][] marks = {{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, {(byte) 0xFF, (byte) 0xFE}, {(byte) 0xFE, (byte) 0xFF}};
        Charset[] sets = {StandardCharsets.UTF_8, StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE};
        for (int i = 0; i < marks.length; i++) {
            byte[] original = concat(marks[i], "h\u00e9llo\n\u65e5".getBytes(sets[i]));
            FileText.Decoded d = FileText.decode(original);
            assertEquals(sets[i], d.encoding().charset());
            assertTrue(d.encoding().bom());
            assertEquals("h\u00e9llo\n\u65e5", d.text());
            assertArrayEquals("round trip of " + sets[i], original, FileText.encode(d.text(), d.encoding(), d.lineEnding()));
        }
    }

    @Test
    public void utf32IsRecognizedWhenTheJavaRuntimeHasIt() {
        if (!Charset.isSupported("UTF-32LE")) return;
        byte[] original = concat(new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 0}, "ab".getBytes(Charset.forName("UTF-32LE")));
        FileText.Decoded d = FileText.decode(original);
        assertEquals("UTF-32LE", d.encoding().charset().name());
        assertEquals("ab", d.text());
        assertArrayEquals(original, FileText.encode(d.text(), d.encoding(), d.lineEnding()));
    }

    @Test
    public void bytesThatAreNotUtf8AreReadAsWindowsLatin1() {
        byte[] latin = "caf\u00e9 \u20ac".getBytes(Charset.forName("windows-1252"));
        FileText.Decoded d = FileText.decode(latin);
        assertEquals(TextEncoding.WINDOWS_1252, d.encoding());
        assertEquals("caf\u00e9 \u20ac", d.text());
    }

    @Test
    public void aForcedEncodingOverridesTheGuess() {
        byte[] sjis = "\u65e5\u672c\u8a9e".getBytes(Charset.forName("Shift_JIS"));
        FileText.Decoded guessed = FileText.decode(sjis);
        assertFalse("the guess is wrong for Shift_JIS", guessed.text().equals("\u65e5\u672c\u8a9e"));
        FileText.Decoded forced = FileText.decode(sjis, new TextEncoding(Charset.forName("Shift_JIS"), false));
        assertEquals("\u65e5\u672c\u8a9e", forced.text());
        assertEquals("Shift_JIS", forced.encoding().charset().name());
    }

    @Test
    public void forcingUtf8OnAFileWithAMarkKeepsTheMark() {
        byte[] original = concat(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, "x".getBytes());
        FileText.Decoded d = FileText.decode(original, TextEncoding.UTF_8);
        assertEquals("x", d.text());
        assertTrue(d.encoding().bom());
    }

    @Test
    public void encodingAppliesTheChosenLineEnding() {
        assertArrayEquals("a\r\nb".getBytes(), FileText.encode("a\nb", TextEncoding.UTF_8, FileText.CRLF));
        assertArrayEquals("a\rb".getBytes(), FileText.encode("a\nb", TextEncoding.UTF_8, FileText.CR));
        assertArrayEquals("a\nb".getBytes(), FileText.encode("a\nb", TextEncoding.UTF_8, FileText.LF));
    }

    @Test
    public void charactersTheSetCannotHoldBecomeQuestionMarks() {
        TextEncoding ascii = new TextEncoding(StandardCharsets.US_ASCII, false);
        assertFalse(FileText.canEncode("caf\u00e9", ascii.charset()));
        assertTrue(FileText.canEncode("cafe", ascii.charset()));
        assertEquals("caf?", new String(FileText.encode("caf\u00e9", ascii, FileText.LF), StandardCharsets.US_ASCII));
        // UTF-16 cannot use a one-byte question mark, so a lone surrogate is replaced by the encoder's own character
        byte[] bad = FileText.encode("a\ud800b", TextEncoding.UTF_16LE_BOM, FileText.LF);
        assertEquals("a", new String(bad, 2, 2, StandardCharsets.UTF_16LE));
        assertEquals("b", new String(bad, bad.length - 2, 2, StandardCharsets.UTF_16LE));
    }

    @Test
    public void encodingLabels() {
        assertEquals("UTF-8", TextEncoding.UTF_8.label());
        assertEquals("UTF-8 with BOM", TextEncoding.UTF_8_BOM.label());
        assertEquals("UTF-16 LE", TextEncoding.UTF_16LE_BOM.label());
        assertEquals("UTF-16 BE", TextEncoding.UTF_16BE_BOM.label());
        assertTrue(TextEncoding.choices().contains(TextEncoding.UTF_8));
        assertTrue(TextEncoding.choices().size() >= 10);
        assertEquals(0, TextEncoding.UTF_8.bomBytes().length);
        assertEquals(3, TextEncoding.UTF_8_BOM.bomBytes().length);
    }
}
