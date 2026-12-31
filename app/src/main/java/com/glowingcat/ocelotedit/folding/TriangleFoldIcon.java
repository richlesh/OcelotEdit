/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.fife.ui.rtextarea.FoldIndicatorIcon;

import java.awt.*;
import java.awt.geom.Path2D;
import javax.swing.*;

/** A small triangle for the gutter: pointing right when the block is collapsed, down when it is open. */
final class TriangleFoldIcon extends FoldIndicatorIcon {

    private static final int SIZE = 12;

    TriangleFoldIcon(boolean collapsed) {
        super(collapsed);
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color color = c instanceof org.fife.ui.rtextarea.Gutter gutter
                    ? (isArmed() ? gutter.getFoldIndicatorArmedForeground() : gutter.getFoldIndicatorForeground())
                    : UIManager.getColor("Label.foreground");
            g2.setColor(color != null ? color : Color.GRAY);
            Path2D.Float tri = new Path2D.Float();
            if (isCollapsed()) {
                tri.moveTo(x + 4, y + 2);
                tri.lineTo(x + 9, y + 6);
                tri.lineTo(x + 4, y + 10);
            } else {
                tri.moveTo(x + 2, y + 4);
                tri.lineTo(x + 10, y + 4);
                tri.lineTo(x + 6, y + 9);
            }
            tri.closePath();
            g2.fill(tri);
        } finally {
            g2.dispose();
        }
    }

    @Override public int getIconWidth() { return SIZE; }
    @Override public int getIconHeight() { return SIZE; }
}
