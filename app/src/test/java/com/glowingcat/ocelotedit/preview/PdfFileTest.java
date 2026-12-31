/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.Test;

public class PdfFileTest {

    /** A PDF with one page per size; each has a big red square in the lower left corner and some text. */
    static byte[] pdf(PDRectangle... sizes) throws IOException {
        return pdf(null, sizes);
    }

    static byte[] pdf(String userPassword, PDRectangle... sizes) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            for (int i = 0; i < sizes.length; i++) {
                PDPage page = new PDPage(sizes[i]);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.setNonStrokingColor(Color.RED);
                    cs.addRect(10, 10, 50, 50);
                    cs.fill();
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(20, sizes[i].getHeight() - 30);
                    cs.showText("Page " + (i + 1));
                    cs.endText();
                }
            }
            if (userPassword != null) {
                AccessPermission perms = new AccessPermission();
                StandardProtectionPolicy policy = new StandardProtectionPolicy("owner-" + userPassword, userPassword, perms);
                policy.setEncryptionKeyLength(128);
                doc.protect(policy);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    public void pagesAreCountedMeasuredAndDrawn() throws Exception {
        try (PdfFile f = PdfFile.open(pdf(PDRectangle.A4, PDRectangle.LETTER, new PDRectangle(200, 100)), null)) {
            assertEquals(3, f.pageCount());
            assertEquals(595.0, f.pageSize(0).width(), 1);
            assertEquals(842.0, f.pageSize(0).height(), 1);
            assertEquals(612.0, f.pageSize(1).width(), 1);
            assertEquals(200.0, f.pageSize(2).width(), 0);
            assertEquals(100.0, f.pageSize(2).height(), 0);

            BufferedImage img = f.render(2, 1.0);
            assertEquals(200, img.getWidth());
            assertEquals(100, img.getHeight());
            // The red square sits in the lower left; a white page elsewhere
            assertEquals(0xFF0000, img.getRGB(30, 70) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(150, 70) & 0xFFFFFF);

            BufferedImage twice = f.render(2, 2.0);
            assertEquals(400, twice.getWidth());
            assertEquals(200, twice.getHeight());
        }
    }

    @Test
    public void aRotatedPageSwapsItsSides() throws Exception {
        byte[] data;
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(200, 100));
            page.setRotation(90);
            doc.addPage(page);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            data = out.toByteArray();
        }
        try (PdfFile f = PdfFile.open(data, null)) {
            assertEquals(100.0, f.pageSize(0).width(), 0);
            assertEquals(200.0, f.pageSize(0).height(), 0);
            BufferedImage img = f.render(0, 1.0);
            assertEquals(100, img.getWidth());
            assertEquals(200, img.getHeight());
        }
    }

    @Test
    public void aHugePageIsDrawnSmallerThanAskedSoMemoryIsSafe() throws Exception {
        try (PdfFile f = PdfFile.open(pdf(new PDRectangle(14400, 14400)), null)) {
            BufferedImage img = f.render(0, 4.0); // would be 57,600 x 57,600 pixels
            assertTrue("pixels " + (long) img.getWidth() * img.getHeight(), (long) img.getWidth() * img.getHeight() <= PdfFile.MAX_RENDER_PIXELS + 100_000);
            assertTrue(img.getWidth() > 1000);
        }
    }

    @Test
    public void anEncryptedPdfNeedsItsPassword() throws Exception {
        byte[] data = pdf("secret", PDRectangle.A5);
        try {
            PdfFile.open(data, null);
            fail("no password given");
        } catch (PdfFile.PasswordRequiredException e) {
            assertFalse(e.wrongPassword());
        }
        try {
            PdfFile.open(data, "guess");
            fail("wrong password");
        } catch (PdfFile.PasswordRequiredException e) {
            assertTrue(e.wrongPassword());
        }
        try (PdfFile f = PdfFile.open(data, "secret")) {
            assertEquals(1, f.pageCount());
            assertNotNull(f.render(0, 0.5));
        }
    }

    @Test
    public void notAPdfOrDamagedIsAnIoErrorNotACrash() throws Exception {
        for (byte[] bad : new byte[][]{new byte[0], "hello".getBytes(), "%PDF-1.7\n garbage".getBytes()}) {
            try {
                PdfFile.open(bad, null);
                fail("not a readable PDF");
            } catch (IOException e) {
                assertNotNull(e.getMessage());
            }
        }
        byte[] good = pdf(PDRectangle.A4);
        byte[] cut = Arrays.copyOf(good, good.length / 2);
        try (PdfFile f = PdfFile.open(cut, null)) {
            f.render(0, 1.0); // a half-written PDF may still open; drawing it must not throw anything but IOException
        } catch (IOException e) {
            assertNotNull(e.getMessage());
        }
    }
}
