/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

public class FileKindTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] withHeader(int... header) {
        byte[] b = new byte[64];
        for (int i = 0; i < header.length; i++) b[i] = (byte) header[i];
        return b;
    }

    @Test
    public void ordinaryTextIsText() {
        assertEquals(FileKind.TEXT, FileKind.detect("a.txt", bytes("hello\nworld\n")));
        assertEquals(FileKind.TEXT, FileKind.detect("Main.java", bytes("class A {}\r\n")));
        assertEquals(FileKind.TEXT, FileKind.detect("empty", new byte[0]));
        assertEquals(FileKind.TEXT, FileKind.detect("noext", bytes("\tindented\u001b[0m with escape")));
    }

    @Test
    public void textInOtherEncodingsIsStillText() {
        assertEquals(FileKind.TEXT, FileKind.detect("a.txt", "caf\u00e9".getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(FileKind.TEXT, FileKind.detect("a.txt", "\u65e5\u672c\u8a9e".getBytes(StandardCharsets.UTF_8)));
        // UTF-16 text is full of NUL bytes but starts with a byte order mark
        byte[] utf16 = "hello".getBytes(StandardCharsets.UTF_16LE);
        byte[] marked = new byte[utf16.length + 2];
        marked[0] = (byte) 0xFF;
        marked[1] = (byte) 0xFE;
        System.arraycopy(utf16, 0, marked, 2, utf16.length);
        assertEquals(FileKind.TEXT, FileKind.detect("a.txt", marked));
        // Without the mark it cannot be told apart from binary data
        assertEquals(FileKind.BINARY, FileKind.detect("a.txt", utf16));
    }

    @Test
    public void nulBytesOrManyControlCharactersMakeBinary() {
        assertEquals(FileKind.BINARY, FileKind.detect("data.bin", withHeader('a', 'b', 0, 'c')));
        byte[] control = new byte[100];
        java.util.Arrays.fill(control, (byte) 1);
        assertEquals(FileKind.BINARY, FileKind.detect("x", control));
        assertEquals(FileKind.BINARY, FileKind.detect("a.exe", withHeader('M', 'Z', 0x90, 0)));
    }

    @Test
    public void imagesAreRecognizedByTheirFirstBytes() {
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x.dat", withHeader(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", withHeader(0xFF, 0xD8, 0xFF, 0xE0)));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", bytes("GIF89a\u0001\u0000\u0001\u0000")));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", withHeader('I', 'I', 0x2A, 0)));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", withHeader('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P')));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", withHeader(0, 0, 1, 0, 2, 0)));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("x", withHeader('B', 'M', 0x36, 0, 0, 0, 0, 0, 0, 0, 0x36, 0, 0, 0)));
    }

    @Test
    public void aTextFileThatStartsWithBMIsNotAnImage() {
        assertEquals(FileKind.TEXT, FileKind.detect("notes.txt", bytes("BM is the abbreviation for something\n")));
    }

    @Test
    public void anImageExtensionOnBinaryDataIsAnImageButOnTextItIsText() {
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("photo.heic", withHeader(0, 0, 0, 0x18, 'f', 't', 'y', 'p')));
        assertEquals(FileKind.TEXT, FileKind.detect("fake.png", bytes("this is just text\n")));
    }

    @Test
    public void pdfSvgAndPostScriptAreRecognized() {
        assertEquals(FileKind.PDF, FileKind.detect("a", bytes("%PDF-1.7\n%\u00e2\u00e3\u00cf\u00d3\n")));
        assertEquals(FileKind.SVG, FileKind.detect("logo.svg", bytes("<svg xmlns=\"http://www.w3.org/2000/svg\"/>")));
        assertEquals(FileKind.SVG, FileKind.detect("logo", bytes("<?xml version=\"1.0\"?>\n<svg width=\"1\"/>")));
        assertEquals(FileKind.TEXT, FileKind.detect("page.xml", bytes("<?xml version=\"1.0\"?>\n<root/>")));
        assertEquals(FileKind.POSTSCRIPT, FileKind.detect("a.ps", bytes("%!PS-Adobe-3.0\n")));
        assertEquals(FileKind.POSTSCRIPT, FileKind.detect("noext", bytes("%!PS-Adobe-3.0 EPSF-3.0\n")));
        assertEquals(FileKind.BINARY, FileKind.detect("a.eps", withHeader(0xC5, 0xD0, 0xD3, 0xC6)));
    }

    @Test
    public void whichKindsOpenAsTextAndHavePreviews() {
        assertTrue(FileKind.TEXT.isText());
        assertTrue(FileKind.SVG.isText() && FileKind.SVG.hasPreview());
        assertTrue(FileKind.POSTSCRIPT.isText() && FileKind.POSTSCRIPT.hasPreview());
        assertFalse(FileKind.BINARY.isText() || FileKind.BINARY.hasPreview());
        assertFalse(FileKind.RASTER_IMAGE.isText());
        assertTrue(FileKind.RASTER_IMAGE.hasPreview() && FileKind.PDF.hasPreview());
        assertFalse(FileKind.TEXT.hasPreview());
    }

    @Test
    public void extensionsAreLowerCaseWithoutTheDot() {
        assertEquals("gz", FileKind.extension("a.tar.GZ"));
        assertEquals("", FileKind.extension("Makefile"));
        assertEquals("", FileKind.extension(".bashrc"));
        assertEquals("", FileKind.extension("trailing."));
    }

    @Test
    public void detectReadsOnlyTheStartOfARealFile() throws Exception {
        File f = File.createTempFile("kind", ".txt");
        f.deleteOnExit();
        byte[] text = new byte[FileKind.SNIFF_BYTES + 100];
        java.util.Arrays.fill(text, (byte) 'a');
        text[text.length - 1] = 0; // a NUL after the part that is examined
        Files.write(f.toPath(), text);
        assertEquals(FileKind.TEXT, FileKind.detect(f));
        assertEquals(FileKind.BINARY, FileKind.detect(new File(f.getParentFile(), "does-not-exist.bin")));
    }
}
