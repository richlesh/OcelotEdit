/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Shows HEIC, HEIF, AVIF and JPEG 2000 pictures, which Java cannot decode, by running a converter that is
 * installed on the computer: {@code sips} (macOS), ImageMagick, {@code heif-convert} or {@code opj_decompress}.
 * Nothing is bundled. The bytes are written to a private temporary folder, converted to PNG, read back and
 * deleted; nothing is kept on disk. The converter is started without a shell and is stopped if it takes too long.
 */
public final class ExternalImageDecoder {

    private ExternalImageDecoder() {}

    /** The formats that are handed to a converter. */
    public enum Format {
        HEIC("HEIC"), AVIF("AVIF"), JPEG2000("JPEG 2000");

        private final String label;

        Format(String label) { this.label = label; }

        public String label() { return label; }
    }

    private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    private static final boolean WINDOWS = OS.contains("win");
    private static final boolean MAC = OS.contains("mac");
    private static final long MAX_PNG = 1L << 30;

    /** How long one conversion may take. */
    public static final long TIMEOUT_MS = 30_000;

    // Test hooks: package-private so that a test can say where converters are, and how long to wait for one
    static volatile List<File> searchDirsOverride;
    static volatile long timeoutMs = TIMEOUT_MS;

    private static volatile String configured = "";

    /** The converter the user chose in Settings, or blank to look for one. Set before a picture is loaded. */
    public static void setConfiguredTool(String path) {
        configured = path == null ? "" : path.strip();
    }

    // ================================================================ recognising the formats

    /** The format named by the first bytes of {@code data}, or null if it is none of the externally decoded ones. */
    public static Format sniff(byte[] data) {
        if (data == null) return null;
        if (isJp2(data) || isCodestream(data)) return Format.JPEG2000;
        if (data.length < 16 || data[4] != 'f' || data[5] != 't' || data[6] != 'y' || data[7] != 'p') return null;
        List<String> brands = brands(data);
        String major = brands.get(0);
        if (major.equals("avif") || major.equals("avis")) return Format.AVIF;
        boolean avif = false;
        boolean heicFamily = false;
        boolean generic = false;
        for (String b : brands) {
            switch (b) {
                case "avif", "avis" -> avif = true;
                case "heic", "heix", "hevc", "hevx", "heim", "heis" -> heicFamily = true;
                case "mif1", "msf1", "heif" -> generic = true;
                default -> { }
            }
        }
        if (heicFamily) return Format.HEIC;
        if (avif) return Format.AVIF;
        return generic ? Format.HEIC : null;
    }

    private static boolean isJp2(byte[] d) {
        byte[] sig = {0, 0, 0, 0x0C, 'j', 'P', ' ', ' ', 0x0D, 0x0A, (byte) 0x87, 0x0A};
        return d.length >= sig.length && Arrays.equals(Arrays.copyOf(d, sig.length), sig);
    }

    private static boolean isCodestream(byte[] d) {
        return d.length >= 4 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0x4F && (d[2] & 0xFF) == 0xFF && (d[3] & 0xFF) == 0x51;
    }

