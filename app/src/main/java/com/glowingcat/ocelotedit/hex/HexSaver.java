/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

/**
 * Writes the edited bytes to a file. The bytes go to a temporary file in the same folder first and
 * are moved over the target only when every byte is written, so a failure part way leaves the
 * target as it was.
 */
public final class HexSaver {

    private HexSaver() {}

    /**
     * Saves the table's content as {@code target}. If {@code target} is a symbolic link, the file it
     * points to is replaced and the link stays. Permissions of an existing file are kept. Afterwards the
     * table reads from the new file, has no edits and no undo history.
     *
     * @return the file that was written
     * @throws IOException if anything fails; the target is then unchanged and the table still holds its edits
     */
    public static File save(PieceTable table, File target) throws IOException {
        Path real = Files.exists(target.toPath()) ? target.toPath().toRealPath() : target.toPath().toAbsolutePath();
        Path dir = real.getParent();
        Path temp = Files.createTempFile(dir, "." + real.getFileName() + ".", ".ocelot-tmp");
        try {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(temp), 64 * 1024)) {
                table.writeTo(out);
            }
            try (FileChannel ch = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                ch.force(true);
            }
            keepPermissions(real, temp);
            moveOver(table, temp, real);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // The original error is the one to report
            }
            throw e;
        }
        File written = real.toFile();
        ByteSource old = table.original();
        table.reset(new FileByteSource(written));
        old.close();
        return written;
    }

    private static void keepPermissions(Path from, Path to) {
        if (!Files.exists(from)) return;
        try {
            Set<PosixFilePermission> perms = Files.getPosixFilePermissions(from);
            Files.setPosixFilePermissions(to, perms);
        } catch (UnsupportedOperationException | IOException e) {
            // Not a POSIX file system, or the permissions cannot be copied; the new file keeps its default
        }
    }

    private static void moveOver(PieceTable table, Path temp, Path real) throws IOException {
        try {
            move(temp, real);
        } catch (IOException first) {
            // Windows will not replace a file that is open; let go of ours and try again. If this
            // fails too the source reopens by itself the next time it is read.
            table.original().release();
            move(temp, real);
        }
    }

    private static void move(Path temp, Path real) throws IOException {
        try {
            Files.move(temp, real, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, real, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
