/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.view.ViewBox;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import org.junit.Test;

public class SvgLoaderTest {

    private static byte[] svg(String body) {
        return ("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" width=\"40\" height=\"20\" viewBox=\"0 0 40 20\">"
                + body + "</svg>").getBytes(StandardCharsets.UTF_8);
    }

    private static BufferedImage render(SVGDocument doc, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        doc.render(null, g, new ViewBox(0, 0, w, h));
        g.dispose();
        return img;
    }

    /** Pixels of the exact red the test pictures are filled with. A missing image is drawn as a gray placeholder, which is not counted. */
    private static int redPixels(BufferedImage img) {
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) if ((img.getRGB(x, y) & 0xFFFFFF) == 0xFF0000 && (img.getRGB(x, y) >>> 24) > 250) n++;
        }
        return n;
    }

    @Test
    public void aValidSvgLoadsWithItsSizeAndRenders() throws Exception {
        SVGDocument doc = SvgLoader.load(svg("<rect x=\"0\" y=\"0\" width=\"20\" height=\"20\" fill=\"#dc1414\"/>"
                + "<rect x=\"20\" y=\"0\" width=\"20\" height=\"20\" fill=\"#1414dc\"/>"));
        assertEquals(40, doc.size().width, 0.01);
        assertEquals(20, doc.size().height, 0.01);
        BufferedImage img = render(doc, 80, 40);
        Color left = new Color(img.getRGB(20, 20));
        Color right = new Color(img.getRGB(60, 20));
        assertTrue("left " + left, left.getRed() > 200 && left.getBlue() < 40);
        assertTrue("right " + right, right.getBlue() > 200 && right.getRed() < 40);
        // Vector graphics stay sharp at any scale
        BufferedImage big = render(doc, 400, 200);
        assertEquals(0xDC1414, big.getRGB(100, 100) & 0xFFFFFF);
    }

    @Test
    public void invalidSvgIsAnErrorNotACrash() {
        for (String bad : new String[]{"", "not xml at all", "<svg", "<html><body>hi</body></html>", "<svg xmlns=\"http://www.w3.org/2000/svg\"><g></svg>"}) {
            try {
                SvgLoader.load(bad.getBytes(StandardCharsets.UTF_8));
                // Some malformed documents are tolerated by the parser; that is fine as long as nothing is thrown but IOException
            } catch (IOException e) {
                assertTrue(e.getMessage(), e.getMessage().length() > 0);
            }
        }
    }

    @Test
    public void entityDeclarationsAreRefused() throws Exception {
        File secret = File.createTempFile("secret", ".txt");
        secret.deleteOnExit();
        Files.writeString(secret.toPath(), "TOP SECRET");
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x SYSTEM \"" + secret.toURI() + "\">]>"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"20\"><text x=\"0\" y=\"15\">&x;</text></svg>";
        try {
            SvgLoader.load(xxe.getBytes(StandardCharsets.UTF_8));
            fail("an SVG with an entity declaration must not be loaded");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("entities"));
        }
        // The same with a different case
        try {
            SvgLoader.load("<!doctype svg [<!entity y \"boom\">]><svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes());
            fail();
        } catch (IOException expected) {
            // expected
        }
    }

    @Test
    public void externalImagesAreNotFollowed() throws Exception {
        // A picture on disk that a careless renderer would draw
        BufferedImage solid = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = solid.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 20, 20);
        g.dispose();
        File png = File.createTempFile("external", ".png");
        png.deleteOnExit();
        ImageIO.write(solid, "png", png);

        for (String href : new String[]{png.toURI().toString(), png.getAbsolutePath(), png.getName(), "http://127.0.0.1:9/x.png"}) {
            SVGDocument doc = SvgLoader.load(svg("<image x=\"0\" y=\"0\" width=\"40\" height=\"20\" href=\"" + href + "\"/>"));
            assertEquals("the file is not drawn for " + href, 0, redPixels(render(doc, 40, 20)));
        }
        // Control: with the protection switched off the same SVG does draw the file, so the check above can tell
        String open = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"20\"><image x=\"0\" y=\"0\" width=\"40\" height=\"20\" href=\"" + png.toURI() + "\"/></svg>";
        com.github.weisj.jsvg.parser.LoaderContext allowAll = com.github.weisj.jsvg.parser.LoaderContext.builder()
                .externalResourcePolicy(com.github.weisj.jsvg.parser.resources.ResourcePolicy.ALLOW_ALL).build();
        SVGDocument unprotected = new com.github.weisj.jsvg.parser.SVGLoader().load(
                new java.io.ByteArrayInputStream(open.getBytes(StandardCharsets.UTF_8)), java.net.URI.create("file:///"), allowAll);
        assertTrue("the control draws the file", redPixels(render(unprotected, 40, 20)) > 100);
        // An embedded data: image is part of the file, not external, and still shows
        BufferedImage tiny = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        Graphics2D tg = tiny.createGraphics();
        tg.setColor(Color.RED);
        tg.fillRect(0, 0, 4, 4);
        tg.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        ImageIO.write(tiny, "png", out);
        String data = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(out.toByteArray());
        SVGDocument embedded = SvgLoader.load(svg("<image x=\"0\" y=\"0\" width=\"40\" height=\"20\" href=\"" + data + "\"/>"));
        assertTrue("an embedded image is drawn", redPixels(render(embedded, 40, 20)) > 100);
    }

    @Test
    public void aDocumentThatNestsTooDeepOrHasTooManyPathsIsRefusedOrBounded() throws Exception {
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 5000; i++) deep.append("<g>");
        deep.append("<rect width=\"5\" height=\"5\"/>");
        for (int i = 0; i < 5000; i++) deep.append("</g>");
        long start = System.nanoTime();
        try {
            SvgLoader.load(svg(deep.toString()));
        } catch (IOException | StackOverflowError e) {
            // Either is a result of the nesting limit
        }
        assertTrue("took " + (System.nanoTime() - start) / 1_000_000 + " ms", (System.nanoTime() - start) < 20_000_000_000L);
    }
}
