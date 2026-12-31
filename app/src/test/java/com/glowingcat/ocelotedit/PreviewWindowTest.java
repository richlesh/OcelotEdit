/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.Test;

/** The preview pane in real windows: when it opens, what it shows for each file, and how it follows edits. */
public class PreviewWindowTest extends WindowTestBase {

    private static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static final String SVG_A = "<svg xmlns='http://www.w3.org/2000/svg' width='40' height='20'><rect width='40' height='20' fill='red'/></svg>";
    private static final String SVG_B = "<svg xmlns='http://www.w3.org/2000/svg' width='80' height='60'><rect width='80' height='60' fill='blue'/></svg>";

    private static void waitFor(String what, BooleanSupplier condition) throws Exception {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end) {
            if (onEdt(() -> condition.getAsBoolean())) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for " + what);
    }

    private OcelotWindow windowWith(File... files) throws Exception {
        OcelotWindow w = newWindow();
        for (File f : files) assertTrue(onEdt(() -> w.openFile(f)));
        return w;
    }

    private static void select(OcelotWindow w, File f) throws Exception {
        assertTrue(onEdt(() -> w.openFile(f)));
    }

    @Test
    public void openingAnImageOpensThePreviewAndShowsIt() throws Exception {
        File image = file("pic.png", png(40, 20));
        OcelotWindow w = windowWith();
        onEdt(() -> { w.setPreviewVisible(false); return null; });
        assertFalse(onEdt(w::isPreviewShowing));
        select(w, image);
        assertTrue("the preview opens for a picture", onEdt(w::isPreviewShowing));
        waitFor("the picture", () -> w.previewPanel().hasContent());
        assertTrue(w.previewPanel().infoText(), w.previewPanel().infoText().startsWith("40 \u00d7 20 px \u00b7 PNG"));
    }

    @Test
    public void aTextFileKeepsThePreviewOpenButSaysThereIsNothingToShow() throws Exception {
        File text = file("a.txt", "hello");
        OcelotWindow w = windowWith(text);
        assertTrue(onEdt(w::isPreviewShowing));
        assertEquals("No preview for this kind of file.", onEdt(() -> w.previewPanel().messageText()));
        assertFalse(onEdt(() -> w.previewPanel().hasContent()));
    }

    @Test
    public void aPreviewTheUserClosedStaysClosedForThatFileButOpensForAnother() throws Exception {
        File one = file("one.png", png(10, 10));
        File two = file("two.png", png(12, 12));
        File text = file("a.txt", "x");
        OcelotWindow w = windowWith(one);
        assertTrue(onEdt(w::isPreviewShowing));
        onEdt(() -> { w.setPreviewVisible(false); return null; });
        select(w, text);
        select(w, one);
        assertFalse("closed by the user for this file", onEdt(w::isPreviewShowing));
        select(w, two);
        assertTrue("a different picture opens it", onEdt(w::isPreviewShowing));
        waitFor("the second picture", () -> w.previewPanel().infoText().startsWith("12 \u00d7 12"));
    }

    @Test
    public void editingAnSvgUpdatesThePreviewAfterAShortPause() throws Exception {
        File svg = file("d.svg", SVG_A);
        OcelotWindow w = windowWith(svg);
        waitFor("the drawing", () -> w.previewPanel().hasContent() && w.previewPanel().infoText().contains("40"));
        onEdt(() -> {
            TextDocument doc = w.selectedDocument();
            doc.textArea().setText(SVG_B);
            return null;
        });
        waitFor("the edited drawing", () -> w.previewPanel().infoText().contains("80"));
        assertEquals("", onEdt(() -> w.previewPanel().bannerText()));

        // Broken markup keeps the last good drawing under a warning
        onEdt(() -> { w.selectedDocument().textArea().setText("<svg><rect"); return null; });
        waitFor("the warning", () -> !w.previewPanel().bannerText().isEmpty());
        assertTrue(onEdt(() -> w.previewPanel().hasContent()));
        assertTrue(w.previewPanel().infoText(), w.previewPanel().infoText().contains("80"));

        onEdt(() -> { w.selectedDocument().textArea().setText(SVG_A); return null; });
        waitFor("the warning to go", () -> w.previewPanel().bannerText().isEmpty() && w.previewPanel().infoText().contains("40"));
    }

    @Test
    public void aPictureInTheHexEditorIsPreviewedAndABrokenEditShowsAWarning() throws Exception {
        File image = file("pic.png", png(40, 20));
        OcelotWindow w = windowWith(image);
        waitFor("the picture", () -> w.previewPanel().hasContent());
        onEdt(() -> {
            w.selectedHex().view().goTo(0);
            w.selectedHex().view().insertBytes(new byte[]{1, 2, 3});
            return null;
        });
        waitFor("the warning", () -> !w.previewPanel().bannerText().isEmpty());
        assertTrue("the old picture stays", onEdt(() -> w.previewPanel().hasContent()));
        assertTrue(w.previewPanel().infoText(), w.previewPanel().infoText().startsWith("40 \u00d7 20"));
        onEdt(() -> { w.selectedHex().view().undo(); return null; });
        waitFor("the warning to go", () -> w.previewPanel().bannerText().isEmpty());
    }

    @Test
    public void aPdfIsShownAndAnEncryptedOneAsksForItsPassword() throws Exception {
        File pdf = file("a.pdf", PdfBytes.pdf(null));
        File locked = file("b.pdf", PdfBytes.pdf("secret"));
        OcelotWindow w = windowWith(pdf);
        waitFor("the PDF", () -> w.previewPanel().hasContent());
        assertTrue(w.previewPanel().infoText(), w.previewPanel().infoText().startsWith("PDF \u00b7 1 page"));

        prompts.passwords.add("secret");
        select(w, locked);
        waitFor("the locked PDF", () -> w.previewPanel().hasContent() && w.previewPanel().infoText().startsWith("PDF"));
        assertEquals("b.pdf", prompts.passwordAsked.get(0));
    }

    @Test
    public void closingTheWindowStopsThePreview() throws Exception {
        File image = file("pic.png", png(40, 20));
        OcelotWindow w = windowWith(image);
        waitFor("the picture", () -> w.previewPanel().hasContent());
        onEdt(() -> { w.frame().dispose(); return null; });
        // A disposed panel ignores further requests rather than failing
        onEdt(() -> { w.previewPanel().show(new com.glowingcat.ocelotedit.preview.PreviewPanel.Key("x", 1), FileKind.RASTER_IMAGE, "x", () -> new byte[0], ""); return null; });
    }

    /** Makes a PDF without reaching into the preview tests' helper, which is private to that package. */
    private static final class PdfBytes {
        static byte[] pdf(String password) throws Exception {
            try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
                doc.addPage(new org.apache.pdfbox.pdmodel.PDPage(PDRectangle.A6));
                if (password != null) {
                    org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy policy =
                            new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy("owner-pw", password,
                                    new org.apache.pdfbox.pdmodel.encryption.AccessPermission());
                    policy.setEncryptionKeyLength(128);
                    doc.protect(policy);
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                doc.save(out);
                return out.toByteArray();
            }
        }
    }
}
