/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.text.DecimalFormat;

/** Sizes of files for people to read. */
public final class Sizes {

    private Sizes() {}

    /** 1 byte, 512 bytes, 1.5 KB, 3.2 MB. */
    public static String format(long bytes) {
        if (bytes < 1024) return bytes + (bytes == 1 ? " byte" : " bytes");
        String[] units = {"KB", "MB", "GB", "TB"};
        double v = bytes;
        int u = -1;
        do {
            v /= 1024;
            u++;
        } while (v >= 1024 && u < units.length - 1);
        return new DecimalFormat("#,##0.#").format(v) + " " + units[u];
    }
}
