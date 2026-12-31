/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Random;
import org.junit.Test;

public class PieceTableTest {

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    private static byte[] all(PieceTable t) {
        byte[] out = new byte[(int) t.length()];
        assertEquals(out.length, t.read(0, out, 0, out.length));
        return out;
    }

    private static PieceTable of(String s) {
        return new PieceTable(new ArrayByteSource(s.getBytes()));
    }

    private static String text(PieceTable t) {
        return new String(all(t));
    }

    @Test
    public void anUntouchedTableShowsTheOriginal() {
        PieceTable t = of("hello");
        assertEquals(5, t.length());
        assertEquals("hello", text(t));
        assertFalse(t.isDirty());
        assertFalse(t.canUndo());
        assertEquals('e', t.get(1));
        assertEquals(-1, t.get(5));
        assertEquals(-1, t.get(-1));
    }

    @Test
    public void anEmptyTableCanBeInsertedInto() {
        PieceTable t = new PieceTable(new ArrayByteSource(new byte[0]));
        assertEquals(0, t.length());
        t.insert(0, "abc".getBytes(), false);
        assertEquals("abc", text(t));
        t.undo();
        assertEquals(0, t.length());
    }

    @Test
    public void insertAtTheStartMiddleAndEnd() {
        PieceTable t = of("0123456789");
        t.insert(0, "<".getBytes(), false);
        t.insert(6, "|".getBytes(), false);
        t.insert(t.length(), ">".getBytes(), false);
        assertEquals("<01234|56789>", text(t));
        assertEquals(13, t.length());
    }

    @Test
    public void deleteWithinAndAcrossPieces() {
        PieceTable t = of("0123456789");
        t.insert(5, "XY".getBytes(), false); // 01234XY56789
        t.delete(3, 4, false);               // removes 34XY
        assertEquals("012" + "56789", text(t));
        t.delete(0, t.length(), false);
        assertEquals(0, t.length());
        assertEquals("", text(t));
    }

    @Test
    public void overwriteKeepsTheLengthAndMarksTheBytesChanged() {
        PieceTable t = of("abcdef");
        t.overwrite(2, "XY".getBytes(), false);
        assertEquals("abXYef", text(t));
        assertEquals(6, t.length());
        boolean[] flags = new boolean[6];
        t.changedFlags(0, 6, flags);
        assertArrayEquals(new boolean[]{false, false, true, true, false, false}, flags);
        t.changedFlags(3, 3, flags);
        assertTrue(flags[0]);
        assertFalse(flags[1]);
    }

    @Test
    public void replaceCanChangeTheLength() {
        PieceTable t = of("abcdef");
        t.replace(1, 3, "XYZWV".getBytes(), false);
        assertEquals("aXYZWVef", text(t));
        t.replace(0, 2, new byte[0], false);
        assertEquals("YZWVef", text(t));
    }

