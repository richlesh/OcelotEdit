/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Draws PostScript and EPS by running Ghostscript, which has to be installed on the computer. A PostScript
 * file is a program, so Ghostscript is started in its safe mode, which refuses to write or delete files, and
 * is stopped if it runs for too long.
 */
public final class Ghostscript {

    private Ghostscript() {}

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final int MAX_OUTPUT = 300 * 1024 * 1024;

    /** How long one page may take. */
    public static final long TIMEOUT_MS = 30_000;

    /**
     * The Ghostscript program to run. A path the user configured is used as it is (and nothing else is tried if
     * it is wrong); otherwise the usual places are searched, since an app started from the desktop does not see
     * the folders a terminal does.
     */
    public static Optional<File> find(String configured) {
        if (configured != null && !configured.isBlank()) {
            File f = new File(configured.strip());
            return f.isFile() && f.canExecute() ? Optional.of(f) : Optional.empty();
        }
        List<String> names = WINDOWS ? List.of("gswin64c.exe", "gswin32c.exe", "gs.exe") : List.of("gs");
        List<File> dirs = new ArrayList<>();
        String path = System.getenv("PATH");
        if (path != null) for (String d : path.split(File.pathSeparator)) if (!d.isBlank()) dirs.add(new File(d));
        if (WINDOWS) {
            for (String env : new String[]{"ProgramFiles", "ProgramFiles(x86)", "ProgramW6432"}) {
                String base = System.getenv(env);
                if (base == null) continue;
                File[] versions = new File(base, "gs").listFiles(File::isDirectory);
                if (versions == null) continue;
                Arrays.sort(versions, (a, b) -> b.getName().compareTo(a.getName())); // the newest first
                for (File v : versions) dirs.add(new File(v, "bin"));
            }
        } else {
            for (String d : new String[]{"/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin", "/usr/bin", "/snap/bin"}) dirs.add(new File(d));
        }
        for (File dir : dirs) {
            for (String name : names) {
                File f = new File(dir, name);
                if (f.isFile() && f.canExecute()) return Optional.of(f);
            }
        }
        return Optional.empty();
    }

    /** What to tell a user whose computer has no Ghostscript. */
    public static String installHint() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String how = os.contains("mac") ? "Install it with Homebrew: brew install ghostscript"
                : WINDOWS ? "Download it from ghostscript.com and install it"
                : "Install it with your package manager, for example: sudo apt install ghostscript";
        return "Ghostscript is needed to show PostScript. " + how
                + ". If it is installed somewhere unusual, set its location in Settings.";
    }

    private static final Pattern PAGES = Pattern.compile("^%%Pages:\\s*(\\d+)\\s*$", Pattern.MULTILINE);
    private static final Pattern EPS = Pattern.compile("^%!PS-Adobe-[0-9.]+\\s+EPSF", Pattern.CASE_INSENSITIVE);

    /** The page count from the file's {@code %%Pages:} comment, or -1 if it has none. Only the start is searched. */
    public static int dscPageCount(byte[] data) {
        String head = new String(data, 0, Math.min(data.length, 64 * 1024), StandardCharsets.ISO_8859_1);
        Matcher m = PAGES.matcher(head);
        if (!m.find()) return -1;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** True for an Encapsulated PostScript file, which is one picture that is drawn cropped to its bounding box. */
    public static boolean isEps(byte[] data) {
        String first = new String(data, 0, Math.min(data.length, 200), StandardCharsets.ISO_8859_1);
        return EPS.matcher(first).find();
    }

    private static void deleteScratch(java.nio.file.Path dir) {
        try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException | RuntimeException e) {
            // A leftover empty folder in the temporary directory does no harm
        }
    }

    /**
     * Draws one page.
     *
     * @param page      the page, counting from 1
     * @param dpi       dots per inch
     * @param cancelled polled while waiting; when true the program is stopped
     * @return the page, or null if the file has no such page
     * @throws IOException if Ghostscript cannot be run, reports an error, takes too long or is cancelled
     */
    public static BufferedImage render(File gs, byte[] data, int page, double dpi, boolean eps, long timeoutMs,
                                       BooleanSupplier cancelled) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(gs.getAbsolutePath(), "-dSAFER", "-dBATCH", "-dNOPAUSE", "-dQUIET",
                "-sDEVICE=png16m", String.format(Locale.ROOT, "-r%.1f", Math.max(10, Math.min(dpi, 600))),
                "-dTextAlphaBits=4", "-dGraphicsAlphaBits=4", "-dFirstPage=" + page, "-dLastPage=" + page));
        if (eps) cmd.add("-dEPSCrop");
        // Messages go to stderr so that stdout is nothing but the picture
        cmd.addAll(List.of("-sstdout=%stderr", "-sOutputFile=-", "-"));

        // Safe mode still lets Ghostscript write in its temporary folder, so that folder is a private, empty one
        java.nio.file.Path scratch = java.nio.file.Files.createTempDirectory("ocelot-gs");
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(false);
        for (String name : new String[]{"TMPDIR", "TMP", "TEMP", "GS_TMPDIR"}) pb.environment().put(name, scratch.toString());
        Process p;
        try {
            p = pb.start();
        } catch (IOException | RuntimeException e) {
            deleteScratch(scratch);
            throw e;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Thread feeder = pump(() -> {
            try (OutputStream in = p.getOutputStream()) {
                in.write(data);
            } catch (IOException e) {
                // Ghostscript stopped reading, for example after an error; its exit says why
            }
        }, "gs-stdin");
        Thread errors = pump(() -> copy(p.getErrorStream(), err, 64 * 1024), "gs-stderr");
        Thread output = pump(() -> copy(p.getInputStream(), out, MAX_OUTPUT), "gs-stdout");
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        try {
            while (!p.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean()) throw new IOException("Cancelled");
                if (System.nanoTime() > deadline) {
                    throw new IOException("Ghostscript took more than " + timeoutMs / 1000 + " seconds and was stopped");
                }
            }
            output.join(5000);
            errors.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Cancelled");
        } finally {
            if (p.isAlive()) p.destroyForcibly();
            feeder.interrupt();
            deleteScratch(scratch);
        }
        byte[] png = out.toByteArray();
        String message = firstLine(err.toString(StandardCharsets.ISO_8859_1));
        if (png.length == 0) {
            if (p.exitValue() != 0 || !message.isEmpty() && !message.toLowerCase(Locale.ROOT).contains("page")) {
                throw new IOException("Ghostscript could not draw the file" + (message.isEmpty() ? "" : ": " + message));
            }
            return null;
        }
        return ImageLoader.load(png).image();
    }

    private static Thread pump(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void copy(InputStream in, ByteArrayOutputStream out, int limit) {
        byte[] buf = new byte[64 * 1024];
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n <= limit) out.write(buf, 0, n);
            }
        } catch (IOException e) {
            // The process ended
        }
    }

    private static String firstLine(String s) {
        for (String line : s.split("\\R")) if (!line.isBlank()) return line.strip();
        return "";
    }
}
