/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import org.junit.Test;

public class FileByteSourceTest {

    private static File tempFile(byte[] content) throws Exception {
        File f = File.createTempFile("hexsrc", ".bin");
        f.deleteOnExit();
        Files.write(f.toPath(), content);
        return f;
    }

    @Test
    public void readsAnyRangeIncludingAcrossBlocks() throws Exception {
        byte[] data = new byte[FileByteSource.BLOCK * 3 + 123];
        new Random(1).nextBytes(data);
        File f = tempFile(data);
        FileByteSource s = new FileByteSource(f);
        assertEquals(data.length, s.length());
        Random rnd = new Random(2);
        for (int i = 0; i < 200; i++) {
            int at = rnd.nextInt(data.length);
            int len = 1 + rnd.nextInt(FileByteSource.BLOCK * 2);
            byte[] got = new byte[len];
            int n = s.read(at, got, 0, len);
            assertEquals(Math.min(len, data.length - at), n);
            assertArrayEquals(Arrays.copyOfRange(data, at, at + n), Arrays.copyOf(got, n));
        }
        s.close();
    }

    @Test
    public void readingAtOrPastTheEndGivesNothing() throws Exception {
        FileByteSource s = new FileByteSource(tempFile("abc".getBytes()));
        byte[] buf = new byte[10];
        assertEquals(0, s.read(3, buf, 0, 10));
        assertEquals(0, s.read(100, buf, 0, 10));
        assertEquals(0, s.read(-1, buf, 0, 10));
        assertEquals(0, s.read(0, buf, 0, 0));
        assertEquals(2, s.read(1, buf, 0, 10));
        s.close();
    }

    @Test
    public void anEmptyFileIsFine() throws Exception {
        FileByteSource s = new FileByteSource(tempFile(new byte[0]));
        assertEquals(0, s.length());
        assertEquals(0, s.read(0, new byte[4], 0, 4));
        s.close();
    }

    @Test
    public void afterReleaseTheFileCanBeDeletedAndReadingOpensItAgain() throws Exception {
        File f = tempFile("hello".getBytes());
        FileByteSource s = new FileByteSource(f);
        byte[] buf = new byte[5];
        s.read(0, buf, 0, 5);
        s.release();
        // On Windows an open file cannot be replaced or deleted, so this proves the handle is gone
        File copy = new File(f.getParentFile(), f.getName() + ".moved");
        Files.move(f.toPath(), copy.toPath());
        copy.deleteOnExit();
        Files.write(f.toPath(), "HELLO".getBytes());
        // The cache was dropped too, so the next read sees the new file
        s.read(0, buf, 0, 5);
        assertEquals("HELLO", new String(buf));
        s.close();
    }

    @Test
    public void aFileLargerThanTwoGigabytesCanBeReadAtItsEnd() throws Exception {
        // Windows writes every byte of the gap when a byte is written at 2 GB, which is slow and fills the disk;
        // the offset arithmetic is the same everywhere, and the 6 GB virtual-source tests cover it there
        org.junit.Assume.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"));
        File f = File.createTempFile("big", ".bin");
        f.deleteOnExit();
        long size = 2L * 1024 * 1024 * 1024 + 4096;
        try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
            raf.setLength(size);
            raf.seek(size - 4);
            raf.write("TAIL".getBytes());
        }
        FileByteSource s = new FileByteSource(f);
        assertEquals(size, s.length());
        byte[] buf = new byte[8];
        assertEquals(4, s.read(size - 4, buf, 0, 8));
        assertEquals("TAIL", new String(buf, 0, 4));
        assertTrue(s.read(1L << 31, buf, 0, 8) == 8);
        s.close();
        f.delete();
    }
}