    @Test
    public void readsAcrossPiecesAndStopsAtTheEnd() {
        PieceTable t = of("0123456789");
        t.insert(5, "abc".getBytes(), false);
        byte[] buf = new byte[20];
        int n = t.read(3, buf, 2, 8);
        assertEquals(8, n);
        assertEquals("34abc567", new String(buf, 2, 8));
        assertEquals(10, t.read(3, buf, 0, 100));
        assertEquals(0, t.read(13, buf, 0, 4));
        assertEquals(1, t.read(12, buf, 0, 4));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void insertingBeyondTheEndIsAnError() {
        of("abc").insert(4, new byte[]{1}, false);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void deletingBeyondTheEndIsAnError() {
        of("abc").delete(2, 2, false);
    }

    @Test
    public void undoAndRedoRestoreEachEditInTurn() {
        PieceTable t = of("abcdef");
        t.insert(3, "XX".getBytes(), false);
        t.delete(0, 2, false);
        t.overwrite(1, "Z".getBytes(), false);
        String finalText = text(t);
        assertEquals("cZXdef".length(), t.length());

        assertEquals(1, t.undo());
        assertEquals("cXXdef", text(t));
        assertEquals(0, t.undo());
        assertEquals("abcXXdef", text(t));
        assertEquals(3, t.undo());
        assertEquals("abcdef", text(t));
        assertEquals(-1, t.undo());
        assertFalse(t.canUndo());

        assertEquals(3, t.redo());
        assertEquals(0, t.redo());
        assertEquals(1, t.redo());
        assertEquals(finalText, text(t));
        assertEquals(-1, t.redo());
    }

    @Test
    public void aNewEditDiscardsWhatCouldHaveBeenRedone() {
        PieceTable t = of("abc");
        t.insert(0, "1".getBytes(), false);
        t.undo();
        assertTrue(t.canRedo());
        t.insert(0, "2".getBytes(), false);
        assertFalse(t.canRedo());
        assertEquals("2abc", text(t));
    }

    @Test
    public void joinedEditsUndoTogether() {
        PieceTable t = of("abcd");
        t.overwrite(1, "X".getBytes(), false);
        t.overwrite(1, "Y".getBytes(), true); // a second keystroke on the same byte
        t.overwrite(2, "Z".getBytes(), true);
        assertEquals("aYZd", text(t));
        t.undo();
        assertEquals("abcd", text(t));
        t.redo();
        assertEquals("aYZd", text(t));

        t.breakJoin();
        t.overwrite(0, "Q".getBytes(), true); // would join, but joining was blocked
        t.undo();
        assertEquals("aYZd", text(t));
    }

    @Test
    public void dirtyFollowsTheSavedState() {
        PieceTable t = of("abc");
        t.insert(1, "x".getBytes(), false);
        assertTrue(t.isDirty());
        t.markSaved();
        assertFalse(t.isDirty());
        t.insert(0, "y".getBytes(), false);
        assertTrue(t.isDirty());
        t.undo();
        assertFalse("back at the saved content", t.isDirty());
        t.undo();
        assertTrue("before the saved content", t.isDirty());
        t.redo();
        assertFalse(t.isDirty());
        t.redo();
        assertTrue(t.isDirty());
        // A new edit after undoing past the saved point can never get back to it
        t.undo();
        t.undo();
        t.insert(0, "z".getBytes(), false);
        t.undo();
        assertTrue(t.isDirty());
    }

    @Test
    public void editsAfterASaveDoNotJoinTheSavedStep() {
        PieceTable t = of("abc");
        t.insert(0, "1".getBytes(), false);
        t.markSaved();
        t.insert(1, "2".getBytes(), true);
        t.undo();
        assertEquals("1abc", text(t));
        assertFalse(t.isDirty());
    }

    @Test
    public void adjacentTypedBytesStayOnePiece() {
        PieceTable t = of("0123456789");
        for (int i = 0; i < 100; i++) t.insert(5 + i, new byte[]{(byte) 'a'}, i > 0);
        assertEquals(110, t.length());
        assertTrue("pieces: " + t.pieceCount(), t.pieceCount() <= 3);
        // 100 joined inserts are one undo step
        t.undo();
        assertEquals("0123456789", text(t));
    }

    @Test
    public void writeToProducesTheWholeContent() throws Exception {
        PieceTable t = of("0123456789");
        t.insert(3, "ab".getBytes(), false);
        t.delete(8, 2, false);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        t.writeTo(out);
        assertArrayEquals(all(t), out.toByteArray());
    }

    @Test
    public void resetStartsOverWithNewBytes() {
        PieceTable t = of("abc");
        t.insert(0, "x".getBytes(), false);
        t.reset(new ArrayByteSource("hello".getBytes()));
        assertEquals("hello", text(t));
        assertFalse(t.isDirty());
        assertFalse(t.canUndo());
        boolean[] f = new boolean[5];
        t.changedFlags(0, 5, f);
        assertFalse(f[0]);
    }

    /** A source of pseudo-random bytes that never exists in memory, to prove offsets beyond 2 GB work. */
    private static final class Virtual implements ByteSource {
        final long length;

        Virtual(long length) {
            this.length = length;
        }

        static byte at(long i) {
            return (byte) ((i * 2654435761L) >>> 13);
        }

        @Override public long length() { return length; }

        @Override
        public int read(long offset, byte[] dst, int off, int len) {
            if (offset >= length) return 0;
            int n = (int) Math.min(len, length - offset);
            for (int i = 0; i < n; i++) dst[off + i] = at(offset + i);
            return n;
        }
    }

    @Test
    public void aSixGigabyteSourceIsEditedWithoutBeingLoaded() {
        long size = 6L * 1024 * 1024 * 1024;
        PieceTable t = new PieceTable(new Virtual(size));
        long middle = 4_000_000_000L;
        byte[] before = new byte[4];
        t.read(middle, before, 0, 4);
        assertEquals(Virtual.at(middle), before[0]);

        t.insert(middle, "HEX!".getBytes(), false);
        assertEquals(size + 4, t.length());
        byte[] got = new byte[8];
        t.read(middle - 2, got, 0, 8);
        assertEquals(Virtual.at(middle - 2), got[0]);
        assertEquals("HEX!", new String(got, 2, 4));
        assertEquals(Virtual.at(middle), got[6]);

        t.delete(1_000_000_000L, 2_000_000_000L, false);
        assertEquals(size + 4 - 2_000_000_000L, t.length());
        t.read(1_000_000_000L - 1, got, 0, 2);
        assertEquals(Virtual.at(1_000_000_000L - 1), got[0]);
        assertEquals(Virtual.at(3_000_000_000L), got[1]);
        t.undo();
        t.undo();
        assertEquals(size, t.length());
        assertFalse(t.isDirty());
    }

    @Test
    public void randomEditsMatchAPlainByteArray() {
        Random rnd = new Random(12345);
        byte[] seed = new byte[500];
        rnd.nextBytes(seed);
        PieceTable t = new PieceTable(new ArrayByteSource(seed));
        byte[] ref = seed.clone();
        Deque<byte[]> undoRef = new ArrayDeque<>();
        Deque<byte[]> redoRef = new ArrayDeque<>();

        for (int step = 0; step < 4000; step++) {
            int op = rnd.nextInt(10);
            long len = ref.length;
            if (op < 3 || len == 0) { // insert
                int at = (int) rnd.nextInt((int) len + 1);
                byte[] data = new byte[1 + rnd.nextInt(8)];
                rnd.nextBytes(data);
                undoRef.push(ref);
                redoRef.clear();
                ref = splice(ref, at, 0, data);
                t.insert(at, data, false);
            } else if (op < 5) { // delete
                int at = rnd.nextInt((int) len);
                int n = 1 + rnd.nextInt((int) Math.min(len - at, 20));
                undoRef.push(ref);
                redoRef.clear();
                ref = splice(ref, at, n, new byte[0]);
                t.delete(at, n, false);
            } else if (op < 7) { // overwrite
                int at = rnd.nextInt((int) len);
                int n = 1 + rnd.nextInt((int) Math.min(len - at, 6));
                byte[] data = new byte[n];
                rnd.nextBytes(data);
                undoRef.push(ref);
                redoRef.clear();
                ref = splice(ref, at, n, data);
                t.overwrite(at, data, false);
            } else if (op < 8) { // replace with a different length
                int at = rnd.nextInt((int) len);
                int n = rnd.nextInt((int) Math.min(len - at, 10) + 1);
                byte[] data = new byte[rnd.nextInt(10)];
                rnd.nextBytes(data);
                if (n == 0 && data.length == 0) continue;
                undoRef.push(ref);
                redoRef.clear();
                ref = splice(ref, at, n, data);
                t.replace(at, n, data, false);
            } else if (op < 9) { // undo
                if (!undoRef.isEmpty()) {
                    redoRef.push(ref);
                    ref = undoRef.pop();
                    assertTrue(t.undo() >= 0);
                }
            } else { // redo
                if (!redoRef.isEmpty()) {
                    undoRef.push(ref);
                    ref = redoRef.pop();
                    assertTrue(t.redo() >= 0);
                }
            }
            if (step % 97 == 0 || step > 3990) {
                assertEquals("length at step " + step, ref.length, t.length());
                assertArrayEquals("content at step " + step, ref, all(t));
            }
        }
        assertArrayEquals(ref, all(t));
        // Undo everything: back to the original bytes
        while (t.canUndo()) t.undo();
        assertArrayEquals(seed, all(t));
        assertFalse(t.isDirty());
    }

    private static byte[] splice(byte[] a, int at, int remove, byte[] insert) {
        byte[] out = new byte[a.length - remove + insert.length];
        System.arraycopy(a, 0, out, 0, at);
        System.arraycopy(insert, 0, out, at, insert.length);
        System.arraycopy(a, at + remove, out, at + insert.length, a.length - at - remove);
        return out;
    }

    @Test
    public void changedFlagsFollowMovedAndInsertedBytes() {
        PieceTable t = of("abcdef");
        t.insert(2, "XY".getBytes(), false);        // abXYcdef
        boolean[] flags = new boolean[8];
        t.changedFlags(0, 8, flags);
        assertArrayEquals(new boolean[]{false, false, true, true, false, false, false, false}, flags);
        t.delete(3, 2, false);                       // abXdef
        t.changedFlags(0, 6, flags);
        assertArrayEquals(new boolean[]{false, false, true, false, false, false, false, false}, Arrays.copyOf(flags, 8));
    }
}
