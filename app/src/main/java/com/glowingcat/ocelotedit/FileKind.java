/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/** What kind of content a file holds, and so how OcelotEdit opens it. */
public enum FileKind {
    /** Text that opens in the text editor. */
    TEXT(true, false),
    /** Bytes that are not text: the hex editor only. */
    BINARY(false, false),
    /** A bitmap image: hex editor with a preview. */
    RASTER_IMAGE(false, true),
    /** SVG: text editor with a preview. */
    SVG(true, true),
    /** PDF: hex editor with a preview. */
    PDF(false, true),
    /** PostScript: text editor with a preview. */
    POSTSCRIPT(true, true);

    private final boolean text;
    private final boolean preview;

    FileKind(boolean text, boolean preview) {
        this.text = text;
        this.preview = preview;
    }

    /** True if the file opens in the text editor. */
    public boolean isText() { return text; }

    /** True if the preview pane can show the file. */
    public boolean hasPreview() { return preview; }

    /** Bytes read from the start of a file to decide its kind. */
    static final int SNIFF_BYTES = 8192;

    private static final Set<String> RASTER_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "gif", "bmp", "tif", "tiff", "webp", "ico", "icns", "tga", "psd", "pnm", "pgm", "ppm",
            "pbm", "hdr", "heic", "heif", "avif", "jp2", "j2k", "jpf", "jpx", "j2c");

    /** Reads the start of {@code file} and decides what it is. An unreadable file counts as binary. */
    public static FileKind detect(File file) {
        byte[] head = new byte[SNIFF_BYTES];
        int n = 0;
        try (InputStream in = Files.newInputStream(file.toPath())) {
            int r;
            while (n < head.length && (r = in.read(head, n, head.length - n)) > 0) n += r;
        } catch (IOException e) {
            return BINARY;
        }
        return detect(file.getName(), Arrays.copyOf(head, n));
    }

    /** Decides from the file name and the first bytes of the content. */
    public static FileKind detect(String name, byte[] head) {
        String ext = extension(name);
        if (startsWith(head, "%PDF-")) return PDF;
        if (isRasterMagic(head)) return RASTER_IMAGE;
        // A binary EPS wrapper starts with C5 D0 D3 C6; it is not text
        if (head.length >= 4 && (head[0] & 0xFF) == 0xC5 && (head[1] & 0xFF) == 0xD0
                && (head[2] & 0xFF) == 0xD3 && (head[3] & 0xFF) == 0xC6) return BINARY;

        boolean binary = looksBinary(head);
        if (binary) {
            return RASTER_EXTENSIONS.contains(ext) ? RASTER_IMAGE : BINARY;
        }
        if (startsWith(head, "%!PS") || ext.equals("ps") || ext.equals("eps")) return POSTSCRIPT;
        if (ext.equals("svg") || looksLikeSvg(head)) return SVG;
        return TEXT;
    }

    /** True if the bytes are not text: a NUL byte, or many control characters. A byte order mark means text. */
    static boolean looksBinary(byte[] head) {
        if (head.length == 0) return false;
        if (TextEncoding.byteOrderMarkLength(head) > 0) return false;
        int control = 0;
        for (byte b : head) {
            int c = b & 0xFF;
            if (c == 0) return true;
            // Tab, line feed, form feed, carriage return and escape are ordinary in text files
            if (c < 32 && c != '\t' && c != '\n' && c != '\f' && c != '\r' && c != 27) control++;
        }
        return control * 10 > head.length;
    }

    private static boolean looksLikeSvg(byte[] head) {
        String s = new String(head, java.nio.charset.StandardCharsets.ISO_8859_1).stripLeading().toLowerCase(Locale.ROOT);
        if (s.startsWith("<svg")) return true;
        return (s.startsWith("<?xml") || s.startsWith("<!doctype svg")) && s.contains("<svg");
    }

    private static boolean isRasterMagic(byte[] h) {
        if (startsWith(h, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) return true;
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return true;
        if (startsWith(h, "GIF87a") || startsWith(h, "GIF89a")) return true;
        if (startsWith(h, new byte[]{'I', 'I', 0x2A, 0x00}) || startsWith(h, new byte[]{'M', 'M', 0x00, 0x2A})) return true;
        if (h.length >= 12 && startsWith(h, "RIFF") && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return true;
        if (startsWith(h, new byte[]{0x00, 0x00, 0x01, 0x00}) && h.length >= 6 && h[4] != 0) return true; // ICO
        if (startsWith(h, "icns")) return true;
        if (startsWith(h, "8BPS")) return true; // Photoshop
        if (com.glowingcat.ocelotedit.preview.ExternalImageDecoder.sniff(h) != null) return true; // HEIC, AVIF, JPEG 2000
        // BMP: "BM" is also how some text files start, so the reserved bytes must be zero too
        return h.length >= 14 && h[0] == 'B' && h[1] == 'M' && h[6] == 0 && h[7] == 0 && h[8] == 0 && h[9] == 0;
    }

    private static boolean startsWith(byte[] data, String prefix) {
        return startsWith(data, prefix.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[i] != prefix[i]) return false;
        return true;
    }

    /** The lower-case extension of a file name without the dot, or "" if there is none. */
    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
