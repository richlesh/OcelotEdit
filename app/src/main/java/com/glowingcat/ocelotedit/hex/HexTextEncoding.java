/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How the text column of the hex editor reads the bytes: ASCII, a one-byte character set, UTF-8 or
 * UTF-16. Each byte of a row gets a cell; a character that takes several bytes is shown in the cell
 * of its first byte and the others are marked as continuations.
 */
public final class HexTextEncoding {

    /** What a cell of the text column shows. */
    public record Cell(String glyph, boolean continuation) { }

    private enum Kind { ASCII, SINGLE, UTF8, UTF16LE, UTF16BE }

    /** Shown for a byte that is not a printable character. */
    public static final String PLACEHOLDER = "\u00b7";

    private static final Cell PLACEHOLDER_CELL = new Cell(PLACEHOLDER, false);
    private static final Cell CONTINUATION = new Cell("", true);

    private final String label;
    private final Charset charset;
    private final Kind kind;
    private final Cell[] table; // for the one-byte kinds

    public static final HexTextEncoding ASCII = new HexTextEncoding("ASCII", StandardCharsets.US_ASCII, Kind.ASCII);
    public static final HexTextEncoding UTF_8 = new HexTextEncoding("UTF-8", StandardCharsets.UTF_8, Kind.UTF8);
    public static final HexTextEncoding UTF_16LE = new HexTextEncoding("UTF-16 LE", StandardCharsets.UTF_16LE, Kind.UTF16LE);
    public static final HexTextEncoding UTF_16BE = new HexTextEncoding("UTF-16 BE", StandardCharsets.UTF_16BE, Kind.UTF16BE);

    private HexTextEncoding(String label, Charset charset, Kind kind) {
        this.label = label;
        this.charset = charset;
        this.kind = kind;
        if (kind == Kind.ASCII || kind == Kind.SINGLE) {
            table = new Cell[256];
            for (int b = 0; b < 256; b++) table[b] = oneByte(b);
        } else {
            table = null;
        }
    }

    private Cell oneByte(int b) {
        if (kind == Kind.ASCII) {
            return b >= 0x20 && b < 0x7F ? new Cell(String.valueOf((char) b), false) : PLACEHOLDER_CELL;
        }
        String s = new String(new byte[]{(byte) b}, charset);
        return s.length() == 1 && printable(s.charAt(0)) ? new Cell(s, false) : PLACEHOLDER_CELL;
    }

    public String label() { return label; }
    public Charset charset() { return charset; }

    /** Name that stays the same between runs, for saving the choice. */
    public String id() { return charset.name().toLowerCase(Locale.ROOT); }

    @Override
    public String toString() { return label; }

    /** Every encoding the text column offers that this Java supports. */
    public static List<HexTextEncoding> choices() {
        List<HexTextEncoding> list = new ArrayList<>();
        list.add(ASCII);
        for (String name : new String[]{"ISO-8859-1", "windows-1252", "x-MacRoman", "ISO-8859-2", "ISO-8859-15",
                "windows-1251", "KOI8-R"}) {
            if (Charset.isSupported(name)) {
                Charset cs = Charset.forName(name);
                list.add(new HexTextEncoding(labelOf(cs), cs, Kind.SINGLE));
            }
        }
        list.add(UTF_8);
        list.add(UTF_16LE);
        list.add(UTF_16BE);
        return list;
    }

    private static String labelOf(Charset cs) {
        return switch (cs.name()) {
            case "ISO-8859-1" -> "Latin-1 (ISO-8859-1)";
            case "windows-1252" -> "Windows Latin-1 (Windows-1252)";
            case "x-MacRoman" -> "Mac Roman";
            case "ISO-8859-2" -> "Latin-2 (ISO-8859-2)";
            case "ISO-8859-15" -> "Latin-9 (ISO-8859-15)";
            case "windows-1251" -> "Windows Cyrillic (Windows-1251)";
            default -> cs.displayName();
        };
    }

    /** The choice with this {@link #id()}, or null. */
    public static HexTextEncoding byId(String id) {
        if (id == null) return null;
        for (HexTextEncoding e : choices()) if (e.id().equals(id.toLowerCase(Locale.ROOT))) return e;
        return null;
    }

    /** The choice closest to a character set: the same set if offered, otherwise ASCII. */
    public static HexTextEncoding forCharset(Charset cs) {
        for (HexTextEncoding e : choices()) if (e.charset.equals(cs)) return e;
        return ASCII;
    }

    // ---------------------------------------------------------------- reading bytes

    /** True for a character worth showing: not a control, format, unassigned, private-use or odd space character. */
    static boolean printable(int cp) {
        if (cp == ' ') return true;
        switch (Character.getType(cp)) {
            case Character.CONTROL, Character.FORMAT, Character.UNASSIGNED, Character.SURROGATE, Character.PRIVATE_USE,
                 Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR, Character.SPACE_SEPARATOR:
                return false;
            default:
                return true;
        }
    }

    /** How many bytes before a row must be supplied to {@link #decode} so a character that starts earlier is recognized. */
    public int lookBehind() {
        return kind == Kind.UTF8 ? 3 : (kind == Kind.UTF16LE || kind == Kind.UTF16BE) ? 2 : 0;
    }

    /** How many bytes after a row must be supplied so a character that ends later is recognized. */
    public int lookAhead() {
        return kind == Kind.UTF8 ? 3 : (kind == Kind.UTF16LE || kind == Kind.UTF16BE) ? 3 : 0;
    }

