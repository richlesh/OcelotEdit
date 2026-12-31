/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.awt.Graphics2D;

/** Something a {@link ZoomPane} can show: a picture, a drawing or a page. */
interface Content {

    /** Width at 100%, in pixels (points for pages and SVG user units). */
    double width();

    /** Height at 100%. */
    double height();

    /**
     * Draws the content with its top-left corner at the origin of {@code g}.
     *
     * @param scale  how much bigger than 100% to draw it
     * @param device screen pixels per logical pixel (2 on a high-density display)
     */
    void paint(Graphics2D g, double scale, double device);

    /** True if parts can be see-through, so a checkerboard is drawn behind it. */
    default boolean transparent() { return false; }

    /** True for a sheet of paper, which gets a shadow and a white background. */
    default boolean isPaper() { return false; }

    /** The largest scale "fit" chooses: small bitmaps are not blown up, drawings and pages may be. */
    default double maxFitScale() { return 1.0; }

    default void close() { }
}
