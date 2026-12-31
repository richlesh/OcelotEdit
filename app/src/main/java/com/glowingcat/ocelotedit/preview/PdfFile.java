/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * An open PDF that pages can be drawn from. PDFBox only reads and draws the file: it does not run
 * JavaScript, open links or follow launch actions. Not thread safe; use it from one thread.
 */
public final class PdfFile implements AutoCloseable {

    static {
        // PDFBox reports every missing font and odd file on the console
        System.setProperty("org.apache.commons.logging.Log", "org.apache.commons.logging.impl.NoOpLog");
    }

    /** No page is drawn with more pixels than this. */
    static final long MAX_RENDER_PIXELS = 40_000_000L;

    /** The PDF is encrypted and needs a password, or the one given was wrong. */
    public static final class PasswordRequiredException extends IOException {
        private final boolean wrongPassword;

        PasswordRequiredException(boolean wrongPassword) {
            super(wrongPassword ? "The password is wrong" : "This PDF needs a password");
            this.wrongPassword = wrongPassword;
        }

        /** True if a password was given and was not accepted. */
        public boolean wrongPassword() { return wrongPassword; }
    }

    private final PDDocument document;
    private final PDFRenderer renderer;

    private PdfFile(PDDocument document) {
        this.document = document;
        this.renderer = new PDFRenderer(document);
        this.renderer.setSubsamplingAllowed(true);
    }

    /**
     * Opens a PDF.
     *
     * @param password the password, or null for none
     * @throws PasswordRequiredException if it is encrypted and the password is missing or wrong
     * @throws IOException               if the data is not a readable PDF
     */
    public static PdfFile open(byte[] data, String password) throws IOException {
        try {
            PDDocument doc = password == null || password.isEmpty() ? Loader.loadPDF(data) : Loader.loadPDF(data, password);
            if (doc.getNumberOfPages() == 0) {
                doc.close();
                throw new IOException("This PDF has no pages");
            }
            return new PdfFile(doc);
        } catch (InvalidPasswordException e) {
            throw new PasswordRequiredException(password != null && !password.isEmpty());
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("The PDF is damaged: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    public int pageCount() {
        return document.getNumberOfPages();
    }

    /** A page's width and height in points (1/72 inch). */
    public record PageSize(double width, double height) { }

    /** The size of a page as shown: the crop box, turned by the page's rotation. */
    public PageSize pageSize(int index) {
        PDPage page = document.getPage(index);
        PDRectangle box = page.getCropBox();
        int rotation = ((page.getRotation() % 360) + 360) % 360;
        return rotation == 90 || rotation == 270 ? new PageSize(box.getHeight(), box.getWidth())
                : new PageSize(box.getWidth(), box.getHeight());
    }

    /**
     * Draws a page at {@code scale} pixels per point (1.0 is 72 dots per inch). The scale is lowered if the
     * picture would have more than {@link #MAX_RENDER_PIXELS} pixels.
     */
    public BufferedImage render(int index, double scale) throws IOException {
        PageSize size = pageSize(index);
        double pixels = size.width() * size.height() * scale * scale;
        double use = pixels > MAX_RENDER_PIXELS ? scale * Math.sqrt(MAX_RENDER_PIXELS / pixels) : scale;
        try {
            return renderer.renderImage(index, (float) Math.max(use, 0.01), ImageType.RGB);
        } catch (RuntimeException | OutOfMemoryError e) {
            throw new IOException("This page cannot be drawn: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    @Override
    public void close() {
        try {
            document.close();
        } catch (IOException e) {
            // Nothing more can be done with a document that will not close
        }
    }
}