    /**
     * Gives a cell for each of {@code count} bytes starting at {@code data[start]}. The array may hold
     * {@link #lookBehind} bytes before {@code start} and {@link #lookAhead} bytes after the row; they are
     * used to recognize characters that run across the row's edges, and everything past the array is
     * taken to be the end of the content. The row must begin at an even offset for UTF-16.
     */
    public Cell[] decode(byte[] data, int start, int count) {
        Cell[] cells = new Cell[count];
        for (int i = 0; i < count; i++) {
            int idx = start + i;
            switch (kind) {
                case ASCII, SINGLE -> cells[i] = table[data[idx] & 0xFF];
                case UTF8 -> cells[i] = utf8(data, idx);
                default -> cells[i] = utf16(data, idx, i, kind == Kind.UTF16LE);
            }
        }
        return cells;
    }

    private static int leadLength(int b) {
        if (b >= 0xC2 && b <= 0xDF) return 2;
        if (b >= 0xE0 && b <= 0xEF) return 3;
        if (b >= 0xF0 && b <= 0xF4) return 4;
        return 0;
    }

    /** True if {@code data[at...]} holds a well-formed UTF-8 sequence of {@code len} bytes. */
    private static boolean validSequence(byte[] data, int at, int len) {
        if (at < 0 || at + len > data.length) return false;
        int b0 = data[at] & 0xFF;
        for (int k = 1; k < len; k++) {
            if ((data[at + k] & 0xC0) != 0x80) return false;
        }
        int b1 = data[at + 1] & 0xFF;
        if (len == 3) {
            if (b0 == 0xE0 && b1 < 0xA0) return false;  // overlong
            if (b0 == 0xED && b1 > 0x9F) return false;  // a surrogate
        } else if (len == 4) {
            if (b0 == 0xF0 && b1 < 0x90) return false;  // overlong
            if (b0 == 0xF4 && b1 > 0x8F) return false;  // beyond U+10FFFF
        }
        return true;
    }

    private static Cell utf8(byte[] data, int idx) {
        int b = data[idx] & 0xFF;
        if (b < 0x80) return b >= 0x20 && b < 0x7F ? new Cell(String.valueOf((char) b), false) : PLACEHOLDER_CELL;
        if ((b & 0xC0) == 0x80) {
            // A continuation byte belongs to the nearest lead byte before it, if that sequence reaches this far
            for (int k = 1; k <= 3; k++) {
                int j = idx - k;
                if (j < 0) break;
                int bj = data[j] & 0xFF;
                if ((bj & 0xC0) == 0x80) continue;
                int len = leadLength(bj);
                return len > k && validSequence(data, j, len) ? CONTINUATION : PLACEHOLDER_CELL;
            }
            return PLACEHOLDER_CELL;
        }
        int len = leadLength(b);
        if (len == 0 || !validSequence(data, idx, len)) return PLACEHOLDER_CELL;
        String s = new String(data, idx, len, StandardCharsets.UTF_8);
        return printable(s.codePointAt(0)) ? new Cell(s, false) : PLACEHOLDER_CELL;
    }

    private static int unit(byte[] data, int at, boolean little) {
        int a = data[at] & 0xFF;
        int b = data[at + 1] & 0xFF;
        return little ? a | b << 8 : a << 8 | b;
    }

    private static Cell utf16(byte[] data, int idx, int rowIndex, boolean little) {
        boolean leadByte = rowIndex % 2 == 0;
        int unitStart = leadByte ? idx : idx - 1;
        if (!leadByte) {
            // The second byte of a unit shows nothing of its own, unless the unit is not a character
            return unit16(data, unitStart, little) == null ? PLACEHOLDER_CELL : CONTINUATION;
        }
        Cell c = unit16(data, unitStart, little);
        return c == null ? PLACEHOLDER_CELL : c;
    }

    /** The cell for the unit at {@code at}, or null if it is not a printable character. */
    private static Cell unit16(byte[] data, int at, boolean little) {
        if (at < 0 || at + 1 >= data.length) return null;
        int u = unit(data, at, little);
        if (Character.isHighSurrogate((char) u)) {
            if (at + 3 >= data.length) return null;
            int low = unit(data, at + 2, little);
            if (!Character.isLowSurrogate((char) low)) return null;
            int cp = Character.toCodePoint((char) u, (char) low);
            return printable(cp) ? new Cell(new String(Character.toChars(cp)), false) : null;
        }
        if (Character.isLowSurrogate((char) u)) {
            // The second half of a pair is part of the previous unit's character
            if (at >= 2 && Character.isHighSurrogate((char) unit(data, at - 2, little))) return CONTINUATION;
            return null;
        }
        return printable(u) ? new Cell(String.valueOf((char) u), false) : null;
    }

    // ---------------------------------------------------------------- writing characters

    /** The bytes for a typed character, or null if this encoding cannot hold it. */
    public byte[] encode(int codePoint) {
        if (!printable(codePoint)) return null;
        switch (kind) {
            case ASCII:
                return codePoint < 0x7F ? new byte[]{(byte) codePoint} : null;
            case SINGLE: {
                String s = new String(Character.toChars(codePoint));
                if (!charset.newEncoder().canEncode(s)) return null;
                byte[] b = s.getBytes(charset);
                return b.length == 1 ? b : null;
            }
            default:
                return new String(Character.toChars(codePoint)).getBytes(charset);
        }
    }
}
