/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

/** Bytes held in memory. */
public final class ArrayByteSource implements ByteSource {

    private final byte[] data;

    public ArrayByteSource(byte[] data) {
        this.data = data;
    }

    @Override
    public long length() {
        return data.length;
    }

    @Override
    public int read(long offset, byte[] dst, int dstOffset, int len) {
        if (offset < 0 || offset >= data.length || len <= 0) return 0;
        int n = (int) Math.min(len, data.length - offset);
        System.arraycopy(data, (int) offset, dst, dstOffset, n);
        return n;
    }
}
