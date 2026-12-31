/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads a file at random offsets without loading it. Recently read blocks are kept, so scrolling
 * around a screenful of bytes does not touch the disk. The file is opened on first use and again
 * after {@link #release()}, so it can be replaced while the editor stays open.
 */
public final class FileByteSource implements ByteSource {

    static final int BLOCK = 64 * 1024;
    private static final int CACHED_BLOCKS = 32;

    private final File file;
    private final long length;
    private RandomAccessFile raf;
    private final Map<Long, byte[]> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, byte[]> eldest) {
            return size() > CACHED_BLOCKS;
        }
    };

    /** @throws IOException if the file cannot be opened for reading */
    public FileByteSource(File file) throws IOException {
        this.file = file;
        try (RandomAccessFile probe = new RandomAccessFile(file, "r")) {
            this.length = probe.length();
        }
    }

    public File file() { return file; }

    @Override
    public long length() {
        return length;
    }

    @Override
    public synchronized int read(long offset, byte[] dst, int dstOffset, int len) {
        if (offset < 0 || offset >= length || len <= 0) return 0;
        int total = (int) Math.min(len, length - offset);
        int done = 0;
        try {
            while (done < total) {
                long pos = offset + done;
                long blockNo = pos / BLOCK;
                byte[] block = block(blockNo);
                int inBlock = (int) (pos - blockNo * BLOCK);
                int n = Math.min(total - done, block.length - inBlock);
                if (n <= 0) break; // the file got shorter than it was when opened
                System.arraycopy(block, inBlock, dst, dstOffset + done, n);
                done += n;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return done;
    }

    private byte[] block(long blockNo) throws IOException {
        byte[] block = cache.get(blockNo);
        if (block != null) return block;
        if (raf == null) raf = new RandomAccessFile(file, "r");
        long start = blockNo * BLOCK;
        int size = (int) Math.min(BLOCK, Math.max(0, raf.length() - start));
        block = new byte[size];
        raf.seek(start);
        raf.readFully(block);
        cache.put(blockNo, block);
        return block;
    }

    @Override
    public synchronized void release() {
        cache.clear();
        if (raf != null) {
            try {
                raf.close();
            } catch (IOException e) {
                // Nothing more can be done with a handle that will not close
            }
            raf = null;
        }
    }
}
