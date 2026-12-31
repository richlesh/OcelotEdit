/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The bytes being edited: an unchanged original (usually a file, never loaded) plus a list of
 * edits. The content is a sequence of pieces, each a run of bytes taken from the original or from
 * a buffer holding everything that was typed or pasted. Inserting, deleting and overwriting only
 * rearrange pieces, so they cost the same on a file of 5 gigabytes as on one of 5 bytes. Every
 * edit can be undone.
 *
 * <p>Not thread safe: use it from one thread, normally the event dispatch thread.
 */
public final class PieceTable {

    /** A run of bytes from the original or the add buffer. */
    private record Piece(boolean add, long start, long length) {
        long end() { return start + length; }
    }

    /** One change to the piece list: the pieces from index {@code index} that were replaced, and what replaced them. */
    private record Change(int index, List<Piece> before, List<Piece> after, long offset) { }

    /** One undo step: usually one change, several when typing was joined. */
    private static final class Step {
        final List<Change> changes = new ArrayList<>();
    }

    private ByteSource original;
    private byte[] add = new byte[256];
    private int addLength;
    private final ArrayList<Piece> pieces = new ArrayList<>();
    private long length;

    private final ArrayList<Step> undoSteps = new ArrayList<>();
    private final ArrayList<Step> redoSteps = new ArrayList<>();
    /** The undo step that was on top when the content was last saved; null means the original itself. */
    private Step savedStep;
    private boolean joinBlocked;

    public PieceTable(ByteSource original) {
        reset(original);
    }

    /** Starts over with new original bytes: no edits, no history. Used after a save. */
    public void reset(ByteSource newOriginal) {
        this.original = newOriginal;
        this.add = new byte[256];
        this.addLength = 0;
        pieces.clear();
        if (newOriginal.length() > 0) pieces.add(new Piece(false, 0, newOriginal.length()));
        length = newOriginal.length();
        undoSteps.clear();
        redoSteps.clear();
        savedStep = null;
        joinBlocked = true;
    }

    public ByteSource original() { return original; }

    public long length() { return length; }

    // ---------------------------------------------------------------- reading

    /** Copies bytes into {@code dst}. Returns how many were copied; fewer than {@code len} only at the end. */
    public int read(long offset, byte[] dst, int dstOffset, int len) {
        if (offset < 0 || offset >= length || len <= 0) return 0;
        int want = (int) Math.min(len, length - offset);
        int done = 0;
        long pos = 0;
        for (Piece p : pieces) {
            long pEnd = pos + p.length();
            if (pEnd > offset + done) {
                long inPiece = offset + done - pos;
                int n = (int) Math.min(want - done, p.length() - inPiece);
                copyFrom(p, inPiece, dst, dstOffset + done, n);
                done += n;
                if (done == want) break;
            }
            pos = pEnd;
        }
        return done;
    }

    private void copyFrom(Piece p, long inPiece, byte[] dst, int dstOffset, int n) {
        if (p.add()) {
            System.arraycopy(add, (int) (p.start() + inPiece), dst, dstOffset, n);
        } else {
            int got = original.read(p.start() + inPiece, dst, dstOffset, n);
            if (got < n) Arrays.fill(dst, dstOffset + got, dstOffset + n, (byte) 0); // original got shorter
        }
    }

    /** The byte at {@code offset}, or -1 beyond the end. */
    public int get(long offset) {
        byte[] one = new byte[1];
        return read(offset, one, 0, 1) == 1 ? one[0] & 0xFF : -1;
    }

    /**
     * Marks which of {@code len} bytes starting at {@code offset} were typed or pasted rather than
     * taken from the original, for showing changes.
     */
    public void changedFlags(long offset, int len, boolean[] flags) {
        Arrays.fill(flags, 0, len, false);
        if (offset >= length) return;
        long pos = 0;
        for (Piece p : pieces) {
            long pEnd = pos + p.length();
            if (pEnd > offset && pos < offset + len) {
                if (p.add()) {
                    long from = Math.max(pos, offset);
                    long to = Math.min(pEnd, offset + len);
                    for (long i = from; i < to; i++) flags[(int) (i - offset)] = true;
                }
            }
            if (pos >= offset + len) break;
            pos = pEnd;
        }
    }

    /** Writes every byte, in order. */
    public void writeTo(OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long pos = 0;
        while (pos < length) {
            int n = read(pos, buf, 0, buf.length);
            if (n <= 0) throw new IOException("The file ended early at byte " + pos);
            out.write(buf, 0, n);
            pos += n;
        }
    }

    // ---------------------------------------------------------------- editing

    /** Inserts bytes so the first one lands at {@code offset}. */
    public void insert(long offset, byte[] data, boolean join) {
        checkRange(offset, 0);
        if (data.length == 0) return;
        edit(offset, 0, data, join);
    }

    /** Removes {@code len} bytes starting at {@code offset}. */
    public void delete(long offset, long len, boolean join) {
        checkRange(offset, len);
        if (len == 0) return;
        edit(offset, len, null, join);
    }

    /** Replaces the bytes at {@code offset} with the same number of new ones. The bytes must exist. */
    public void overwrite(long offset, byte[] data, boolean join) {
        checkRange(offset, data.length);
        if (data.length == 0) return;
        edit(offset, data.length, data, join);
    }

    /** Replaces {@code deleteLen} bytes at {@code offset} with {@code data}, which may differ in length. */
    public void replace(long offset, long deleteLen, byte[] data, boolean join) {
        checkRange(offset, deleteLen);
        if (deleteLen == 0 && data.length == 0) return;
        edit(offset, deleteLen, data.length == 0 ? null : data, join);
    }

