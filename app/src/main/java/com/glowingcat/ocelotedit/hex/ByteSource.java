/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

/** Read-only bytes at long offsets: a file, or an array in memory. */
public interface ByteSource {

    /** Number of bytes. */
    long length();

    /**
     * Copies up to {@code len} bytes starting at {@code offset} into {@code dst}. Returns the number
     * copied, which is less than {@code len} only at the end; 0 at or after the end.
     *
     * @throws java.io.UncheckedIOException if the bytes cannot be read
     */
    int read(long offset, byte[] dst, int dstOffset, int len);

    /** Lets go of any operating system resource, such as an open file. A later read may open it again. */
    default void release() { }

    /** Releases for good. */
    default void close() { release(); }
}
