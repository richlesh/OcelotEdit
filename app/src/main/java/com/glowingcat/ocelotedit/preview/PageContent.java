/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A page of a document that has to be drawn by another program or library, which takes a moment: the
 * page is drawn in the background at the resolution the current zoom needs, and until it arrives the
 * previous picture is stretched to fit. One page at a time is shown.
 */
final class PageContent implements Content {

    /** Where the pages come from. Its methods run on the worker thread, one at a time. */
    interface Pages {
        /** Number of pages, or -1 if it is not known before drawing them. */
        int count();

        /** Size of a page in points, or null if it is only known once it is drawn. */
        double[] size(int page) throws IOException;

        /** Draws a page at {@code scale} pixels per point; null if there is no such page. */
        BufferedImage render(int page, double scale, BooleanSupplier cancelled) throws IOException;

        void close();
    }

    private static final double DEFAULT_WIDTH = 612;
    private static final double DEFAULT_HEIGHT = 792;

    private final Pages pages;
    private final Executor worker;
    private final Runnable changed;
    private final Consumer<String> problems;

    private int page;
    private double width = DEFAULT_WIDTH;
    private double height = DEFAULT_HEIGHT;
    private BufferedImage bitmap;
    private int bitmapPage = -1;
    private double bitmapScale;
    private boolean rendering;
    private volatile boolean closed;
    private int generation;

    /**
     * @param changed  called on the event thread when the size or the picture changed
     * @param problems called on the event thread with a message when a page cannot be drawn
     */
    PageContent(Pages pages, Executor worker, Runnable changed, Consumer<String> problems) {
        this.pages = pages;
        this.worker = worker;
        this.changed = changed;
        this.problems = problems;
        try {
            double[] s = pages.size(0);
            if (s != null) {
                width = s[0];
                height = s[1];
            }
        } catch (IOException e) {
            // The first draw reports it
        }
    }

    int page() { return page; }
    int count() { return pages.count(); }

    /** Shows another page. Returns false if there is no such page as far as is known. */
    boolean setPage(int index) {
        int count = pages.count();
        if (index < 0 || (count >= 0 && index >= count) || index == page) return false;
        page = index;
        generation++;
        try {
            double[] s = pages.size(index);
            if (s != null) {
                width = s[0];
                height = s[1];
            }
        } catch (IOException e) {
            // The draw reports it
        }
        changed.run();
        return true;
    }

    @Override public double width() { return width; }
    @Override public double height() { return height; }
    @Override public boolean isPaper() { return true; }
    @Override public double maxFitScale() { return 4.0; }

    @Override
    public void paint(Graphics2D g, double scale, double device) {
        int w = (int) Math.round(width * scale);
        int h = (int) Math.round(height * scale);
        double wanted = scale * device;
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        if (bitmap != null && bitmapPage == page) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(bitmap, 0, 0, w, h, null);
        } else {
            g.setColor(new Color(0x909090));
            g.setFont(g.getFont().deriveFont(Font.PLAIN, 14f));
            FontMetrics fm = g.getFontMetrics();
            String text = "Drawing page " + (page + 1) + "...";
            g.drawString(text, (w - fm.stringWidth(text)) / 2, h / 2);
        }
        boolean stale = bitmap == null || bitmapPage != page || bitmapScale < wanted * 0.98 || bitmapScale > wanted * 2.5;
        if (stale && !rendering && !closed) request(wanted);
    }

    private void request(double wanted) {
        rendering = true;
        int forPage = page;
        int forGeneration = generation;
        double scale = Math.max(0.05, wanted);
        worker.execute(() -> {
            BufferedImage img = null;
            String problem = null;
            try {
                if (!closed) img = pages.render(forPage, scale, () -> closed || forGeneration != generation);
            } catch (IOException e) {
                problem = e.getMessage();
            }
            BufferedImage result = img;
            String message = problem;
            javax.swing.SwingUtilities.invokeLater(() -> finished(forPage, forGeneration, scale, result, message));
        });
    }

    private void finished(int forPage, int forGeneration, double scale, BufferedImage img, String problem) {
        rendering = false;
        if (closed) return;
        if (forGeneration != generation || forPage != page) {
            changed.run(); // another page was asked for meanwhile
            return;
        }
        if (problem != null && !problem.equals("Cancelled")) {
            problems.accept(problem);
            return;
        }
        if (img == null) {
            // No such page: the count was not known, so the guess was wrong
            if (page > 0) {
                problems.accept("There is no page " + (page + 1));
                page--;
                generation++;
                changed.run();
            }
            return;
        }
        bitmap = img;
        bitmapPage = forPage;
        double[] known = null;
        try {
            known = pages.size(forPage);
        } catch (IOException e) {
            // Use the size of the picture instead
        }
        if (known != null) {
            width = known[0];
            height = known[1];
            bitmapScale = img.getWidth() / width;
        } else {
            // The drawing program honored the resolution asked for, so the size in points follows from the picture
            width = img.getWidth() / scale;
            height = img.getHeight() / scale;
            bitmapScale = scale;
        }
        changed.run();
    }

    @Override
    public void close() {
        closed = true;
        generation++;
        // Closing waits its turn behind a drawing in progress, so the library is never used from two threads at once
        worker.execute(pages::close);
    }
}
