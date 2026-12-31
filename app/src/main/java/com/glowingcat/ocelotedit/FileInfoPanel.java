/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Stands in the editor area until the text and hex editors exist: shows what is known about
 * the selected file, or a hint when nothing is open.
 */
final class FileInfoPanel extends JPanel {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy/MM/dd hh:mm a", Locale.US);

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
        show(null);
    }

    void show(File file) {
        if (file == null) {
            title.setText("No file open");
            details.setText("<html><div style='text-align:center'>Use File &gt; Open, or drop files on this window.</div></html>");
            return;
        }
        String modified = Instant.ofEpochMilli(file.lastModified()).atZone(ZoneId.systemDefault()).format(WHEN);
        title.setText(file.getName());
        details.setText("<html><div style='text-align:center'>" + escape(file.getAbsolutePath()) + "<br>"
                + size(file.length()) + " &middot; modified " + modified + "<br><br>"
                + "<i>The text and hex editors arrive in the next phases.</i></div></html>");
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

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
