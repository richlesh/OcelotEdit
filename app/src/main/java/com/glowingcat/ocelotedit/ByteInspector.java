/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.hex.ByteValues;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/** A small window beside the hex editor that shows the bytes at the caret as numbers. */
final class ByteInspector extends JDialog {

    private static final String[] COLUMNS = {"Type", "Little-endian", "Big-endian"};

    private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JLabel header = new JLabel(" ");

    ByteInspector(JFrame owner) {
        super(owner, "Byte Inspector", false);
        JTable table = new JTable(model);
        table.setFillsViewportHeight(true);
        table.setRowSelectionAllowed(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(120);
        table.getColumnModel().getColumn(1).setPreferredWidth(170);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
        header.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        add(header, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        setSize(520, 380);
        setLocationRelativeTo(owner);
    }

    /** Shows the bytes that start at {@code offset}; null bytes means there is no hex editor to look at. */
    void show(byte[] bytes, long offset, long length) {
        model.setRowCount(0);
        if (bytes == null) {
            header.setText("Show a file in the hex editor to inspect its bytes.");
            return;
        }
        if (bytes.length == 0) {
            header.setText("The caret is at the end of the file (" + String.format("%,d", length) + " bytes).");
            return;
        }
        StringBuilder sb = new StringBuilder("Offset " + String.format("%,d", offset) + " (0x" + Long.toHexString(offset).toUpperCase() + "):");
        for (byte b : bytes) sb.append(String.format(" %02X", b & 0xFF));
        header.setText(sb.toString());
        List<ByteValues.Row> rows = ByteValues.describe(bytes);
        for (ByteValues.Row r : rows) model.addRow(new Object[]{r.type(), r.little(), r.big()});
    }

    /** The rows as shown, for tests: type, little-endian, big-endian. */
    String cell(int row, int column) { return (String) model.getValueAt(row, column); }

    int rowCount() { return model.getRowCount(); }

    String headerText() { return header.getText(); }
}
