/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.io.File;
import java.io.IOException;

/** A document open in a window: a file on disk, or a new one that has not been saved yet. */
public final class OpenFile {

    private File file;
    private File canonical;
    private final String untitledName;
    private boolean dirty;
    private FileKind kind = FileKind.TEXT;
    private TextDocument document;
    private HexDocument hex;

    /** @param file the path as the user opened it, which is what the window shows */
    public OpenFile(File file) {
        this.untitledName = null;
        setFile(file);
    }

    private OpenFile(String untitledName) {
        this.untitledName = untitledName;
    }

    /** A new document with no file yet. */
    static OpenFile untitled(String name) {
        return new OpenFile(name);
    }

    /** The path, or null for a new document that has not been saved. */
    public File file() { return file; }

    /** The path with links resolved, used to tell whether two entries are the same file. Null for a new document. */
    public File canonical() { return canonical; }

    public boolean isUntitled() { return file == null; }

    /** Gives a new document a file after Save As, or points the entry at a renamed file. */
    void setFile(File f) {
        this.file = f.getAbsoluteFile();
        this.canonical = resolve(this.file);
    }

    /**
     * The path with symbolic links resolved. {@code File.getCanonicalFile} does not resolve links on
     * Windows, so the real path is asked for first; a file that does not exist yet falls back to it.
     */
    static File resolve(File file) {
        try {
            return file.toPath().toRealPath().toFile();
        } catch (IOException | RuntimeException e) {
            try {
                return file.getCanonicalFile();
            } catch (IOException ex) {
                return file.getAbsoluteFile();
            }
        }
    }

    public boolean isDirty() { return dirty; }
    public void setDirty(boolean dirty) { this.dirty = dirty; }

    FileKind kind() { return kind; }
    void setKind(FileKind kind) { this.kind = kind; }

    /** The text editor state, or null while the file is shown in the hex editor. */
    TextDocument document() { return document; }
    void setDocument(TextDocument document) { this.document = document; }

    /** The hex editor state, or null while the file is shown in the text editor. */
    HexDocument hex() { return hex; }
    void setHex(HexDocument hex) { this.hex = hex; }

    public String name() { return file != null ? file.getName() : untitledName; }

    /** The name as shown in the file list: a bullet in front marks unsaved changes. */
    @Override
    public String toString() {
        return (dirty ? "\u2022 " : "") + name();
    }
}
