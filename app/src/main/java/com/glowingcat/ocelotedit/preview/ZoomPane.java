/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;

/**
 * Shows a {@link Content} at a zoom the user chooses, centered when it is smaller than the window and
 * scrollable when it is larger. The mouse wheel with Control (Command on a Mac) zooms around the pointer, and
 * dragging pans.
 */
final class ZoomPane extends JComponent implements Scrollable {

    /** How the zoom is chosen. */
    enum Mode { FIT, ACTUAL, CUSTOM }

    static final double[] STEPS = {0.05, 0.1, 0.15, 0.2, 0.25, 0.33, 0.5, 0.67, 0.75, 1, 1.25, 1.5, 2, 3, 4, 6, 8, 12, 16, 24, 32};
    static final double MIN_SCALE = 0.02;
    static final double MAX_SCALE = 32;
    private static final int MARGIN = 12;

    private Content content;
    private Mode mode = Mode.FIT;
    private double scale = 1.0;
    private Runnable zoomListener = () -> { };
    private Point dragStart;
    private Point viewStart;

    ZoomPane() {
        setOpaque(true);
        setFocusable(true);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                dragStart = e.getLocationOnScreen();
                JViewport vp = viewport();
                viewStart = vp == null ? null : vp.getViewPosition();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                JViewport vp = viewport();
                if (vp == null || dragStart == null || viewStart == null) return;
                Point now = e.getLocationOnScreen();
                Dimension view = vp.getViewSize();
                Dimension extent = vp.getExtentSize();
                int x = Math.max(0, Math.min(viewStart.x - (now.x - dragStart.x), Math.max(0, view.width - extent.width)));
                int y = Math.max(0, Math.min(viewStart.y - (now.y - dragStart.y), Math.max(0, view.height - extent.height)));
                vp.setViewPosition(new Point(x, y));
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                boolean zoom = e.isControlDown() || e.isMetaDown();
                if (!zoom) {
                    // Scrolling is the scroll pane's job
                    Container parent = getParent();
                    if (parent != null) parent.dispatchEvent(SwingUtilities.convertMouseEvent(ZoomPane.this, e, parent));
                    return;
                }
                double factor = Math.pow(1.1, -e.getPreciseWheelRotation() * 2);
                zoomAround(e.getPoint(), scale * factor);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (mode == Mode.FIT) refit();
            }
        });
    }

    // ---------------------------------------------------------------- state

    Mode mode() { return mode; }
    double scale() { return scale; }
    Content content() { return content; }

    /** Called after every change of zoom. */
    void onZoomChanged(Runnable r) { this.zoomListener = r; }

    /** Shows content; the zoom mode stays as it was, and a custom zoom stays too. */
    void setContent(Content c) {
        this.content = c;
        if (mode == Mode.FIT) scale = fitScale();
        else if (mode == Mode.ACTUAL) scale = 1.0;
        revalidate();
        repaint();
        zoomListener.run();
    }

    /** The content changed size or picture: lay it out again. */
    void contentChanged() {
        if (mode == Mode.FIT) scale = fitScale();
        revalidate();
        repaint();
        zoomListener.run();
    }

    // ---------------------------------------------------------------- zooming

    void zoomFit() {
        mode = Mode.FIT;
        scale = fitScale();
        applyZoom();
    }

    void zoomActual() {
        mode = Mode.ACTUAL;
        scale = 1.0;
        applyZoom();
    }

    void zoomIn() {
        for (double s : STEPS) {
            if (s > scale * 1.001) {
                setScale(s);
                return;
            }
        }
        setScale(MAX_SCALE);
    }

    void zoomOut() {
        for (int i = STEPS.length - 1; i >= 0; i--) {
            if (STEPS[i] < scale * 0.999) {
                setScale(STEPS[i]);
                return;
            }
        }
        setScale(MIN_SCALE);
    }

    void setScale(double s) {
        Point center = viewCenter();
        mode = Mode.CUSTOM;
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
        applyZoom();
        if (center != null) keepCenter(center);
    }

    private void zoomAround(Point at, double newScale) {
        double old = scale;
        JViewport vp = viewport();
        Point view = vp == null ? new Point() : vp.getViewPosition();
        Point offset = new Point(at.x - view.x, at.y - view.y);
        mode = Mode.CUSTOM;
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, newScale));
        if (scale == old) return;
        applyZoom();
        // Keep the point under the pointer where it was
        double ratio = scale / old;
        int x = (int) Math.round(at.x * ratio) - offset.x;
        int y = (int) Math.round(at.y * ratio) - offset.y;
        SwingUtilities.invokeLater(() -> {
            JViewport v = viewport();
            if (v != null) v.setViewPosition(clampView(v, new Point(x, y)));
        });
    }

    private void applyZoom() {
        revalidate();
        repaint();
        zoomListener.run();
    }

    private void refit() {
        double fit = fitScale();
        if (Math.abs(fit - scale) > 1e-6) {
            scale = fit;
            revalidate();
            repaint();
            zoomListener.run();
        }
    }

    private double fitScale() {
        if (content == null) return 1.0;
        Dimension avail = available();
        double w = Math.max(1, content.width());
        double h = Math.max(1, content.height());
        double fit = Math.min((avail.width - 2.0 * MARGIN) / w, (avail.height - 2.0 * MARGIN) / h);
        return Math.max(MIN_SCALE, Math.min(fit, content.maxFitScale()));
    }

    private Dimension available() {
        JViewport vp = viewport();
        if (vp != null && vp.getExtentSize().width > 0) return vp.getExtentSize();
        return getWidth() > 0 ? getSize() : new Dimension(400, 400);
    }

    private JViewport viewport() {
        return (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this);
    }

    private Point viewCenter() {
        JViewport vp = viewport();
        if (vp == null || content == null) return null;
        Point p = vp.getViewPosition();
        Dimension e = vp.getExtentSize();
        return new Point((int) ((p.x + e.width / 2) / scale), (int) ((p.y + e.height / 2) / scale));
    }

    /** Scrolls so the content point {@code c} (in unscaled units) is in the middle again. */
    private void keepCenter(Point c) {
        SwingUtilities.invokeLater(() -> {
            JViewport vp = viewport();
            if (vp == null) return;
            Dimension e = vp.getExtentSize();
            vp.setViewPosition(clampView(vp, new Point((int) (c.x * scale) - e.width / 2, (int) (c.y * scale) - e.height / 2)));
        });
    }

    private Point clampView(JViewport vp, Point p) {
        Dimension view = vp.getViewSize();
        Dimension extent = vp.getExtentSize();
        return new Point(Math.max(0, Math.min(p.x, Math.max(0, view.width - extent.width))),
                Math.max(0, Math.min(p.y, Math.max(0, view.height - extent.height))));
    }

    // ---------------------------------------------------------------- layout and drawing

    @Override
    public Dimension getPreferredSize() {
        if (content == null) return new Dimension(100, 100);
        return new Dimension((int) Math.ceil(content.width() * scale) + 2 * MARGIN,
                (int) Math.ceil(content.height() * scale) + 2 * MARGIN);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            Color base = UIManager.getColor("Panel.background");
            boolean dark = base != null && base.getRed() < 128;
            g.setColor(dark ? new Color(0x2B2B2B) : new Color(0xE6E6E6));
            g.fillRect(0, 0, getWidth(), getHeight());
            if (content == null) return;
            int w = (int) Math.round(content.width() * scale);
            int h = (int) Math.round(content.height() * scale);
            int x = Math.max(MARGIN, (getWidth() - w) / 2);
            int y = Math.max(MARGIN, (getHeight() - h) / 2);
            if (content.isPaper()) {
                g.setColor(new Color(0, 0, 0, 60));
                g.fillRect(x + 3, y + 3, w, h);
            } else if (content.transparent()) {
                checkerboard(g, x, y, w, h, dark);
            }
            Graphics2D cg = (Graphics2D) g.create(x, y, Math.max(1, w), Math.max(1, h));
            try {
                AffineTransform dev = cg.getDeviceConfiguration().getDefaultTransform();
                content.paint(cg, scale, dev == null ? 1.0 : dev.getScaleX());
            } finally {
                cg.dispose();
            }
            g.setColor(new Color(0, 0, 0, 50));
            g.drawRect(x - 1, y - 1, w + 1, h + 1);
        } finally {
            g.dispose();
        }
    }

    private static void checkerboard(Graphics2D g, int x, int y, int w, int h, boolean dark) {
        Color a = dark ? new Color(0x4A4A4A) : new Color(0xFFFFFF);
        Color b = dark ? new Color(0x3A3A3A) : new Color(0xD8D8D8);
        Shape oldClip = g.getClip();
        g.clipRect(x, y, w, h);
        int cell = 10;
        for (int cy = 0; cy * cell < h; cy++) {
            for (int cx = 0; cx * cell < w; cx++) {
                g.setColor((cx + cy) % 2 == 0 ? a : b);
                g.fillRect(x + cx * cell, y + cy * cell, cell, cell);
            }
        }
        g.setClip(oldClip);
    }

    // ---------------------------------------------------------------- Scrollable

    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(400, 300); }
    @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }

    @Override
    public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? Math.max(24, r.height - 24) : Math.max(24, r.width - 24);
    }

    /** Content smaller than the window fills it, so it can be centered; larger content scrolls. */
    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport vp && vp.getWidth() > getPreferredSize().width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport vp && vp.getHeight() > getPreferredSize().height;
    }
}
