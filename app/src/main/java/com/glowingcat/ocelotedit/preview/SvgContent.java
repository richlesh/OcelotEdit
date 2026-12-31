/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.view.FloatSize;
import com.github.weisj.jsvg.view.ViewBox;

import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** An SVG drawing, drawn again at every zoom so it stays sharp. */
final class SvgContent implements Content {

    private final SVGDocument doc;
    private final double width;
    private final double height;

    SvgContent(SVGDocument doc) {
        this.doc = doc;
        FloatSize size = doc.size();
        // A drawing with no size at all gets a default, so it can still be shown
        this.width = size.width > 0 && Float.isFinite(size.width) ? size.width : 300;
        this.height = size.height > 0 && Float.isFinite(size.height) ? size.height : 150;
    }

    @Override public double width() { return width; }
    @Override public double height() { return height; }
    @Override public boolean transparent() { return true; }
    @Override public double maxFitScale() { return 4.0; }

    @Override
    public void paint(Graphics2D g, double scale, double device) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        doc.render(null, g, new ViewBox(0, 0, (float) (width * scale), (float) (height * scale)));
    }
}
