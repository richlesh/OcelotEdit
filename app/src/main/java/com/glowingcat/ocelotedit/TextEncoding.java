/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * How a text file is stored: a character set and whether the file starts with a byte order mark.
 * UTF-16 and UTF-32 are always a specific byte order ({@code UTF-16LE}, {@code UTF-16BE}), so a
 * file is written back the way it was read.
 */
public record TextEncoding(Charset charset, boolean bom) {

    public static final TextEncoding UTF_8 = new TextEncoding(StandardCharsets.UTF_8, false);
    public static final TextEncoding UTF_8_BOM = new TextEncoding(StandardCharsets.UTF_8, true);
    public static final TextEncoding UTF_16LE_BOM = new TextEncoding(StandardCharsets.UTF_16LE, true);
    public static final TextEncoding UTF_16BE_BOM = new TextEncoding(StandardCharsets.UTF_16BE, true);
    public static final TextEncoding WINDOWS_1252 = new TextEncoding(Charset.forName("windows-1252"), false);

    private static final byte[] BOM_UTF8 = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] BOM_UTF16LE = {(byte) 0xFF, (byte) 0xFE};
    private static final byte[] BOM_UTF16BE = {(byte) 0xFE, (byte) 0xFF};
    private static final byte[] BOM_UTF32LE = {(byte) 0xFF, (byte) 0xFE, 0, 0};
    private static final byte[] BOM_UTF32BE = {0, 0, (byte) 0xFE, (byte) 0xFF};

    /** The encoding named by a byte order mark at the start of the bytes, or null if there is none. */
    public static TextEncoding fromByteOrderMark(byte[] b) {
        if (startsWith(b, BOM_UTF32LE) && Charset.isSupported("UTF-32LE")) return new TextEncoding(Charset.forName("UTF-32LE"), true);
        if (startsWith(b, BOM_UTF32BE) && Charset.isSupported("UTF-32BE")) return new TextEncoding(Charset.forName("UTF-32BE"), true);
        if (startsWith(b, BOM_UTF8)) return UTF_8_BOM;
        if (startsWith(b, BOM_UTF16LE)) return UTF_16LE_BOM;
        if (startsWith(b, BOM_UTF16BE)) return UTF_16BE_BOM;
        return null;
    }

    /** The length in bytes of the byte order mark at the start of the bytes, or 0. */
    public static int byteOrderMarkLength(byte[] b) {
        TextEncoding e = fromByteOrderMark(b);
        return e == null ? 0 : e.bomBytes().length;
    }

    /** The bytes of this encoding's byte order mark, or an empty array. */
    public byte[] bomBytes() {
        if (!bom) return new byte[0];
        String n = charset.name();
        return switch (n) {
            case "UTF-8" -> BOM_UTF8;
            case "UTF-16LE" -> BOM_UTF16LE;
            case "UTF-16BE" -> BOM_UTF16BE;
            case "UTF-32LE" -> BOM_UTF32LE;
            case "UTF-32BE" -> BOM_UTF32BE;
            default -> new byte[0];
        };
    }

    /** The name shown to the user, such as "UTF-8", "UTF-8 with BOM" or "UTF-16 LE". */
    public String label() {
        String n = charset.name();
        String shown = switch (n) {
            case "UTF-16LE" -> "UTF-16 LE";
            case "UTF-16BE" -> "UTF-16 BE";
            case "UTF-32LE" -> "UTF-32 LE";
            case "UTF-32BE" -> "UTF-32 BE";
            default -> charset.displayName();
        };
        if (!bom) return shown;
        return n.equals("UTF-8") ? shown + " with BOM" : shown;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[i] != prefix[i]) return false;
        return true;
    }

    /** The encodings offered in the status bar menu, in order. Only those this Java supports. */
    public static List<TextEncoding> choices() {
        List<TextEncoding> list = new ArrayList<>();
        list.add(UTF_8);
        list.add(UTF_8_BOM);
        list.add(UTF_16LE_BOM);
        list.add(UTF_16BE_BOM);
        for (String name : new String[]{"ISO-8859-1", "ISO-8859-2", "ISO-8859-15", "windows-1252", "windows-1251",
                "x-MacRoman", "US-ASCII", "KOI8-R", "Shift_JIS", "EUC-JP", "ISO-2022-JP", "GB2312", "GBK", "Big5", "EUC-KR"}) {
            if (Charset.isSupported(name)) list.add(new TextEncoding(Charset.forName(name), false));
        }
        return list;
    }
}
