/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Random;
import java.util.Set;
import org.junit.Assume;
import org.junit.Test;

public class HexSaverTest {

    private static Path dir() throws IOException {
        return Files.createTempDirectory("hexsave");
    }

    private static PieceTable open(Path file) throws IOException {
        return new PieceTable(new FileByteSource(file.toFile()));
    }

    private static String[] listing(Path dir) throws IOException {
        try (var s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString()).sorted().toArray(String[]::new);
        }
    }

    @Test
    public void savingWritesTheEditedContentAndLeavesNoTemporaryFile() throws Exception {
        Path d = dir();
        Path f = d.resolve("a.bin");
        Files.write(f, "0123456789".getBytes());
        PieceTable t = open(f);
        t.insert(5, "--".getBytes(), false);
        t.delete(0, 2, false);
        t.overwrite(0, "XY".getBytes(), false);
        byte[] expected = new byte[(int) t.length()];
        t.read(0, expected, 0, expected.length);
        assertEquals("XY4--56789", new String(expected));

        HexSaver.save(t, f.toFile());
        assertArrayEquals(expected, Files.readAllBytes(f));
        assertArrayEquals(new String[]{"a.bin"}, listing(d));
        // The table now reads from the saved file and has no edits or history
        assertFalse(t.isDirty());
        assertFalse(t.canUndo());
        byte[] again = new byte[(int) t.length()];
        t.read(0, again, 0, again.length);
        assertArrayEquals(expected, again);
        boolean[] flags = new boolean[3];
        t.changedFlags(0, 3, flags);
        assertFalse(flags[0]);

        // Editing and saving again works on the new file
        t.insert(0, ">".getBytes(), false);
        HexSaver.save(t, f.toFile());
        assertEquals(">XY4--56789", Files.readString(f));
        t.original().close();
    }

    @Test
    public void saveAsWritesANewFileAndLeavesTheOriginalAlone() throws Exception {
        Path d = dir();
        Path f = d.resolve("a.bin");
        Files.write(f, "original".getBytes());
        PieceTable t = open(f);
        t.insert(0, "new ".getBytes(), false);
        File out = HexSaver.save(t, d.resolve("b.bin").toFile());
        assertEquals("new original", Files.readString(d.resolve("b.bin")));
        assertEquals("original", Files.readString(f));
        assertEquals(d.resolve("b.bin").toAbsolutePath().toFile(), out);
        assertEquals("new original", new String(read(t)));
        t.original().close();
    }

    private static byte[] read(PieceTable t) {
        byte[] b = new byte[(int) t.length()];
        t.read(0, b, 0, b.length);
        return b;
    }

    @Test
    public void anEmptyAndAMemoryTableCanBeSaved() throws Exception {
        Path d = dir();
        PieceTable empty = new PieceTable(new ArrayByteSource(new byte[0]));
        HexSaver.save(empty, d.resolve("empty.bin").toFile());
        assertEquals(0, Files.size(d.resolve("empty.bin")));
        empty.original().close();

        PieceTable mem = new PieceTable(new ArrayByteSource("abc".getBytes()));
        mem.insert(3, "def".getBytes(), false);
        HexSaver.save(mem, d.resolve("mem.bin").toFile());
        assertEquals("abcdef", Files.readString(d.resolve("mem.bin")));
        mem.original().close();
    }

    @Test
    public void aLargerFileKeepsEveryByteThroughSeveralEdits() throws Exception {
        Path d = dir();
        Path f = d.resolve("big.bin");
        byte[] data = new byte[3_000_000];
        new Random(7).nextBytes(data);
        Files.write(f, data);
        PieceTable t = open(f);
        t.delete(1_000_000, 500_000, false);
        t.insert(2_000_000, new byte[]{1, 2, 3}, false);
        t.overwrite(10, new byte[]{9, 9, 9, 9}, false);
        byte[] expected = read(t);
        HexSaver.save(t, f.toFile());
        assertArrayEquals(expected, Files.readAllBytes(f));
        t.original().close();
    }

    @Test
    public void permissionsOfAnExistingFileAreKept() throws Exception {
        Path d = dir();
        Path f = d.resolve("perm.bin");
        Files.write(f, "x".getBytes());
        Set<PosixFilePermission> perms = PosixFilePermissions.fromString("rw-r-----");
        try {
            Files.setPosixFilePermissions(f, perms);
        } catch (UnsupportedOperationException e) {
            Assume.assumeNoException("no POSIX permissions here", e);
        }
        PieceTable t = open(f);
        t.insert(0, "y".getBytes(), false);
        HexSaver.save(t, f.toFile());
        assertEquals(perms, Files.getPosixFilePermissions(f));
        t.original().close();
    }

    @Test
    public void savingThroughASymbolicLinkUpdatesTheTargetAndKeepsTheLink() throws Exception {
        Path d = dir();
        Path real = d.resolve("real.bin");
        Path link = d.resolve("link.bin");
        Files.write(real, "data".getBytes());
        try {
            Files.createSymbolicLink(link, real);
        } catch (UnsupportedOperationException | IOException e) {
            Assume.assumeNoException("no symbolic links here", e);
        }
        PieceTable t = open(link);
        t.insert(4, "!".getBytes(), false);
        HexSaver.save(t, link.toFile());
        assertTrue(Files.isSymbolicLink(link));
        assertEquals("data!", Files.readString(real));
        t.original().close();
    }

    @Test
    public void aFailedSaveLeavesTheTargetAndTheEditsAlone() throws Exception {
        Path d = dir();
        Path sub = Files.createDirectory(d.resolve("locked"));
        Path f = sub.resolve("a.bin");
        Files.write(f, "keep".getBytes());
        PieceTable t = open(f);
        t.insert(0, "lost? ".getBytes(), false);
        try {
            Files.setPosixFilePermissions(sub, PosixFilePermissions.fromString("r-xr-xr-x"));
        } catch (UnsupportedOperationException e) {
            Assume.assumeNoException("no POSIX permissions here", e);
        }
        Assume.assumeFalse("running as a user who ignores permissions", Files.isWritable(sub));
        try {
            HexSaver.save(t, f.toFile());
            fail("the folder cannot be written to");
        } catch (IOException expected) {
            // expected
        } finally {
            Files.setPosixFilePermissions(sub, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        assertEquals("keep", Files.readString(f));
        assertArrayEquals(new String[]{"a.bin"}, listing(sub));
        assertTrue(t.isDirty());
        assertEquals("lost? keep", new String(read(t)));
        t.original().close();
    }
}
