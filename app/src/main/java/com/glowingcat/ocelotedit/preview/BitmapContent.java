/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** A bitmap image. */
final class BitmapContent implements Content {

    private final BufferedImage image;
    /** The size the image has in the file when it was read at a reduced size, so that 100% means the real pixels. */
    private final double width;
    private final double height;

    BitmapContent(BufferedImage image, int storedWidth, int storedHeight) {
        this.image = image;
        this.width = storedWidth;
        this.height = storedHeight;
    }

    @Override public double width() { return width; }
    @Override public double height() { return height; }
    @Override public boolean transparent() { return image.getColorModel().hasAlpha(); }

    @Override
    public void paint(Graphics2D g, double scale, double device) {
        double shown = scale * device;
        // Magnified pixels stay square and sharp; shrunk or slightly enlarged images are smoothed
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, shown >= 2.0
                ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(image, 0, 0, (int) Math.round(width * scale), (int) Math.round(height * scale), null);
    }
}
