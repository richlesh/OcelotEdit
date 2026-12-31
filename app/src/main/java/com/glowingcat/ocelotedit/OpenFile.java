/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.io.File;

/** A file open in a window: its path and whether it has unsaved changes. */
public final class OpenFile {

    private final File file;
    private final File canonical;
    private boolean dirty;

    /** @param file the path as the user opened it, which is what the window shows */
    public OpenFile(File file) {
        this.file = file.getAbsoluteFile();
        File c;
        try {
            c = file.getCanonicalFile();
        } catch (java.io.IOException e) {
            c = this.file;
        }
        this.canonical = c;
    }

    public File file() { return file; }

    /** The path with links resolved, used to tell whether two entries are the same file. */
    public File canonical() { return canonical; }
    public boolean isDirty() { return dirty; }
    public void setDirty(boolean dirty) { this.dirty = dirty; }

    public String name() { return file.getName(); }

    /** The name as shown in the file list: a bullet in front marks unsaved changes. */
    @Override
    public String toString() {
        return (dirty ? "\u2022 " : "") + name();
    }
}
