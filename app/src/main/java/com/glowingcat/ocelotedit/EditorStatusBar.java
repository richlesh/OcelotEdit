/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.hex.HexFormat;
import com.glowingcat.ocelotedit.hex.HexTextEncoding;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The strip under the editor tabs: caret position, syntax mode, character encoding, line
 * endings, document or selection counts, and when the file was last saved.
 */
public class EditorStatusBar extends JPanel {

    /** What the window does when the user picks something from one of the pop-up menus. */
    interface Listener {
        void syntaxChosen(String syntaxStyle);
        void encodingChosen(TextEncoding encoding);
        void lineEndingChosen(String lineEnding);

        /** Hex mode: a character set was chosen for the text column. */
        default void hexEncodingChosen(HexTextEncoding encoding) { }

        /** Hex mode: the Insert/Overwrite button was clicked. */
        default void insertModeToggled() { }
    }

    static final Map<String, String> LINE_ENDINGS = new LinkedHashMap<>();
    static {
        LINE_ENDINGS.put(FileText.LF, "Unix (LF)");
        LINE_ENDINGS.put(FileText.CR, "Legacy Mac (CR)");
        LINE_ENDINGS.put(FileText.CRLF, "Windows (CRLF)");
    }

    private static final DateTimeFormatter SAVED_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd hh:mm a", Locale.US);

    private final Listener listener;
    private final JLabel position = new JLabel();
    private final JButton syntaxButton = new JButton();
    private final JButton encodingButton = new JButton();
    private final JButton lineEndingButton = new JButton();
    private final JLabel counts = new JLabel();
    private final JLabel saved = new JLabel();
    private final JLabel lsp = new JLabel();
    private final DocumentIcon icon = new DocumentIcon();
    private final java.util.List<JComponent> separators = new java.util.ArrayList<>();

    private String syntax;
    private TextEncoding encoding;
    private boolean hexMode;
    private HexTextEncoding hexEncoding;
    private final Dimension textModePositionSize;
    private String lineEnding;
    private Color foreground = Color.DARK_GRAY;
    private Color border = Color.LIGHT_GRAY;

