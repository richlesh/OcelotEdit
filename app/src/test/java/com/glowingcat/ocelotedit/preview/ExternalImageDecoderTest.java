/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.glowingcat.ocelotedit.FileKind;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

public class ExternalImageDecoderTest {

    @After
    public void reset() {
        ExternalImageDecoder.searchDirsOverride = null;
        ExternalImageDecoder.timeoutMs = ExternalImageDecoder.TIMEOUT_MS;
        ExternalImageDecoder.setConfiguredTool("");
    }

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = ExternalImageDecoderTest.class.getResourceAsStream("/images/" + name)) {
            if (in == null) throw new IOException("missing fixture " + name);
            return in.readAllBytes();
        }
    }

    /** A file that starts with an ftyp box naming these brands. */
    private static byte[] ftyp(String major, String... compatible) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int size = 16 + 4 * compatible.length;
        o.writeBytes(new byte[]{0, 0, 0, (byte) size});
        o.writeBytes("ftyp".getBytes(StandardCharsets.ISO_8859_1));
        o.writeBytes(major.getBytes(StandardCharsets.ISO_8859_1));
        o.writeBytes(new byte[4]);
        for (String c : compatible) o.writeBytes(c.getBytes(StandardCharsets.ISO_8859_1));
        o.writeBytes(new byte[32]);
        return o.toByteArray();
    }

    private static boolean tools(ExternalImageDecoder.Format f) {
        return !ExternalImageDecoder.findTools(f, "").isEmpty();
    }

    /** Runs the decoder; a machine whose converters cannot read the format skips the test. */
    private static ImageLoader.Loaded decode(String name, ExternalImageDecoder.Format f) throws IOException {
        Assume.assumeTrue("no converter for " + f, tools(f));
        try {
            return ImageLoader.load(fixture(name));
        } catch (IOException e) {
            Assume.assumeFalse("the converters here cannot read " + f + ": " + e.getMessage(),
                    e.getMessage().contains("could not be converted"));
            throw e;
        }
    }

    // ---------------------------------------------------------------- sniffing

    @Test
    public void sniffsTheFixtures() throws Exception {
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(fixture("sample.heic")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(fixture("sample-rotated.heic")));
        assertEquals(ExternalImageDecoder.Format.AVIF, ExternalImageDecoder.sniff(fixture("sample.avif")));
        assertEquals(ExternalImageDecoder.Format.JPEG2000, ExternalImageDecoder.sniff(fixture("sample.jp2")));
        assertEquals(ExternalImageDecoder.Format.JPEG2000, ExternalImageDecoder.sniff(fixture("sample.j2k")));
    }

    @Test
    public void sniffsBrands() {
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("heic")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("heix")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("hevc")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("mif1")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("msf1")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("heif")));
        assertEquals(ExternalImageDecoder.Format.HEIC, ExternalImageDecoder.sniff(ftyp("mif1", "miaf", "heic")));
        assertEquals(ExternalImageDecoder.Format.AVIF, ExternalImageDecoder.sniff(ftyp("avif", "mif1")));
        assertEquals(ExternalImageDecoder.Format.AVIF, ExternalImageDecoder.sniff(ftyp("avis")));
        assertEquals("avif listed as compatible only", ExternalImageDecoder.Format.AVIF,
                ExternalImageDecoder.sniff(ftyp("mif1", "avif")));
    }

    @Test
    public void doesNotSniffOtherFiles() {
        assertNull(ExternalImageDecoder.sniff(ftyp("isom", "mp41")));
        assertNull(ExternalImageDecoder.sniff(ftyp("qt  ")));
        assertNull(ExternalImageDecoder.sniff(new byte[0]));
        assertNull(ExternalImageDecoder.sniff(new byte[]{0, 0, 0, 0x0C, 'j', 'P'}));
        assertNull(ExternalImageDecoder.sniff("hello, this is text".getBytes(StandardCharsets.ISO_8859_1)));
        assertNull(ExternalImageDecoder.sniff(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0, 0, 0, 0, 0}));
        assertNull(ExternalImageDecoder.sniff(null));
    }

    @Test
    public void fileKindTreatsThemAsPictures() throws Exception {
        // By content, whatever the name
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("photo", fixture("sample.heic")));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("photo.dat", fixture("sample.jp2")));
        assertEquals(FileKind.RASTER_IMAGE, FileKind.detect("photo.dat", fixture("sample.j2k")));
        // By extension, for a file whose start cannot be told
        byte[] binary = new byte[64];
        for (String ext : List.of("heic", "heif", "avif", "jp2", "j2k", "jpf", "jpx", "j2c", "JPX")) {
            assertEquals(ext, FileKind.RASTER_IMAGE, FileKind.detect("x." + ext, binary));
        }
        assertEquals(FileKind.BINARY, FileKind.detect("x.bin", binary));
    }

    // ---------------------------------------------------------------- HEIF rotation

    @Test
    public void readsTheRotationOfTheRotatedFixture() throws Exception {
        assertTrue(Arrays.equals(new int[]{3, -1}, ExternalImageDecoder.transform(fixture("sample-rotated.heic"))));
        assertTrue(Arrays.equals(new int[]{0, -1}, ExternalImageDecoder.transform(fixture("sample.heic"))));
        assertTrue(Arrays.equals(new int[]{0, -1}, ExternalImageDecoder.transform(new byte[20])));
    }

    @Test
    public void turnsAndMirrorsPixels() {
        // 3 wide, 2 high:  1 2 3 / 4 5 6
        BufferedImage img = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        int n = 1;
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) img.setRGB(x, y, n++);
        assertEquals("quarter turn counter-clockwise: 3 6 / 2 5 / 1 4", "3 6;2 5;1 4", grid(ExternalImageDecoder.transformed(img, 1, -1)));
        assertEquals("half turn", "6 5 4;3 2 1", grid(ExternalImageDecoder.transformed(img, 2, -1)));
        assertEquals("quarter turn clockwise", "4 1;5 2;6 3", grid(ExternalImageDecoder.transformed(img, 3, -1)));
        assertEquals("mirror left to right", "3 2 1;6 5 4", grid(ExternalImageDecoder.transformed(img, 0, 0)));
        assertEquals("mirror top to bottom", "4 5 6;1 2 3", grid(ExternalImageDecoder.transformed(img, 0, 1)));
    }

    private static String grid(BufferedImage i) {
        StringBuilder s = new StringBuilder();
        for (int y = 0; y < i.getHeight(); y++) {
            if (y > 0) s.append(';');
            for (int x = 0; x < i.getWidth(); x++) {
                if (x > 0) s.append(' ');
                s.append(i.getRGB(x, y) & 0xFFFFFF);
            }
        }
        return s.toString();
    }

    // ---------------------------------------------------------------- no converter

    @Test
    public void aMissingConverterGivesTheInstallHint() throws Exception {
        ExternalImageDecoder.searchDirsOverride = List.of();
        try {
            ImageLoader.load(fixture("sample.heic"));
            fail("no converter, so no picture");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("HEIC images need") && e.getMessage().contains("libheif"));
        }
        try {
            ImageLoader.load(fixture("sample.jp2"));
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("JPEG 2000 images need") && e.getMessage().contains("OpenJPEG"));
        }
        try {
            ImageLoader.load(fixture("sample.avif"));
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith("AVIF images need"));
        }
    }

    @Test
    public void aWrongConfiguredPathIsSaidAndNothingElseTried() throws Exception {
        ExternalImageDecoder.setConfiguredTool("/no/such/converter");
        try {
            ImageLoader.load(fixture("sample.heic"));
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("set in Settings was not found"));
        }
    }

    // ---------------------------------------------------------------- stub converters

    private static Path stub(String name, String body) throws IOException {
        Path dir = Files.createTempDirectory("ocelot-stub");
        Path f = dir.resolve(name);
        Files.writeString(f, "#!/bin/sh\n" + body + "\n");
        assertTrue(f.toFile().setExecutable(true));
        f.toFile().deleteOnExit();
        dir.toFile().deleteOnExit();
        return f;
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    @Test
    public void runsTheConverterWithoutAShellAndDeletesTheTempFiles() throws Exception {
        Assume.assumeFalse(windows());
        Path png = Files.createTempFile("ocelot-stub", ".png");
        png.toFile().deleteOnExit();
        BufferedImage img = new BufferedImage(5, 3, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(img, "png", png.toFile());
        Path record = Files.createTempFile("ocelot-stub", ".txt");
        record.toFile().deleteOnExit();
        Path tool = stub("magick", "echo \"$1\" > '" + record + "'\necho \"$2\" >> '" + record + "'\ncp '" + png + "' \"$3\"");
        ExternalImageDecoder.setConfiguredTool(tool.toString());

        ImageLoader.Loaded l = ImageLoader.load(fixture("sample.heic"));
        assertEquals(5, l.width());
        assertEquals(3, l.height());
        assertEquals("HEIC", l.format());

        List<String> args = Files.readAllLines(record);
        assertTrue(args.get(0), args.get(0).endsWith("in.heic"));
        assertEquals("-auto-orient", args.get(1));
        assertFalse("the temporary file is deleted", new File(args.get(0)).exists());
        assertFalse("and its folder", new File(args.get(0)).getParentFile().exists());
    }

    @Test
    public void aSlowConverterIsKilled() throws Exception {
        Assume.assumeFalse(windows());
        Path pid = Files.createTempFile("ocelot-stub", ".pid");
        pid.toFile().deleteOnExit();
        Path tool = stub("magick", "echo $$ > '" + pid + "'\nexec sleep 60");
        ExternalImageDecoder.setConfiguredTool(tool.toString());
        ExternalImageDecoder.timeoutMs = 700;

        long start = System.nanoTime();
        try {
            ImageLoader.load(fixture("sample.heic"));
            fail("the converter never finishes");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("was stopped"));
        }
        assertTrue("returned promptly", (System.nanoTime() - start) / 1_000_000 < 15_000);
        long p = Long.parseLong(Files.readString(pid).strip());
        long deadline = System.currentTimeMillis() + 3000;
        while (ProcessHandle.of(p).map(ProcessHandle::isAlive).orElse(false) && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse("the converter process is gone", ProcessHandle.of(p).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    public void aFailingConverterReportsItsMessage() throws Exception {
        Assume.assumeFalse(windows());
        Path tool = stub("heif-convert", "echo 'Could not read file' >&2\nexit 3");
        ExternalImageDecoder.setConfiguredTool(tool.toString());
        try {
            ImageLoader.load(fixture("sample.heic"));
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("could not be converted")
                    && e.getMessage().contains("Could not read file"));
        }
    }

    // ---------------------------------------------------------------- real converters, when installed

    @Test
    public void decodesHeic() throws Exception {
        ImageLoader.Loaded l = decode("sample.heic", ExternalImageDecoder.Format.HEIC);
        assertEquals("HEIC", l.format());
        assertEquals(48, l.width());
        assertEquals(32, l.height());
        int left = l.image().getRGB(12, 20);
        int right = l.image().getRGB(40, 20);
        assertTrue("right half is blue", (right & 0xFF) > 200 && (right >> 16 & 0xFF) < 60);
        assertTrue("left half is red", (left >> 16 & 0xFF) > 200 && (left & 0xFF) < 60);
    }

    @Test
    public void decodesAvif() throws Exception {
        ImageLoader.Loaded l = decode("sample.avif", ExternalImageDecoder.Format.AVIF);
        assertEquals("AVIF", l.format());
        assertEquals(48, l.width());
    }

    @Test
    public void decodesJpeg2000() throws Exception {
        for (String name : List.of("sample.jp2", "sample.j2k")) {
            ImageLoader.Loaded l = decode(name, ExternalImageDecoder.Format.JPEG2000);
            assertEquals("JPEG 2000", l.format());
            assertEquals(name, 48, l.width());
            assertEquals(name, 32, l.height());
        }
    }

    @Test
    public void aRotatedHeicIsShownUprightWhicheverConverterRuns() throws Exception {
        // The file is 48 x 32 as stored and asks for a quarter turn clockwise: red on top, blue below, green top right
        Assume.assumeTrue(tools(ExternalImageDecoder.Format.HEIC));
        for (ExternalImageDecoder.Tool tool : ExternalImageDecoder.findTools(ExternalImageDecoder.Format.HEIC, "")) {
            ExternalImageDecoder.setConfiguredTool(tool.exe().getPath());
            ImageLoader.Loaded l;
            try {
                l = ImageLoader.load(fixture("sample-rotated.heic"));
            } catch (IOException e) {
                continue; // this converter cannot read HEIC here
            }
            String who = tool.exe().getName();
            assertEquals(who, 32, l.width());
            assertEquals(who, 48, l.height());
            int top = l.image().getRGB(4, 20);
            int bottom = l.image().getRGB(4, 40);
            int corner = l.image().getRGB(30, 2);
            assertTrue(who + " top is red", (top >> 16 & 0xFF) > 200 && (top & 0xFF) < 60);
            assertTrue(who + " bottom is blue", (bottom & 0xFF) > 200 && (bottom >> 16 & 0xFF) < 60);
            assertTrue(who + " corner is green", (corner >> 8 & 0xFF) > 200 && (corner >> 16 & 0xFF) < 60);
        }
    }
}
