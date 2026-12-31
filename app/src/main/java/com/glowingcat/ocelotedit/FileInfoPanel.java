/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;
import java.text.DecimalFormat;

/** Fills the editor area when no file is open. */
final class FileInfoPanel extends JPanel {

    private final JLabel title = new JLabel();
    private final JLabel details = new JLabel();

    FileInfoPanel() {
        super(new GridBagLayout());
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        details.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(title);
        box.add(Box.createVerticalStrut(10));
        box.add(details);
        add(box);
        showNothing();
    }

    void showNothing() {
        title.setText("No file open");
        details.setText("<html><div style='text-align:center'>Use File &gt; Open or File &gt; New, or drop files on this window.</div></html>");
    }

    static String size(long bytes) {
        if (bytes < 1024) return bytes + (bytes == 1 ? " byte" : " bytes");
        String[] units = {"KB", "MB", "GB", "TB"};
        double v = bytes;
        int u = -1;
        do {
            v /= 1024;
            u++;
        } while (v >= 1024 && u < units.length - 1);
        return new DecimalFormat("#,##0.#").format(v) + " " + units[u];
    }
}