    private void checkRange(long offset, long len) {
        if (offset < 0 || len < 0 || offset + len > length) {
            throw new IndexOutOfBoundsException("offset " + offset + ", length " + len + " in " + length + " bytes");
        }
    }

    private void edit(long offset, long deleteLen, byte[] insert, boolean join) {
        Piece inserted = null;
        int addStart = addLength;
        if (insert != null) {
            if ((long) addLength + insert.length > Integer.MAX_VALUE - 16) {
                throw new IllegalStateException("Too much new data in one session; save and continue");
            }
            ensureAdd(addLength + insert.length);
            System.arraycopy(insert, 0, add, addLength, insert.length);
            addLength += insert.length;
            inserted = new Piece(true, addStart, insert.length);
        }
        long endOffset = offset + deleteLen;

        // The pieces that change, plus one neighbour on each side so that pieces that now join up can merge
        int startIdx = indexAt(offset);
        int endIdx = deleteLen > 0 ? indexAt(endOffset - 1) : startIdx;
        int lo = Math.max(0, startIdx - 1);
        int hi = Math.min(pieces.size(), endIdx + 2);
        long windowStart = 0;
        for (int i = 0; i < lo; i++) windowStart += pieces.get(i).length();

        List<Piece> before = new ArrayList<>(pieces.subList(lo, hi));
        List<Piece> out = new ArrayList<>();
        long local = offset - windowStart;
        long localEnd = endOffset - windowStart;
        long pos = 0;
        boolean placed = false;
        for (Piece p : before) {
            long ps = pos;
            long pe = pos + p.length();
            pos = pe;
            if (ps < local) emit(out, p, 0, Math.min(pe, local) - ps);
            if (!placed && pe >= local) {
                if (inserted != null) out.add(inserted);
                placed = true;
            }
            if (pe > localEnd) {
                long from = Math.max(ps, localEnd) - ps;
                emit(out, p, from, p.length() - from);
            }
        }
        if (!placed && inserted != null) out.add(inserted);
        List<Piece> after = merge(out);

        Change change = new Change(lo, before, after, offset);
        apply(change.index(), change.before(), change.after());
        record(change, join);
    }

    private static void emit(List<Piece> out, Piece p, long from, long len) {
        if (len > 0) out.add(new Piece(p.add(), p.start() + from, len));
    }

    /** Joins neighbours that are one run in the same buffer. */
    private static List<Piece> merge(List<Piece> in) {
        List<Piece> out = new ArrayList<>(in.size());
        for (Piece p : in) {
            if (p.length() == 0) continue;
            int last = out.size() - 1;
            if (last >= 0 && out.get(last).add() == p.add() && out.get(last).end() == p.start()) {
                out.set(last, new Piece(p.add(), out.get(last).start(), out.get(last).length() + p.length()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private void apply(int index, List<Piece> remove, List<Piece> insert) {
        long delta = 0;
        for (Piece p : insert) delta += p.length();
        for (Piece p : remove) delta -= p.length();
        pieces.subList(index, index + remove.size()).clear();
        pieces.addAll(index, insert);
        length += delta;
    }

    /** Index of the piece that holds {@code offset}; the piece count if the offset is at or past the end. */
    private int indexAt(long offset) {
        long pos = 0;
        for (int i = 0; i < pieces.size(); i++) {
            pos += pieces.get(i).length();
            if (offset < pos) return i;
        }
        return pieces.size();
    }

    private void ensureAdd(int needed) {
        if (needed > add.length) add = Arrays.copyOf(add, (int) Math.min(Integer.MAX_VALUE - 8L, Math.max(needed, add.length * 2L)));
    }

    private void record(Change change, boolean join) {
        redoSteps.clear();
        if (join && !joinBlocked && !undoSteps.isEmpty()) {
            undoSteps.get(undoSteps.size() - 1).changes.add(change);
        } else {
            Step s = new Step();
            s.changes.add(change);
            undoSteps.add(s);
        }
        joinBlocked = false;
    }

    /** The next edit starts a new undo step even if it asks to join the last one. */
    public void breakJoin() {
        joinBlocked = true;
    }

    // ---------------------------------------------------------------- undo and redo

    public boolean canUndo() { return !undoSteps.isEmpty(); }
    public boolean canRedo() { return !redoSteps.isEmpty(); }

    /** Undoes the last step. Returns the offset where it started, or -1 if there was nothing to undo. */
    public long undo() {
        if (undoSteps.isEmpty()) return -1;
        Step step = undoSteps.remove(undoSteps.size() - 1);
        long at = step.changes.get(0).offset();
        for (int i = step.changes.size() - 1; i >= 0; i--) {
            Change c = step.changes.get(i);
            apply(c.index(), c.after(), c.before());
        }
        redoSteps.add(step);
        joinBlocked = true;
        return at;
    }

    /** Redoes the last undone step. Returns the offset where it started, or -1 if there was nothing to redo. */
    public long redo() {
        if (redoSteps.isEmpty()) return -1;
        Step step = redoSteps.remove(redoSteps.size() - 1);
        long at = step.changes.get(0).offset();
        for (Change c : step.changes) apply(c.index(), c.before(), c.after());
        undoSteps.add(step);
        joinBlocked = true;
        return at;
    }

    // ---------------------------------------------------------------- saved state

    /** True if the content differs from what was last saved (or from the original, if never saved). */
    public boolean isDirty() {
        Step top = undoSteps.isEmpty() ? null : undoSteps.get(undoSteps.size() - 1);
        return top != savedStep;
    }

    /** Remembers the current content as saved. */
    public void markSaved() {
        savedStep = undoSteps.isEmpty() ? null : undoSteps.get(undoSteps.size() - 1);
        joinBlocked = true;
    }

    /** Number of pieces; grows with the number of separate edits. */
    int pieceCount() { return pieces.size(); }
}
