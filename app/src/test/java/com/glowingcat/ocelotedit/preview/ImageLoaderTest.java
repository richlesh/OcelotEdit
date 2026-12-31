/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.Test;

public class ImageLoaderTest {

    /** A picture with a red left half and a blue right half, and a green dot, so a decode can be told from a blank one. */
    private static BufferedImage picture(int w, int h, boolean alpha) {
        BufferedImage img = new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(220, 20, 20));
        g.fillRect(0, 0, w / 2, h);
        g.setColor(new Color(20, 20, 220));
        g.fillRect(w / 2, 0, w - w / 2, h);
        g.dispose();
        return img;
    }

    private static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue("no writer for " + format, ImageIO.write(img, format, out));
        return out.toByteArray();
    }

    private static void assertLeftRedRightBlue(BufferedImage img, int tolerance) {
        Color left = new Color(img.getRGB(img.getWidth() / 4, img.getHeight() / 2));
        Color right = new Color(img.getRGB(img.getWidth() * 3 / 4, img.getHeight() / 2));
        assertTrue("left " + left, left.getRed() > 200 - tolerance && left.getBlue() < 40 + tolerance);
        assertTrue("right " + right, right.getBlue() > 200 - tolerance && right.getRed() < 40 + tolerance);
    }

    @Test
    public void theFormatsJavaReadsItself() throws Exception {
        for (String format : List.of("png", "gif", "bmp")) {
            ImageLoader.Loaded l = ImageLoader.load(encode(picture(40, 20, false), format));
            assertEquals(format, 40, l.width());
            assertEquals(format, 20, l.height());
            assertEquals(1, l.reducedBy());
            assertLeftRedRightBlue(l.image(), 15);
        }
        ImageLoader.Loaded jpeg = ImageLoader.load(encode(picture(64, 32, false), "jpeg"));
        assertEquals(64, jpeg.width());
        assertLeftRedRightBlue(jpeg.image(), 40);
    }

    @Test
    public void tiffComesFromThePlugin() throws Exception {
        ImageLoader.Loaded l = ImageLoader.load(encode(picture(30, 30, true), "tiff"));
        assertEquals(30, l.width());
        assertLeftRedRightBlue(l.image(), 15);
    }

    @Test
    public void webpComesFromThePlugin() throws Exception {
        // A 1 x 1 lossless WebP
        byte[] webp = Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");
        ImageLoader.Loaded l = ImageLoader.load(webp);
        assertEquals(1, l.width());
        assertEquals(1, l.height());
    }

    @Test
    public void pnmAndTgaComeFromThePlugins() throws Exception {
        byte[] ppm = concat("P6\n2 1\n255\n".getBytes(), new byte[]{(byte) 255, 0, 0, 0, 0, (byte) 255});
        ImageLoader.Loaded p = ImageLoader.load(ppm);
        assertEquals(2, p.width());
        assertEquals(1, p.height());
        assertEquals(0xFF0000, p.image().getRGB(0, 0) & 0xFFFFFF);
        assertEquals(0x0000FF, p.image().getRGB(1, 0) & 0xFFFFFF);

        // Uncompressed 24-bit true-color TGA, 8 x 4, top-left origin, stored blue-green-red; red on the left, blue on the right
        byte[] header = new byte[18];
        header[2] = 2;
        header[12] = 8;
        header[14] = 4;
        header[16] = 24;
        header[17] = 0x20;
        byte[] pixels = new byte[8 * 4 * 3];
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 8; x++) {
                int i = (y * 8 + x) * 3;
                if (x < 4) pixels[i + 2] = (byte) 255; // red
                else pixels[i] = (byte) 255;           // blue
            }
        }
        ImageLoader.Loaded t = ImageLoader.load(concat(header, pixels));
        assertEquals(8, t.width());
        assertEquals(4, t.height());
        assertEquals(0xFF0000, t.image().getRGB(0, 0) & 0xFFFFFF);
        assertEquals(0x0000FF, t.image().getRGB(7, 3) & 0xFFFFFF);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = ImageLoaderTest.class.getResourceAsStream(name)) {
            assertNotNull(name, in);
            return in.readAllBytes();
        }
    }

    @Test
    public void anIconFileShowsItsLargestPicture() throws Exception {
        ImageLoader.Loaded ico = ImageLoader.load(resource("/app_icon.ico"));
        assertEquals(256, ico.width());
        assertEquals(256, ico.height());
        assertTrue("several sizes in the file: " + ico.frames(), ico.frames() > 1);

        ImageLoader.Loaded icns = ImageLoader.load(resource("/app_icon.icns"));
        assertTrue("icns width " + icns.width(), icns.width() >= 512);
        assertEquals(icns.width(), icns.height());
    }

    @Test
    public void anImageOverTheDecodeLimitIsReadReducedAndReportsItsRealSize() throws Exception {
        byte[] png = encode(picture(400, 300, false), "png");
        ImageLoader.Loaded l = ImageLoader.load(png, 10_000, 1_000_000);
        assertEquals(400, l.width());
        assertEquals(300, l.height());
        assertTrue("reduced by " + l.reducedBy(), l.reducedBy() >= 4);
        assertTrue(l.image().getWidth() * (long) l.image().getHeight() <= 10_000 + 500);
        assertLeftRedRightBlue(l.image(), 15);
    }

    @Test
    public void anImageDeclaredAbsurdlyLargeIsRefusedBeforeDecoding() throws Exception {
        byte[] png = encode(picture(400, 300, false), "png");
        try {
            ImageLoader.load(png, 10_000, 100_000);
            fail("120,000 pixels is over the refusal limit of 100,000");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("400") && e.getMessage().contains("too large"));
        }
        // A header that claims 100,000 x 100,000 pixels, with no data behind it
        byte[] bogus = encode(picture(10, 10, false), "png");
        setPngSize(bogus, 100_000, 100_000);
        try {
            ImageLoader.load(bogus);
            fail("ten billion pixels must be refused");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("too large"));
        }
    }

    /** Overwrites the width and height in a PNG's IHDR chunk (the checksum is left wrong, which decoders of the header ignore). */
    private static void setPngSize(byte[] png, int w, int h) {
        for (int i = 0; i < 4; i++) {
            png[16 + i] = (byte) (w >>> (24 - 8 * i));
            png[20 + i] = (byte) (h >>> (24 - 8 * i));
        }
    }

    @Test
    public void dataThatIsNotAnImageOrIsDamagedGivesAnErrorNotACrash() throws Exception {
        for (byte[] bad : new byte[][]{new byte[0], "hello world".getBytes(), new byte[]{1, 2, 3, 4, 5, 6, 7, 8}}) {
            try {
                ImageLoader.load(bad);
                fail("not an image");
            } catch (IOException e) {
                assertNotNull(e.getMessage());
            }
        }
        byte[] png = encode(picture(50, 50, false), "png");
        byte[] truncated = Arrays.copyOf(png, png.length / 2);
        try {
            ImageLoader.load(truncated);
            fail("half a PNG");
        } catch (IOException e) {
            assertNotNull(e.getMessage());
        }
        byte[] jpeg = encode(picture(50, 50, false), "jpeg");
        Arrays.fill(jpeg, jpeg.length / 3, jpeg.length / 3 + 40, (byte) 0x55);
        try {
            ImageLoader.load(jpeg); // may decode with a glitch or fail; it must not throw anything but IOException
        } catch (IOException e) {
            assertNotNull(e.getMessage());
        }
    }

    @Test
    public void everyFormatTheEditorPromisesHasAReader() {
        List<String> names = Arrays.asList(ImageIO.getReaderFormatNames());
        String all = String.join(",", names).toLowerCase();
        for (String f : List.of("png", "jpeg", "gif", "bmp", "tiff", "webp", "psd", "ico", "icns", "tga", "pnm")) {
            assertTrue(f + " in " + all, all.contains(f));
        }
    }
}