    /** The major brand, then the compatible brands, of the {@code ftyp} box. */
    private static List<String> brands(byte[] d) {
        long size = ByteBuffer.wrap(d, 0, 4).getInt() & 0xFFFFFFFFL;
        int end = (int) Math.min(d.length, size < 16 ? 16 : size);
        List<String> out = new ArrayList<>();
        out.add(new String(d, 8, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
        for (int i = 16; i + 4 <= end; i += 4) out.add(new String(d, i, 4, java.nio.charset.StandardCharsets.ISO_8859_1));
        return out;
    }

    // ================================================================ finding converters

    /** A converter program and how to call it. */
    record Tool(String kind, File exe) {
        boolean handles(Format f) {
            return switch (kind) {
                case "sips" -> true;
                case "heif-convert" -> f != Format.JPEG2000;
                case "opj_decompress" -> f == Format.JPEG2000;
                default -> true; // ImageMagick; whether it has the delegate shows when it runs
            };
        }

        /** True if the converter turns the picture upright by itself. sips does not apply the file's rotation. */
        boolean orients() { return !kind.equals("sips"); }
    }

    /** The converters to try for {@code f}, best first. A configured one is the only one. */
    static List<Tool> findTools(Format f, String configuredPath) {
        List<Tool> tools = new ArrayList<>();
        if (configuredPath != null && !configuredPath.isBlank()) {
            File file = new File(configuredPath.strip());
            if (file.isFile() && file.canExecute()) tools.add(new Tool(kindOf(file.getName()), file));
            return tools;
        }
        List<File> dirs = searchDirs();
        for (String kind : new String[]{"sips", "magick", "convert", "heif-convert", "opj_decompress"}) {
            if (kind.equals("sips") && !MAC) continue;
            if (kind.equals("convert") && WINDOWS) continue; // convert.exe there is a disk tool
            Tool tool = null;
            for (File dir : dirs) {
                File exe = new File(dir, WINDOWS ? kind + ".exe" : kind);
                if (exe.isFile() && exe.canExecute()) {
                    tool = new Tool(kind, exe);
                    break;
                }
            }
            if (tool != null && tool.handles(f)) tools.add(tool);
        }
        return tools;
    }

    private static String kindOf(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        if (n.endsWith(".exe")) n = n.substring(0, n.length() - 4);
        return switch (n) {
            case "sips", "convert", "heif-convert", "opj_decompress" -> n;
            case "heif-dec" -> "heif-convert";
            default -> "magick"; // anything else is called the way ImageMagick is
        };
    }

    private static List<File> searchDirs() {
        List<File> override = searchDirsOverride;
        if (override != null) return override;
        List<File> dirs = new ArrayList<>();
        String path = System.getenv("PATH");
        if (path != null) for (String d : path.split(File.pathSeparator)) if (!d.isBlank()) dirs.add(new File(d));
        if (WINDOWS) {
            for (String env : new String[]{"ProgramFiles", "ProgramFiles(x86)", "ProgramW6432"}) {
                String base = System.getenv(env);
                if (base == null) continue;
                File[] versions = new File(base).listFiles(f -> f.isDirectory() && f.getName().startsWith("ImageMagick"));
                if (versions == null) continue;
                Arrays.sort(versions, (a, b) -> b.getName().compareTo(a.getName())); // the newest first
                dirs.addAll(Arrays.asList(versions));
            }
        } else {
            for (String d : new String[]{"/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin", "/usr/bin", "/snap/bin"}) dirs.add(new File(d));
        }
        return dirs;
    }

    // ================================================================ messages

    /** What to tell a user whose computer has no converter for {@code f}. */
    public static String installHint(Format f) {
        String settings = " If a converter is installed somewhere unusual, set its location in Settings.";
        if (f == Format.JPEG2000) {
            String how = MAC ? "sips (built in), ImageMagick or OpenJPEG (brew install openjpeg)"
                    : WINDOWS ? "ImageMagick (imagemagick.org) or OpenJPEG (openjpeg.org)"
                    : "ImageMagick or OpenJPEG (apt install libopenjp2-tools)";
            return "JPEG 2000 images need " + how + "." + settings
                    + (WINDOWS ? " The Microsoft Store's image extensions are not used." : "");
        }
        String how = MAC ? "sips (built in), ImageMagick or libheif (brew install libheif)"
                : WINDOWS ? "ImageMagick (imagemagick.org) or libheif (heif-convert)"
                : "ImageMagick or libheif (apt install libheif-examples)";
        return f.label() + " images need " + how + "." + settings
                + (WINDOWS ? " The \"HEIF Image Extensions\" from the Microsoft Store are not used." : "");
    }

    // ================================================================ converting

    /**
     * Converts {@code data} with the first converter that works, then decodes the result with
     * {@link ImageLoader} so its size limits apply.
     *
     * @throws IOException if there is no converter, or none could convert the file, or it took too long
     */
    static ImageLoader.Loaded load(byte[] data, Format format, long decodePixels, long refusePixels) throws IOException {
        List<Tool> tools = findTools(format, configured);
        if (tools.isEmpty()) {
            if (!configured.isBlank()) {
                throw new IOException("The image converter set in Settings was not found: " + configured);
            }
            throw new IOException(installHint(format));
        }
        Path dir = Files.createTempDirectory("ocelot-img"); // owner-only on POSIX
        try {
            String ext = format == Format.HEIC ? "heic" : format == Format.AVIF ? "avif" : isCodestream(data) ? "j2k" : "jp2";
            Path in = dir.resolve("in." + ext);
            Files.write(in, data);
            List<String> failures = new ArrayList<>();
            for (Tool tool : tools) {
                Path out = dir.resolve("out-" + tool.kind() + ".png");
                try {
                    byte[] png = run(tool, in, out, dir);
                    ImageLoader.Loaded l = ImageLoader.load(png, decodePixels, refusePixels);
                    if (!tool.orients() && format != Format.JPEG2000) l = orient(l, data);
                    return new ImageLoader.Loaded(l.image(), format.label(), l.width(), l.height(), l.reducedBy(), 0);
                } catch (TimedOut e) {
                    throw new IOException(format.label() + " conversion with " + tool.exe().getName() + " took more than "
                            + timeoutMs / 1000 + " seconds and was stopped");
                } catch (IOException e) {
                    if (isSizeRefusal(e)) throw e;
                    failures.add(tool.exe().getName() + ": " + (e.getMessage() == null ? "failed" : e.getMessage()));
                }
            }
            throw new IOException("The " + format.label() + " image could not be converted (" + String.join("; ", failures) + "). "
                    + installHint(format));
        } finally {
            deleteTree(dir);
        }
    }

    private static boolean isSizeRefusal(IOException e) {
        return e.getMessage() != null && (e.getMessage().contains("too large to open") || e.getMessage().startsWith("Not enough memory"));
    }

    private static final class TimedOut extends IOException { }

    private static List<String> command(Tool tool, Path in, Path out) {
        String exe = tool.exe().getAbsolutePath();
        return switch (tool.kind()) {
            case "sips" -> List.of(exe, "-s", "format", "png", in.toString(), "--out", out.toString());
            case "heif-convert" -> List.of(exe, in.toString(), out.toString());
            case "opj_decompress" -> List.of(exe, "-i", in.toString(), "-o", out.toString());
            default -> List.of(exe, in.toString(), "-auto-orient", out.toString());
        };
    }

    private static byte[] run(Tool tool, Path in, Path out, Path dir) throws IOException {
        Path log = dir.resolve("log-" + tool.kind() + ".txt");
        ProcessBuilder pb = new ProcessBuilder(command(tool, in, out));
        pb.directory(dir.toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(log.toFile());
        Process p = pb.start();
        try {
            p.getOutputStream().close();
            if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) throw new TimedOut();
            if (p.exitValue() != 0) throw new IOException(firstLine(log, "exit code " + p.exitValue()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Cancelled");
        } finally {
            if (p.isAlive()) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
            }
        }
        Path result = out;
        if (!Files.isRegularFile(result)) {
            // heif-convert numbers its files when the picture holds several images: out-1.png
            String stem = out.getFileName().toString().replaceFirst("\\.png$", "");
            try (Stream<Path> files = Files.list(dir)) {
                result = files.filter(f -> f.getFileName().toString().startsWith(stem) && f.getFileName().toString().endsWith(".png"))
                        .sorted().findFirst().orElseThrow(() -> new IOException(firstLine(log, "it wrote no picture")));
            }
        }
        if (Files.size(result) > MAX_PNG) throw new IOException("the converted picture is too big");
        return Files.readAllBytes(result);
    }

    private static String firstLine(Path log, String fallback) {
        try {
            for (String line : Files.readAllLines(log, java.nio.charset.StandardCharsets.ISO_8859_1)) {
                if (!line.isBlank()) return line.strip();
            }
        } catch (IOException | RuntimeException e) {
            // no message to be had
        }
        return fallback;
    }

    private static void deleteTree(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException | RuntimeException e) {
            // an empty leftover folder in the temporary directory does no harm
        }
    }

    // ================================================================ rotation for converters that do not apply it

    /** Turns the picture upright using the rotation and mirroring the HEIF file asks for. */
    private static ImageLoader.Loaded orient(ImageLoader.Loaded l, byte[] file) {
        int[] t = transform(file);
        if (t[0] == 0 && t[1] < 0) return l;
        BufferedImage img = transformed(l.image(), t[0], t[1]);
        boolean swap = t[0] % 2 != 0;
        return new ImageLoader.Loaded(img, l.format(), swap ? l.height() : l.width(), swap ? l.width() : l.height(), l.reducedBy(), l.frames());
    }

    /** Mirrors (axis 0: left to right, 1: top to bottom; -1 none) first, then turns {@code quarters} times counter-clockwise. */
    static BufferedImage transformed(BufferedImage src, int quarters, int mirror) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] px = src.getRGB(0, 0, w, h, null, 0, w);
        boolean swap = quarters % 2 != 0;
        int nw = swap ? h : w;
        int nh = swap ? w : h;
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int sx = x;
                int sy = y;
                if (mirror == 0) sx = w - 1 - x;
                else if (mirror == 1) sy = h - 1 - y;
                int dx;
                int dy;
                switch (quarters) {
                    case 1 -> { dx = sy; dy = w - 1 - sx; }
                    case 2 -> { dx = w - 1 - sx; dy = h - 1 - sy; }
                    case 3 -> { dx = h - 1 - sy; dy = sx; }
                    default -> { dx = sx; dy = sy; }
                }
                out[dy * nw + dx] = px[y * w + x];
            }
        }
        BufferedImage dst = new BufferedImage(nw, nh, src.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        dst.setRGB(0, 0, nw, nh, out, 0, nw);
        return dst;
    }

    /**
     * The transformations (the {@code irot} and {@code imir} properties) of the primary picture of a HEIF file, as
     * {quarter turns counter-clockwise, mirror axis or -1}. They are applied in the order the file lists them; a
     * mirror followed by a turn is the only combination kept apart, and one that cannot be read means none.
     */
    static int[] transform(byte[] d) {
        int[] none = {0, -1};
        try {
            int[] meta = box(d, 0, d.length, "meta");
            if (meta == null) return none;
            int body = meta[0] + 4; // meta has a version and flags
            int primary = -1;
            int[] pitm = box(d, body, meta[1], "pitm");
            if (pitm != null) {
                ByteBuffer b = ByteBuffer.wrap(d);
                primary = d[pitm[0]] == 0 ? b.getShort(pitm[0] + 4) & 0xFFFF : b.getInt(pitm[0] + 4);
            }
            int[] iprp = box(d, body, meta[1], "iprp");
            if (iprp == null) return none;
            int[] ipco = box(d, iprp[0], iprp[1], "ipco");
            int[] ipma = box(d, iprp[0], iprp[1], "ipma");
            if (ipco == null || ipma == null) return none;
            // The properties, numbered from 1
            List<int[]> props = new ArrayList<>(); // {type code, payload start}
            for (int pos = ipco[0]; pos + 8 <= ipco[1]; ) {
                long size = ByteBuffer.wrap(d, pos, 4).getInt() & 0xFFFFFFFFL;
                if (size < 8 || pos + size > ipco[1]) break;
                props.add(new int[]{ByteBuffer.wrap(d, pos + 4, 4).getInt(), pos + 8});
                pos += (int) size;
            }
            ByteBuffer b = ByteBuffer.wrap(d);
            int version = d[ipma[0]];
            boolean wide = (d[ipma[0] + 3] & 1) != 0;
            int pos = ipma[0] + 4;
            long entries = b.getInt(pos) & 0xFFFFFFFFL;
            pos += 4;
            for (long e = 0; e < entries && pos < ipma[1]; e++) {
                int id;
                if (version == 0) {
                    id = b.getShort(pos) & 0xFFFF;
                    pos += 2;
                } else {
                    id = b.getInt(pos);
                    pos += 4;
                }
                int count = d[pos++] & 0xFF;
                int quarters = 0;
                int mirror = -1;
                for (int i = 0; i < count; i++) {
                    int index;
                    if (wide) {
                        index = b.getShort(pos) & 0x7FFF;
                        pos += 2;
                    } else {
                        index = d[pos++] & 0x7F;
                    }
                    if (id != primary || index < 1 || index > props.size()) continue;
                    int[] p = props.get(index - 1);
                    if (p[0] == 0x69726F74) { // irot
                        quarters = (quarters + (d[p[1]] & 3)) % 4;
                    } else if (p[0] == 0x696D6972) { // imir
                        mirror = d[p[1]] & 1;
                    }
                }
                if (id == primary) return new int[]{quarters, mirror};
            }
        } catch (RuntimeException e) {
            // A file that cannot be read this far is shown as the converter drew it
        }
        return none;
    }

    /** The payload start and end of the first box named {@code type} in {@code d[from, to)}, or null. */
    private static int[] box(byte[] d, int from, int to, String type) {
        byte[] name = type.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        int pos = from;
        while (pos + 8 <= to) {
            long size = ByteBuffer.wrap(d, pos, 4).getInt() & 0xFFFFFFFFL;
            int header = 8;
            if (size == 1) {
                size = ByteBuffer.wrap(d, pos + 8, 8).getLong();
                header = 16;
            } else if (size == 0) {
                size = to - pos;
            }
            if (size < header || pos + size > to) return null;
            if (d[pos + 4] == name[0] && d[pos + 5] == name[1] && d[pos + 6] == name[2] && d[pos + 7] == name[3]) {
                return new int[]{pos + header, (int) (pos + size)};
            }
            pos += (int) size;
        }
        return null;
    }
}
