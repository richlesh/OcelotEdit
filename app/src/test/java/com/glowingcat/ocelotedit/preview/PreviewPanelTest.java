/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.FileKind;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** The preview panel without a window: it is laid out at a fixed size and painted into images. */
public class PreviewPanelTest {

    private PreviewPanel panel;
    private final List<String> passwordAsks = new ArrayList<>();
    private final List<String> answers = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        System.setProperty("java.awt.headless", "true");
        SwingUtilities.invokeAndWait(() -> {
            // Other tests may have left the dark theme installed, and the checkerboard follows the theme
            com.formdev.flatlaf.FlatLightLaf.setup();
            panel = new PreviewPanel((name, wrong) -> {
                passwordAsks.add(name + (wrong ? " (wrong)" : ""));
                return answers.isEmpty() ? null : answers.remove(0);
            });
            panel.setSize(520, 520);
            layout();
        });
    }

    @After
    public void tearDown() throws Exception {
        SwingUtilities.invokeAndWait(() -> panel.dispose());
    }

    private void layout() {
        java.awt.Container c = panel;
        c.validate();
        for (java.awt.Component k : c.getComponents()) k.validate();
        panel.doLayout();
        validateTree(panel);
    }

    private static void validateTree(java.awt.Container c) {
        c.doLayout();
        for (java.awt.Component k : c.getComponents()) if (k instanceof java.awt.Container cc) validateTree(cc);
    }

    // ------------------------------------------------------------ helpers

    private static byte[] png(int w, int h, Color left, Color right, boolean alpha) throws IOException {
        BufferedImage img = new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        if (alpha) {
            g.setComposite(java.awt.AlphaComposite.Clear);
            g.fillRect(0, 0, w, h);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
        }
        g.setColor(left);
        g.fillRect(0, 0, w / 2, h);
        g.setColor(right);
        g.fillRect(w / 2, 0, w - w / 2, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static PreviewPanel.Source source(byte[] bytes) {
        return () -> bytes;
    }

    private void show(Object owner, long version, FileKind kind, byte[] bytes) throws Exception {
        SwingUtilities.invokeAndWait(() -> panel.show(new PreviewPanel.Key(owner, version), kind, "file", source(bytes), ""));
    }

    private <T> T onEdt(java.util.concurrent.Callable<T> c) throws Exception {
        Object[] box = new Object[1];
        Throwable[] fail = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                box[0] = c.call();
            } catch (Throwable t) {
                fail[0] = t;
            }
        });
        if (fail[0] != null) throw new AssertionError(fail[0]);
        @SuppressWarnings("unchecked") T t = (T) box[0];
        return t;
    }

    /** Waits for a condition, painting the panel on each round because pages are only drawn when something paints them. */
    private void waitFor(String what, BooleanSupplier condition) throws Exception {
        long end = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < end) {
            boolean ok = onEdt(() -> {
                paint();
                return condition.getAsBoolean();
            });
            if (ok) return;
            try { Thread.sleep(40); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        throw new AssertionError("Timed out waiting for " + what + "; info=[" + panel.infoText() + "] message=[" + panel.messageText()
                + "] banner=[" + panel.bannerText() + "]");
    }

    private BufferedImage paint() {
        layout();
        BufferedImage img = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        panel.printAll(g);
        g.dispose();
        return img;
    }

    private static int count(BufferedImage img, int rgb, int tolerance) {
        Color want = new Color(rgb);
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                Color p = new Color(img.getRGB(x, y));
                if (Math.abs(p.getRed() - want.getRed()) + Math.abs(p.getGreen() - want.getGreen()) + Math.abs(p.getBlue() - want.getBlue()) <= tolerance) n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------ images

    @Test
    public void anImageIsShownWithItsDetailsAndTheZoomControlsWork() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, png(40, 20, new Color(220, 20, 20), new Color(20, 20, 220), false));
        waitFor("the image", panel::hasContent);
        assertTrue(panel.infoText(), panel.infoText().startsWith("40 \u00d7 20 px \u00b7 PNG"));
        assertEquals(40, panel.contentSize().getWidth(), 0);
        assertEquals(20, panel.contentSize().getHeight(), 0);
        assertEquals("a small picture is not blown up to fit", 1.0, panel.zoomScale(), 1e-9);
        assertEquals(ZoomPane.Mode.FIT, panel.zoomPane().mode());

        onEdt(() -> { panel.zoomPane().zoomIn(); return null; });
        assertEquals(1.25, panel.zoomScale(), 1e-9);
        assertEquals(ZoomPane.Mode.CUSTOM, panel.zoomPane().mode());
        onEdt(() -> { panel.zoomPane().zoomIn(); panel.zoomPane().zoomIn(); return null; });
        assertEquals(2.0, panel.zoomScale(), 1e-9);
        onEdt(() -> { panel.zoomPane().zoomOut(); panel.zoomPane().zoomOut(); panel.zoomPane().zoomOut(); return null; });
        assertEquals(1.0, panel.zoomScale(), 1e-9);
        onEdt(() -> { panel.zoomPane().zoomActual(); return null; });
        assertEquals(1.0, panel.zoomScale(), 1e-9);
        assertEquals(ZoomPane.Mode.ACTUAL, panel.zoomPane().mode());
        onEdt(() -> { panel.zoomPane().zoomFit(); return null; });
        assertEquals(ZoomPane.Mode.FIT, panel.zoomPane().mode());

        // The ends of the range
        onEdt(() -> { for (int i = 0; i < 60; i++) panel.zoomPane().zoomIn(); return null; });
        assertEquals(ZoomPane.MAX_SCALE, panel.zoomScale(), 1e-9);
        onEdt(() -> { for (int i = 0; i < 60; i++) panel.zoomPane().zoomOut(); return null; });
        assertEquals(ZoomPane.MIN_SCALE, panel.zoomScale(), 1e-9);
    }

    @Test
    public void aLargeImageIsShrunkToFitAndTheRealPixelsAreDrawn() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, png(2000, 1000, new Color(220, 20, 20), new Color(20, 20, 220), false));
        waitFor("the image", panel::hasContent);
        double fit = panel.zoomScale();
        assertTrue("fit " + fit, fit < 0.3 && fit > 0.2);
        BufferedImage img = paint();
        assertTrue("red half drawn", count(img, 0xDC1414, 60) > 5000);
        assertTrue("blue half drawn", count(img, 0x1414DC, 60) > 5000);
        // Zoomed in so one pixel is eight screen pixels, the squares stay crisp
        onEdt(() -> { panel.zoomPane().setScale(8); return null; });
        assertTrue(count(paint(), 0xDC1414, 60) > 5000);
    }

    @Test
    public void aTransparentImageIsDrawnOverACheckerboard() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, png(60, 60, new Color(0, 0, 0, 0), new Color(20, 20, 220), true));
        waitFor("the image", panel::hasContent);
        onEdt(() -> { panel.zoomPane().setScale(4); return null; });
        waitFor("squares drawn", () -> count(paint(), 0xFFFFFF, 6) > 1000);
        BufferedImage img = paint();
        assertTrue("light squares", count(img, 0xFFFFFF, 6) > 1000);
        assertTrue("dark squares", count(img, 0xD8D8D8, 6) > 1000);
        assertTrue("the opaque half", count(img, 0x1414DC, 40) > 1000);
    }

    @Test
    public void badBytesGiveAMessageNotACrash() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, "this is not an image".getBytes(StandardCharsets.UTF_8));
        waitFor("the message", () -> !panel.messageText().isEmpty() && !panel.messageText().equals("Loading..."));
        assertFalse(panel.hasContent());
        assertTrue(panel.messageText(), panel.messageText().contains("not an image format"));
    }

    @Test
    public void aKindWithNoPreviewSaysSo() throws Exception {
        show("a", 1, FileKind.TEXT, new byte[]{1});
        waitFor("the message", () -> panel.messageText().contains("no preview"));
        assertFalse(panel.hasContent());
    }

    @Test
    public void showMessageReplacesThePictureAndStopsLoading() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, png(10, 10, Color.RED, Color.BLUE, false));
        waitFor("the image", panel::hasContent);
        onEdt(() -> { panel.showMessage("Nothing to show"); return null; });
        assertFalse(panel.hasContent());
        assertEquals("Nothing to show", panel.messageText());

        // A load in progress is dropped when a message takes over
        PreviewPanel.Source slow = () -> {
            try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return png(10, 10, Color.RED, Color.BLUE, false);
        };
        onEdt(() -> { panel.show(new PreviewPanel.Key("b", 1), FileKind.RASTER_IMAGE, "b", slow, ""); return null; });
        onEdt(() -> { panel.showMessage("Moved on"); return null; });
        try { Thread.sleep(700); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        onEdt(() -> null);
        assertFalse(panel.hasContent());
        assertEquals("Moved on", panel.messageText());
    }

    // ------------------------------------------------------------ svg

    @Test
    public void anSvgIsShownAndStaysSharpWhenZoomed() throws Exception {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"20\">"
                + "<rect width=\"20\" height=\"20\" fill=\"#dc1414\"/><rect x=\"20\" width=\"20\" height=\"20\" fill=\"#1414dc\"/></svg>";
        show("s", 1, FileKind.SVG, svg.getBytes(StandardCharsets.UTF_8));
        waitFor("the drawing", panel::hasContent);
        assertTrue(panel.infoText(), panel.infoText().startsWith("SVG \u00b7 40 \u00d7 20"));
        assertEquals("a drawing is scaled up to fit", 4.0, panel.zoomScale(), 1e-9);
        BufferedImage img = paint();
        assertTrue(count(img, 0xDC1414, 30) > 2000);
        assertTrue(count(img, 0x1414DC, 30) > 2000);
        onEdt(() -> { panel.zoomPane().setScale(8); return null; });
        assertTrue("sharp edges at 8x", count(paint(), 0xDC1414, 30) > 8000);
    }

    @Test
    public void anEditedSvgKeepsTheLastGoodPictureUnderAWarningUntilItIsValidAgain() throws Exception {
        String good = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"20\"><rect width=\"40\" height=\"20\" fill=\"#dc1414\"/></svg>";
        show("s", 1, FileKind.SVG, good.getBytes(StandardCharsets.UTF_8));
        waitFor("the drawing", panel::hasContent);
        // The text is half typed
        show("s", 2, FileKind.SVG, "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\"><rec".getBytes(StandardCharsets.UTF_8));
        waitFor("the warning", () -> !panel.bannerText().isEmpty());
        assertTrue("the last good picture is still there", panel.hasContent());
        assertTrue(count(paint(), 0xDC1414, 30) > 1000);
        // Fixed again
        String better = good.replace("#dc1414", "#1414dc");
        show("s", 3, FileKind.SVG, better.getBytes(StandardCharsets.UTF_8));
        waitFor("the new picture", () -> panel.bannerText().isEmpty() && count(paint(), 0x1414DC, 30) > 1000);
        assertEquals(0, count(paint(), 0xDC1414, 30));
    }

    @Test
    public void aDifferentFileWithBadBytesDoesNotShowTheOldFilesPicture() throws Exception {
        show("one", 1, FileKind.RASTER_IMAGE, png(10, 10, Color.RED, Color.BLUE, false));
        waitFor("the image", panel::hasContent);
        show("two", 1, FileKind.RASTER_IMAGE, new byte[]{1, 2, 3});
        waitFor("the message", () -> !panel.hasContent() && panel.messageText().contains("not an image format"));
        assertEquals("", panel.bannerText());
    }

    // ------------------------------------------------------------ loading rules

    @Test
    public void aResultThatArrivesAfterTheUserMovedOnIsDiscarded() throws Exception {
        PreviewPanel.Source slow = () -> {
            try { Thread.sleep(400); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return png(100, 50, Color.RED, Color.BLUE, false);
        };
        onEdt(() -> { panel.show(new PreviewPanel.Key("slow", 1), FileKind.RASTER_IMAGE, "slow", slow, ""); return null; });
        show("fast", 1, FileKind.RASTER_IMAGE, png(8, 4, Color.RED, Color.BLUE, false));
        waitFor("the fast image", panel::hasContent);
        try { Thread.sleep(800); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } // long enough for the slow one to finish
        onEdt(() -> null);
        assertTrue(panel.infoText(), panel.infoText().startsWith("8 \u00d7 4 px"));
    }

    @Test
    public void aPreviewIsLoadedOnceAndReusedWhileItIsRecent() throws Exception {
        AtomicInteger loads = new AtomicInteger();
        byte[] a = png(10, 10, Color.RED, Color.BLUE, false);
        byte[] b = png(20, 20, Color.RED, Color.BLUE, false);
        PreviewPanel.Source countingA = () -> {
            loads.incrementAndGet();
            return a;
        };
        onEdt(() -> { panel.show(new PreviewPanel.Key("a", 1), FileKind.RASTER_IMAGE, "a", countingA, ""); return null; });
        waitFor("a", panel::hasContent);
        show("b", 1, FileKind.RASTER_IMAGE, b);
        waitFor("b", () -> panel.infoText().startsWith("20 \u00d7 20"));
        onEdt(() -> { panel.show(new PreviewPanel.Key("a", 1), FileKind.RASTER_IMAGE, "a", countingA, ""); return null; });
        assertTrue("shown at once from the cache: " + panel.infoText(), panel.infoText().startsWith("10 \u00d7 10"));
        assertEquals(1, loads.get());
        // The same thing again does nothing
        onEdt(() -> { panel.show(new PreviewPanel.Key("a", 1), FileKind.RASTER_IMAGE, "a", countingA, ""); return null; });
        assertEquals(1, loads.get());
    }

    @Test
    public void disposingStopsEverythingAndTheMethodsAreSafeAfterwards() throws Exception {
        show("a", 1, FileKind.RASTER_IMAGE, png(10, 10, Color.RED, Color.BLUE, false));
        waitFor("a", panel::hasContent);
        onEdt(() -> { panel.dispose(); return null; });
        assertFalse(panel.hasContent());
        show("b", 1, FileKind.RASTER_IMAGE, png(10, 10, Color.RED, Color.BLUE, false));
        try { Thread.sleep(150); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        assertFalse(panel.hasContent());
        onEdt(() -> { panel.dispose(); return null; });
    }

    // ------------------------------------------------------------ PDF

    @Test
    public void aPdfShowsItsPagesOneAtATimeAndNavigationStaysInRange() throws Exception {
        byte[] pdf = PdfFileTest.pdf(PDRectangle.A5, PDRectangle.A5, new PDRectangle(300, 200));
        show("p", 1, FileKind.PDF, pdf);
        waitFor("the PDF", panel::hasContent);
        assertEquals(3, panel.pageCount());
        assertEquals(1, panel.pageNumber());
        assertTrue(panel.infoText(), panel.infoText().startsWith("PDF \u00b7 3 pages"));
        // The first page is drawn once something paints it: a red square, in the lower left of the page
        waitFor("page 1 drawn", () -> count(paint(), 0xFF0000, 30) > 200);

        assertFalse("nothing before the first page", onEdt(() -> panel.goToPage(-1)));
        assertTrue(onEdt(() -> panel.goToPage(1)));
        assertEquals(2, panel.pageNumber());
        assertTrue(onEdt(() -> panel.goToPage(2)));
        assertEquals("the third page has its own size", 300, panel.contentSize().getWidth(), 1);
        assertEquals(200, panel.contentSize().getHeight(), 1);
        assertFalse("nothing after the last page", onEdt(() -> panel.goToPage(3)));
        waitFor("page 3 drawn", () -> count(paint(), 0xFF0000, 30) > 100);
        assertTrue(onEdt(() -> panel.goToPage(0)));
        assertEquals(1, panel.pageNumber());
        waitFor("page 1 drawn again", () -> count(paint(), 0xFF0000, 30) > 200);
    }

    @Test
    public void zoomingAPdfDrawsTheNewSizeSharply() throws Exception {
        show("p", 1, FileKind.PDF, PdfFileTest.pdf(PDRectangle.A6));
        waitFor("the PDF", panel::hasContent);
        waitFor("page drawn", () -> count(paint(), 0xFF0000, 30) > 100);
        onEdt(() -> { panel.setSize(1400, 1400); return null; });
        onEdt(() -> { panel.zoomPane().setScale(1.0); return null; });
        waitFor("page drawn at 100%", () -> count(paint(), 0xFF0000, 30) > 100);
        int before = count(paint(), 0xFF0000, 30);
        onEdt(() -> { panel.zoomPane().setScale(2.0); return null; });
        // The red square has four times the area at twice the zoom, and is redrawn in the background until it is sharp
        waitFor("redrawn", () -> count(paint(), 0xFF0000, 30) > before * 3);
    }

    @Test
    public void anEncryptedPdfAsksForItsPasswordUntilItIsRightOrTheUserGivesUp() throws Exception {
        byte[] pdf = PdfFileTest.pdf("secret", PDRectangle.A6);
        answers.add("wrong");
        answers.add("secret");
        onEdt(() -> { panel.show(new PreviewPanel.Key("e", 1), FileKind.PDF, "locked.pdf", source(pdf), ""); return null; });
        waitFor("the PDF", panel::hasContent);
        assertEquals(List.of("locked.pdf", "locked.pdf (wrong)"), passwordAsks);

        passwordAsks.clear();
        onEdt(() -> { panel.show(new PreviewPanel.Key("f", 1), FileKind.PDF, "other.pdf", source(pdf), ""); return null; });
        waitFor("the message", () -> panel.messageText().contains("protected by a password"));
        assertEquals(List.of("other.pdf"), passwordAsks);
        assertFalse(panel.hasContent());
    }

    @Test
    public void aDamagedPdfIsAMessage() throws Exception {
        show("p", 1, FileKind.PDF, "%PDF-1.7\nnot really".getBytes(StandardCharsets.UTF_8));
        waitFor("the message", () -> !panel.messageText().isEmpty() && !panel.messageText().equals("Loading..."));
        assertFalse(panel.hasContent());
    }

    // ------------------------------------------------------------ PostScript

    private static final String TWO_PAGES = "%!PS-Adobe-3.0\n%%Pages: 2\n%%EndComments\n"
            + "%%Page: 1 1\n1 0 0 setrgbcolor 20 20 200 200 rectfill showpage\n"
            + "%%Page: 2 2\n0 0 1 setrgbcolor 20 20 200 200 rectfill showpage\n%%EOF\n";

    @Test
    public void postScriptNeedsGhostscriptAndSaysHowToGetIt() throws Exception {
        onEdt(() -> {
            panel.show(new PreviewPanel.Key("ps", 1), FileKind.POSTSCRIPT, "a.ps", source(TWO_PAGES.getBytes()), "/no/such/gs");
            return null;
        });
        waitFor("the message", () -> panel.messageText().contains("Ghostscript is needed"));
        assertFalse(panel.hasContent());
    }

    @Test
    public void postScriptPagesAreDrawnByGhostscript() throws Exception {
        Assume.assumeTrue("Ghostscript is not installed", Ghostscript.find(null).isPresent());
        onEdt(() -> {
            panel.show(new PreviewPanel.Key("ps", 1), FileKind.POSTSCRIPT, "a.ps", source(TWO_PAGES.getBytes()), "");
            return null;
        });
        waitFor("the document", panel::hasContent);
        assertEquals(2, panel.pageCount());
        assertTrue(panel.infoText(), panel.infoText().startsWith("PostScript \u00b7 2 pages"));
        waitFor("page 1 drawn", () -> count(paint(), 0xFF0000, 30) > 500);
        assertTrue(onEdt(() -> panel.goToPage(1)));
        waitFor("page 2 drawn", () -> count(paint(), 0x0000FF, 30) > 500);
        assertEquals(0, count(paint(), 0xFF0000, 30));
        assertFalse(onEdt(() -> panel.goToPage(2)));
    }

    @Test
    public void aPostScriptFileWithoutAPageCountFindsItsEndByTryingToDrawTheNextPage() throws Exception {
        Assume.assumeTrue("Ghostscript is not installed", Ghostscript.find(null).isPresent());
        String noCount = "%!PS\n1 0 0 setrgbcolor 20 20 200 200 rectfill showpage\n0 0 1 setrgbcolor 20 20 200 200 rectfill showpage\n";
        onEdt(() -> {
            panel.show(new PreviewPanel.Key("ps", 1), FileKind.POSTSCRIPT, "a.ps", source(noCount.getBytes()), "");
            return null;
        });
        waitFor("the document", panel::hasContent);
        assertEquals(-1, panel.pageCount());
        waitFor("page 1", () -> count(paint(), 0xFF0000, 30) > 500);
        assertTrue(onEdt(() -> panel.goToPage(1)));
        waitFor("page 2", () -> count(paint(), 0x0000FF, 30) > 500);
        // There is no page 3, which Ghostscript only reveals when asked to draw it: the view goes back to page 2
        assertTrue(onEdt(() -> panel.goToPage(2)));
        waitFor("back on page 2 with a warning", () -> panel.pageNumber() == 2 && panel.bannerText().contains("no page 3"));
    }
}