    EditorStatusBar(Listener listener) {
        super(new FlowLayout(FlowLayout.LEFT, 6, 2));
        this.listener = listener;
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, border));

        position.setPreferredSize(new Dimension(
                position.getFontMetrics(position.getFont()).stringWidth("L: 99999  C: 999") + 4, 18));
        position.setToolTipText("Line and character of the insertion point, or of the end of the selection");
        textModePositionSize = position.getPreferredSize();
        counts.setIcon(icon);
        counts.setIconTextGap(6);
        saved.setToolTipText("When this file was last saved");

        for (JButton b : new JButton[]{syntaxButton, encodingButton, lineEndingButton}) {
            b.setFocusable(false);
            b.setContentAreaFilled(false);
            b.setBorder(BorderFactory.createEmptyBorder(1, 6, 1, 6));
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        syntaxButton.setToolTipText("Syntax highlighting mode");
        encodingButton.setToolTipText("Character encoding used when the file is saved");
        lineEndingButton.setToolTipText("Line endings used when the file is saved");
        syntaxButton.addActionListener(e -> { if (!hexMode) showSyntaxMenu(); });
        encodingButton.addActionListener(e -> { if (hexMode) showHexEncodingMenu(); else showEncodingMenu(); });
        lineEndingButton.addActionListener(e -> { if (hexMode) listener.insertModeToggled(); else showLineEndingMenu(); });

        add(position);
        add(separator());
        add(syntaxButton);
        add(separator());
        add(encodingButton);
        add(separator());
        add(lineEndingButton);
        add(separator());
        add(counts);
        add(separator());
        add(saved);
        add(lsp);
        lsp.setToolTipText("Language server for this file");
        clear();
    }

    private JComponent separator() {
        JSeparator s = new JSeparator(SwingConstants.VERTICAL);
        s.setPreferredSize(new Dimension(2, 16));
        separators.add(s);
        return s;
    }

    // ---------------------------------------------------------------- values

    String positionText() { return position.getText(); }
    String syntaxText() { return syntaxButton.getText(); }
    String encodingText() { return encodingButton.getText(); }
    String lineEndingText() { return lineEndingButton.getText(); }
    String countsText() { return counts.getText(); }
    String savedText() { return saved.getText(); }
    boolean syntaxButtonEnabled() { return syntaxButton.isEnabled(); }

    String lspText() { return lsp.getText(); }

    /** Language-server status (server name and problem counts, or a hint); blank hides it. */
    void setLsp(String text) {
        lsp.setText(text == null || text.isBlank() ? "" : "\u2502  " + text);
    }

    void setPosition(int line, int column) {
        position.setText("L: " + line + "  C: " + column);
    }

    void setSyntax(String syntaxStyle) {
        syntax = syntaxStyle;
        syntaxButton.setText(Syntaxes.nameOf(syntaxStyle) + " \u25BE");
    }

    void setEncoding(TextEncoding enc) {
        encoding = enc;
        encodingButton.setText(enc.label() + " \u25BE");
    }

    void setLineEnding(String eol) {
        lineEnding = eol;
        lineEndingButton.setText(LINE_ENDINGS.getOrDefault(eol, "Unix (LF)") + " \u25BE");
    }

    /** Shows counts for the selection (reversed icon) or, when there is none, for the whole document. */
    void setCounts(boolean selection, long chars, long words, long lines) {
        icon.reversed = selection;
        counts.setText(String.format(Locale.US, "%,d chars  %,d words  %,d lines", chars, words, lines));
        counts.setToolTipText(selection ? "Counts for the selection" : "Counts for the whole document");
        counts.repaint();
    }

    /** The time the file was last saved, or null for a document that has not been saved. */
    void setSaved(Long millis) {
        if (millis == null || millis <= 0) {
            saved.setText("Saved: not yet");
            return;
        }
        String when = SAVED_FORMAT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
        saved.setText("Saved: " + when.replace("AM", "am").replace("PM", "pm"));
    }

    boolean isHexMode() { return hexMode; }

    /**
     * Switches the bar between showing a text file (line and column, mode, encoding, line ending) and a file in
     * the hex editor (offset, "Hex", the text column's character set, Insert or Overwrite).
     */
    void setHexMode(boolean on) {
        if (hexMode == on) return;
        hexMode = on;
        position.setPreferredSize(on ? null : textModePositionSize);
        syntaxButton.setToolTipText(on ? "This file is shown as bytes" : "Syntax highlighting mode");
        encodingButton.setToolTipText(on ? "Character set of the text column" : "Character encoding used when the file is saved");
        lineEndingButton.setToolTipText(on ? "Click to switch between overwriting and inserting bytes (the Insert key does the same)"
                : "Line endings used when the file is saved");
        if (on) {
            syntaxButton.setText("Hex");
            syntaxButton.setEnabled(false);
        }
        revalidate();
        repaint();
    }

    void setHexOffset(long offset) {
        position.setText(String.format(Locale.US, "Offset: 0x%s (%,d)",
                HexFormat.offsetHex(offset, HexFormat.offsetDigits(offset), true), offset));
    }

    void setHexEncoding(HexTextEncoding enc) {
        hexEncoding = enc;
        encodingButton.setText(enc.label() + " \u25BE");
    }

    void setInsertMode(boolean insert) {
        lineEndingButton.setText(insert ? "Insert" : "Overwrite");
    }

    /** The selection's size in bytes, or when nothing is selected the size of the whole file. */
    void setHexCounts(long selectionBytes, long size) {
        icon.reversed = selectionBytes > 0;
        counts.setText(selectionBytes > 0
                ? String.format(Locale.US, "%,d of %,d bytes selected", selectionBytes, size)
                : String.format(Locale.US, "%,d bytes", size));
        counts.setToolTipText(selectionBytes > 0 ? "Size of the selection" : "Size of the file");
        counts.repaint();
    }

    private void showHexEncodingMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (HexTextEncoding enc : HexTextEncoding.choices()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(enc.label(), enc.equals(hexEncoding));
            item.addActionListener(a -> listener.hexEncodingChosen(enc));
            menu.add(item);
        }
        show(menu, encodingButton);
    }

    /** Blank display for a window with no tab open. */
    void clear() {
        setHexMode(false);
        position.setText("");
        syntaxButton.setText("");
        encodingButton.setText("");
        lineEndingButton.setText("");
        counts.setText("");
        saved.setText("");
        syntax = null;
        encoding = null;
        lineEnding = null;
        syntaxButton.setEnabled(false);
        encodingButton.setEnabled(false);
        lineEndingButton.setEnabled(false);
    }

    void enableChoices() {
        syntaxButton.setEnabled(!hexMode);
        encodingButton.setEnabled(true);
        lineEndingButton.setEnabled(true);
    }

    void applyTheme(Color background, Color text, Color borderColor) {
        foreground = text;
        border = borderColor;
        setBackground(background);
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, borderColor));
        icon.color = text;
        icon.background = background;
        for (JComponent c : new JComponent[]{position, counts, saved, syntaxButton, encodingButton, lineEndingButton}) {
            c.setForeground(text);
        }
        for (JComponent s : separators) s.setForeground(borderColor);
        repaint();
    }

    // ---------------------------------------------------------------- pop-up menus

    private void show(JPopupMenu menu, Component anchor) {
        menu.show(anchor, 0, -menu.getPreferredSize().height);
    }

    /** A scrolling list rather than a menu: there are dozens of modes and a menu would not fit on the screen. */
    private void showSyntaxMenu() {
        java.util.List<String> styles = new java.util.ArrayList<>(Syntaxes.NAMES.keySet());
        JList<String> list = new JList<>(Syntaxes.NAMES.values().toArray(new String[0]));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int current = styles.indexOf(syntax);
        if (current >= 0) list.setSelectedIndex(current);
        list.setVisibleRowCount(Math.min(16, styles.size()));
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JPopupMenu menu = new JPopupMenu();
        menu.add(scroll);
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseReleased(java.awt.event.MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) {
                    menu.setVisible(false);
                    listener.syntaxChosen(styles.get(i));
                }
            }
        });
        show(menu, syntaxButton);
        if (current >= 0) list.ensureIndexIsVisible(current);
    }

    private void showEncodingMenu() {
        JPopupMenu menu = new JPopupMenu();
        boolean found = false;
        for (TextEncoding enc : TextEncoding.choices()) {
            boolean current = enc.equals(encoding);
            found |= current;
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(enc.label(), current);
            item.addActionListener(a -> listener.encodingChosen(enc));
            menu.add(item);
        }
        if (!found && encoding != null) {
            menu.insert(new JRadioButtonMenuItem(encoding.label(), true), 0);
        }
        show(menu, encodingButton);
    }

    private void showLineEndingMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (Map.Entry<String, String> e : LINE_ENDINGS.entrySet()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(e.getValue(), e.getKey().equals(lineEnding));
            item.addActionListener(a -> listener.lineEndingChosen(e.getKey()));
            menu.add(item);
        }
        show(menu, lineEndingButton);
    }

    // ---------------------------------------------------------------- icon

    /**
     * A drawn document page. The plain version is an outline; the reversed one is a solid page with
     * the corner fold and text lines cut out, and stands for the selection.
     */
    private static class DocumentIcon implements Icon {
        boolean reversed;
        Color color = Color.DARK_GRAY;
        Color background = Color.WHITE;

        @Override public int getIconWidth() { return 13; }
        @Override public int getIconHeight() { return 16; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            Path2D page = new Path2D.Double();
            page.moveTo(1, 1);
            page.lineTo(8, 1);
            page.lineTo(12, 5);
            page.lineTo(12, 15);
            page.lineTo(1, 15);
            page.closePath();
            Path2D fold = new Path2D.Double();
            fold.moveTo(8, 1);
            fold.lineTo(8, 5);
            fold.lineTo(12, 5);
            g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (reversed) {
                g2.setColor(color);
                g2.fill(page);
                g2.setColor(background);
                g2.draw(fold);
            } else {
                g2.setColor(color);
                g2.draw(page);
                g2.draw(fold);
            }
            g2.setColor(reversed ? background : color);
            g2.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(3, 8, 10, 8);
            g2.drawLine(3, 10, 10, 10);
            g2.drawLine(3, 12, 8, 12);
            g2.dispose();
        }
    }
}
