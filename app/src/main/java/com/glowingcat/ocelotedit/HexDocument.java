/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.hex.ArrayByteSource;
import com.glowingcat.ocelotedit.hex.ByteSource;
import com.glowingcat.ocelotedit.hex.FileByteSource;
import com.glowingcat.ocelotedit.hex.HexTextEncoding;
import com.glowingcat.ocelotedit.hex.HexView;
import com.glowingcat.ocelotedit.hex.PieceTable;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * The hex editing state of one file: the editor, the bytes behind it, and when the file was last
 * read or written. A file that was switched over from text mode also remembers how its text was
 * stored, so switching back restores it.
 */
final class HexDocument {

    private final HexView view;
    private final PieceTable table;
    private long lastModifiedOnDisk;
    /** True when the bytes differ from the file although no edit shows in the table, for example text that was unsaved. */
    private boolean forcedDirty;

    // How the text was stored, when this document came from text mode
    private TextEncoding textEncoding;
    private String lineEnding;
    private String textSyntax;

    private HexDocument(PieceTable table, HexTextEncoding encoding, Preferences prefs, boolean dark, HexView.Listener listener) {
        this.table = table;
        this.view = new HexView(table, encoding, prefs.isHexUppercase());
        this.view.setListener(listener);
        applyPreferences(prefs, dark);
    }

    /** Opens a file for hex editing without reading it. */
    static HexDocument open(File file, Preferences prefs, boolean dark, HexView.Listener listener) throws IOException {
        FileByteSource source = new FileByteSource(file);
        PieceTable table = new PieceTable(source);
        HexDocument d = new HexDocument(table, guessTextEncoding(source), prefs, dark, listener);
        d.lastModifiedOnDisk = file.lastModified();
        return d;
    }

    /** Hex editing of bytes that are only in memory, such as a new text document that was switched to hex. */
    static HexDocument fromBytes(byte[] bytes, HexTextEncoding encoding, Preferences prefs, boolean dark,
                                 HexView.Listener listener) {
        return new HexDocument(new PieceTable(new ArrayByteSource(bytes)), encoding, prefs, dark, listener);
    }

    /** Picks how to show the start of a file in the text column: UTF-8 if it is valid UTF-8 with some non-ASCII, else ASCII. */
    static HexTextEncoding guessTextEncoding(ByteSource source) {
        byte[] head = new byte[FileKind.SNIFF_BYTES];
        int n = source.read(0, head, 0, head.length);
        byte[] bytes = java.util.Arrays.copyOf(head, n);
        TextEncoding bom = TextEncoding.fromByteOrderMark(bytes);
        if (bom != null) return HexTextEncoding.forCharset(bom.charset());
        boolean nonAscii = false;
        for (byte b : bytes) if (b < 0) nonAscii = true;
        if (!nonAscii) return HexTextEncoding.ASCII;
        // A multi-byte character can be cut off at the end of the sample, so ignore the last few bytes
        byte[] trimmed = java.util.Arrays.copyOf(bytes, Math.max(0, bytes.length - 3));
        try {
            StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(trimmed));
            return HexTextEncoding.UTF_8;
        } catch (java.nio.charset.CharacterCodingException e) {
            return HexTextEncoding.ASCII;
        }
    }

    HexView view() { return view; }
    PieceTable table() { return table; }
    JComponent component() { return view; }

    boolean isDirty() { return forcedDirty || table.isDirty(); }
    void setForcedDirty(boolean dirty) { this.forcedDirty = dirty; }

    long lastModifiedOnDisk() { return lastModifiedOnDisk; }
    void setLastModifiedOnDisk(long millis) { this.lastModifiedOnDisk = millis; }

    TextEncoding textEncoding() { return textEncoding; }
    String lineEnding() { return lineEnding; }
    String textSyntax() { return textSyntax; }

    /** Remembers how the text this document came from was stored. */
    void rememberTextOrigin(TextEncoding encoding, String lineEnding, String syntax) {
        this.textEncoding = encoding;
        this.lineEnding = lineEnding;
        this.textSyntax = syntax;
    }

    /** All the bytes. Only for content small enough to hold in memory. */
    byte[] bytes() {
        byte[] b = new byte[(int) table.length()];
        table.read(0, b, 0, b.length);
        return b;
    }

    /** After the bytes were written to disk: nothing differs from the file now. */
    void saved(long modified) {
        forcedDirty = false;
        lastModifiedOnDisk = modified;
        view.contentReplaced();
    }

    /** Reads the file again, throwing away every edit and the undo history. */
    void reload(File file) throws IOException {
        FileByteSource fresh = new FileByteSource(file);
        ByteSource old = table.original();
        table.reset(fresh);
        old.close();
        forcedDirty = false;
        lastModifiedOnDisk = file.lastModified();
        view.contentReplaced();
    }

    /** Lets go of the file, so it can be deleted or replaced. */
    void close() {
        table.original().close();
    }

    /** Fonts and colors from the settings and the light or dark theme. */
    void applyPreferences(Preferences prefs, boolean dark) {
        Theme t = dark ? Theme.DARK : Theme.LIGHT;
        view.setAppearance(new Font(prefs.getEditorFontFamily(), Font.PLAIN, prefs.getEditorFontSize()),
                t.editorBackground, t.editorForeground, t.lineNumberForeground, prefs.getHighlightColorObj(),
                dark ? new Color(0xFF7B6B) : new Color(0xC62828), t.lineNumberForeground, t.borderColor);
        view.setUpperCase(prefs.isHexUppercase());
    }
}
