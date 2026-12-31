/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The hex editor: an offset column, sixteen bytes per row in hex, and the same bytes as text to the
 * right. Rows are drawn on demand from a {@link PieceTable}, so a file of any size scrolls at once.
 * Typing in either column changes the bytes, in overwrite mode or insert mode.
 */
public final class HexView extends JPanel {

    /** Which column has the keyboard. */
    public enum Pane { HEX, TEXT }

    /** What the owner is told about. */
    public interface Listener {
        /** The caret, selection, mode, pane or scroll position changed. */
        default void stateChanged() { }

        /** The bytes changed (an edit, undo or redo). */
        default void edited() { }
    }

    static final int BYTES_PER_ROW = 16;
    /** Selections and clipboard copies are limited to this many bytes. */
    public static final int MAX_COPY = 32 * 1024 * 1024;

    private PieceTable table;
    private HexTextEncoding encoding;
    private boolean upper;
    private boolean insertMode;
    private boolean editable = true;
    private Listener listener = new Listener() { };

    private long caret;
    private long anchor;
    private boolean nibblePending;
    /** True while a burst of typing is going on; every keystroke in it joins one undo step. */
    private boolean typing;
    private char pendingHighSurrogate;
    private Pane pane = Pane.HEX;
    private long firstRow;

    private final Canvas canvas = new Canvas();
    private final JScrollBar scrollBar = new JScrollBar(Adjustable.VERTICAL);
    private boolean updatingScrollBar;
    private double wheelRemainder;

    private Color background = Color.WHITE;
    private Color foreground = Color.BLACK;
    private Color offsetColor = new Color(0x808080);
    private Color selectionColor = new Color(0x6464FF);
    private Color changedColor = new Color(0xD03030);
    private Color headerColor = new Color(0x606060);
    private Color lineColor = new Color(0xD0D0D0);

    public HexView(PieceTable table, HexTextEncoding encoding, boolean upper) {
        super(new BorderLayout());
        this.table = table;
        this.encoding = encoding;
        this.upper = upper;
        add(canvas, BorderLayout.CENTER);
        add(scrollBar, BorderLayout.EAST);
        scrollBar.addAdjustmentListener(e -> {
            if (updatingScrollBar) return;
            firstRow = e.getValue();
            canvas.repaint();
            listener.stateChanged();
        });
        canvas.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                syncScrollBar();
            }
        });
        syncScrollBar();
    }

    // ================================================================ configuration

    public void setListener(Listener l) { this.listener = l == null ? new Listener() { } : l; }

    public PieceTable table() { return table; }

    /** Shows a different table, with the caret at the start. */
    public void setTable(PieceTable t) {
        this.table = t;
        caret = 0;
        anchor = 0;
        nibblePending = false;
        typing = false;
        firstRow = 0;
        syncScrollBar();
        canvas.repaint();
        listener.stateChanged();
    }

    /** The table's content was replaced under the view (after a save): keep the place if it still exists. */
    public void contentReplaced() {
        caret = Math.min(caret, table.length());
        anchor = Math.min(anchor, table.length());
        nibblePending = false;
        typing = false;
        syncScrollBar();
        canvas.repaint();
        listener.stateChanged();
    }

    public void setAppearance(Font font, Color background, Color foreground, Color offsetColor, Color selection,
                              Color changed, Color header, Color line) {
        canvas.setFont(font);
        this.background = background;
        this.foreground = foreground;
        this.offsetColor = offsetColor;
        this.selectionColor = selection;
        this.changedColor = changed;
        this.headerColor = header;
        this.lineColor = line;
        canvas.setBackground(background);
        canvas.revalidate();
        syncScrollBar();
        canvas.repaint();
    }

    public void setUpperCase(boolean upper) {
        this.upper = upper;
        canvas.repaint();
    }

    public HexTextEncoding textEncoding() { return encoding; }

    public void setTextEncoding(HexTextEncoding e) {
        this.encoding = e;
        pendingHighSurrogate = 0;
        canvas.repaint();
        listener.stateChanged();
    }

    public boolean isInsertMode() { return insertMode; }

    public void setInsertMode(boolean insert) {
        if (insert == insertMode) return;
        insertMode = insert;
        nibblePending = false;
        canvas.repaint();
        listener.stateChanged();
    }

    public boolean isEditable() { return editable; }

    /** Turns editing off, for example while a search runs. */
    public void setEditable(boolean editable) { this.editable = editable; }

    public Pane pane() { return pane; }

    public void setPane(Pane p) {
        if (p == pane) return;
        pane = p;
        nibblePending = false;
        pendingHighSurrogate = 0;
        canvas.repaint();
        listener.stateChanged();
    }

    /** The component that takes keyboard focus. */
    public JComponent focusTarget() { return canvas; }

    /** Horizontal position, in the drawing surface, of the middle of the hex digits of byte {@code i} of a row. */
    int hexColumnX(int i) { return hexX() + hexChar(i) * charWidth() + charWidth(); }

    /** Horizontal position of the middle of the text cell of byte {@code i} of a row. */
    int textColumnX(int i) { return textX() + i * charWidth() + charWidth() / 2; }

    /** Vertical position of the middle of a screen row, counted from the first visible row. */
    int rowCenterY(int screenRow) { return headerHeight() + screenRow * rowHeight() + rowHeight() / 2; }

    /** The drawing surface, for tests that paint it or send it events. */
    JComponent canvas() { return canvas; }

    // ================================================================ state

    public long caret() { return caret; }
    public long selectionStart() { return Math.min(anchor, caret); }
    public long selectionEnd() { return Math.max(anchor, caret); }
    public boolean hasSelection() { return anchor != caret; }
    public boolean isNibblePending() { return nibblePending; }

    /** The first row shown. */
    public long firstRow() { return firstRow; }

    /** Number of rows, counting the empty one after the last byte where the caret can go. */
    public long rowCount() { return table.length() / BYTES_PER_ROW + 1; }

    public int visibleRows() {
        return Math.max(1, (canvas.getHeight() - headerHeight()) / rowHeight());
    }

    private int rowHeight() {
        return canvas.getFontMetrics(canvas.getFont()).getHeight() + 2;
    }

    private int headerHeight() {
        return rowHeight() + 4;
    }

    private int charWidth() {
        return Math.max(1, canvas.getFontMetrics(canvas.getFont()).charWidth('0'));
    }

    /** The last row is allowed at the bottom of the window, not the top. */
    private long maxFirstRow() {
        return Math.max(0, rowCount() - visibleRows());
    }

    public void setFirstRow(long row) {
        firstRow = Math.max(0, Math.min(row, maxFirstRow()));
        syncScrollBar();
        canvas.repaint();
        listener.stateChanged();
    }

    /** Scrolls the least that shows the byte at {@code offset}. */
    public void ensureVisible(long offset) {
        long row = offset / BYTES_PER_ROW;
        int visible = visibleRows();
        if (row < firstRow) setFirstRow(row);
        else if (row >= firstRow + visible) setFirstRow(row - visible + 1);
    }

    private void syncScrollBar() {
        updatingScrollBar = true;
        try {
            long rows = rowCount();
            int extent = visibleRows();
            int max = (int) Math.min(Integer.MAX_VALUE, rows);
            long clamped = Math.max(0, Math.min(firstRow, maxFirstRow()));
            firstRow = clamped;
            scrollBar.setValues((int) clamped, Math.min(extent, max), 0, max);
            scrollBar.setUnitIncrement(1);
            scrollBar.setBlockIncrement(Math.max(1, extent - 1));
        } finally {
            updatingScrollBar = false;
        }
    }

    // ================================================================ moving and selecting

    /** Puts the caret at {@code offset}, extending the selection if asked. Ends any typing burst. */
    public void moveCaret(long offset, boolean extend) {
        long target = Math.max(0, Math.min(offset, table.length()));
        caret = target;
        if (!extend) anchor = target;
        nibblePending = false;
        endTyping();
        ensureVisible(target);
        canvas.repaint();
        listener.stateChanged();
    }

    /** Moves the caret to {@code offset} and drops any selection. */
    public void goTo(long offset) {
        moveCaret(offset, false);
    }

    /** Selects {@code length} bytes starting at {@code start}, showing them. */
    public void select(long start, long length) {
        long s = Math.max(0, Math.min(start, table.length()));
        long e = Math.max(s, Math.min(s + length, table.length()));
        anchor = s;
        caret = e;
        nibblePending = false;
        endTyping();
        ensureVisible(s);
        canvas.repaint();
        listener.stateChanged();
    }

    public void selectAll() {
        anchor = 0;
        caret = table.length();
        nibblePending = false;
        endTyping();
        canvas.repaint();
        listener.stateChanged();
    }

    private void endTyping() {
        typing = false;
        pendingHighSurrogate = 0;
        table.breakJoin();
    }

    // ================================================================ editing

    private boolean ensureEditable() {
        if (editable) return true;
        Toolkit.getDefaultToolkit().beep();
        return false;
    }

    private void afterEdit() {
        syncScrollBar();
        ensureVisible(caret);
        canvas.repaint();
        listener.edited();
        listener.stateChanged();
    }

    /** Removes the selection and puts the caret where it was. Does not repaint. */
    private void removeSelection() {
        long s = selectionStart();
        table.delete(s, selectionEnd() - s, false);
        caret = s;
        anchor = s;
    }

    /** One hex digit typed: the first sets the high half of a byte, the second the low half and moves on. */
    public void typeHexDigit(int digit) {
        if (!ensureEditable() || digit < 0 || digit > 15) return;
        if (hasSelection() && !nibblePending) {
            if (insertMode) removeSelection();
            else {
                caret = selectionStart();
                anchor = caret;
            }
            typing = false;
            table.breakJoin();
        }
        long len = table.length();
        boolean join = typing;
        if (!nibblePending) {
            if (insertMode || caret >= len) {
                table.insert(caret, new byte[]{(byte) (digit << 4)}, join);
            } else {
                int old = table.get(caret);
                table.overwrite(caret, new byte[]{(byte) (digit << 4 | (old & 0x0F))}, join);
            }
            nibblePending = true;
        } else {
            int old = table.get(caret);
            table.overwrite(caret, new byte[]{(byte) ((old & 0xF0) | digit)}, true);
            nibblePending = false;
            caret++;
            anchor = caret;
        }
        typing = true;
        afterEdit();
    }

    /** A typed character in the text column: its bytes replace the ones under the caret, or are inserted. */
    public void typeText(int codePoint) {
        if (!ensureEditable()) return;
        byte[] data = encoding.encode(codePoint);
        if (data == null) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        if (hasSelection()) {
            if (insertMode) removeSelection();
            else {
                caret = selectionStart();
                anchor = caret;
            }
            typing = false;
            table.breakJoin();
        }
        long len = table.length();
        long replace = insertMode ? 0 : Math.min(data.length, len - caret);
        table.replace(caret, replace, data, typing);
        caret += data.length;
        anchor = caret;
        typing = true;
        afterEdit();
    }

    public void deleteForward() {
        if (!ensureEditable()) return;
        endTyping();
        nibblePending = false;
        if (hasSelection()) removeSelection();
        else if (caret < table.length()) table.delete(caret, 1, false);
        else return;
        afterEdit();
    }

    public void deleteBackward() {
        if (!ensureEditable()) return;
        endTyping();
        nibblePending = false;
        if (hasSelection()) {
            removeSelection();
        } else if (caret > 0) {
            table.delete(caret - 1, 1, false);
            caret--;
            anchor = caret;
        } else {
            return;
        }
        afterEdit();
    }

    /** Puts bytes at the caret: in place of the selection, or inserted, or over the bytes that follow in overwrite mode. */
    public void insertBytes(byte[] data) {
        if (!ensureEditable() || data.length == 0) return;
        endTyping();
        nibblePending = false;
        long start;
        long replace;
        if (hasSelection()) {
            start = selectionStart();
            replace = selectionEnd() - start;
        } else {
            start = caret;
            replace = insertMode ? 0 : Math.min(data.length, table.length() - caret);
        }
        table.replace(start, replace, data, false);
        caret = start + data.length;
        anchor = caret;
        afterEdit();
    }

    public boolean canUndo() { return table.canUndo(); }
    public boolean canRedo() { return table.canRedo(); }

    public void undo() {
        long at = table.undo();
        if (at < 0) return;
        afterHistory(at);
    }

    public void redo() {
        long at = table.redo();
        if (at < 0) return;
        afterHistory(at);
    }

    private void afterHistory(long at) {
        caret = Math.min(at, table.length());
        anchor = caret;
        nibblePending = false;
        typing = false;
        afterEdit();
    }

    // ================================================================ clipboard

    /** The selected bytes, or null if nothing is selected or there are more than {@code max}. */
    public byte[] selectedBytes(int max) {
        long n = selectionEnd() - selectionStart();
        if (n <= 0 || n > max) return null;
        byte[] b = new byte[(int) n];
        table.read(selectionStart(), b, 0, b.length);
        return b;
    }

    /** The text the Copy command puts on the clipboard: hex pairs from the hex column, characters from the text column. */
    public String copyText() {
        byte[] b = selectedBytes(MAX_COPY);
        if (b == null) return null;
        return pane == Pane.HEX ? HexFormat.toHex(b, 0, b.length, upper) : decodeForCopy(b);
    }

    private String decodeForCopy(byte[] b) {
        Charset cs = encoding.charset();
        return new String(b, cs);
    }

    public void copy() {
        String text = copyText();
        if (text == null) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        setClipboard(text);
    }

    public void cut() {
        if (!ensureEditable()) return;
        String text = copyText();
        if (text == null) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        setClipboard(text);
        deleteForward();
    }

    private static void setClipboard(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        } catch (IllegalStateException | HeadlessException e) {
            Toolkit.getDefaultToolkit().beep();
        }
    }

    /** Pastes hex digits in the hex column, or characters in the text column. */
    public void paste() {
        if (!ensureEditable()) return;
        String text;
        try {
            var cb = Toolkit.getDefaultToolkit().getSystemClipboard();
            if (!cb.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                Toolkit.getDefaultToolkit().beep();
                return;
            }
            text = (String) cb.getData(DataFlavor.stringFlavor);
        } catch (Exception e) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        byte[] data = pane == Pane.HEX ? HexFormat.parse(text) : encodeText(text);
        if (data == null || data.length == 0) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        insertBytes(data);
    }

    /** The bytes of text in the text column's encoding, or null if a character does not fit it. */
    private byte[] encodeText(String text) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\r') continue;
            byte[] b = cp == '\n' || cp == '\t' ? new String(Character.toChars(cp)).getBytes(encoding.charset()) : encoding.encode(cp);
            if (b == null) return null;
            out.write(b, 0, b.length);
        }
        return out.toByteArray();
    }

    // ================================================================ geometry

    /** Black or white, whichever is easier to read on {@code c}. */
    static Color contrastOn(Color c) {
        double luminance = (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue()) / 255;
        return luminance > 0.55 ? Color.BLACK : Color.WHITE;
    }

    /** Character index within the hex column of the first digit of byte {@code i} of a row. */
    private static int hexChar(int i) {
        return i * 3 + (i >= 8 ? 1 : 0);
    }

    private int offsetDigits() {
        return HexFormat.offsetDigits(table.length());
    }

    private int leftPad() { return 8; }

    private int hexX() { return leftPad() + (offsetDigits() + 2) * charWidth(); }

    private int textX() { return hexX() + (BYTES_PER_ROW * 3 + 1 + 2) * charWidth(); }

    private Dimension contentSize() {
        return new Dimension(textX() + BYTES_PER_ROW * charWidth() + leftPad() * 2, headerHeight() + rowHeight() * 8);
    }

    /** Where a point is: the byte offset, which column, and whether it is the low half of the byte (hex column). */
    private record Hit(long offset, Pane pane, boolean lowNibble) { }

    private Hit hit(int x, int y) {
        int hh = headerHeight();
        if (y < hh) return null;
        long row = firstRow + (y - hh) / rowHeight();
        long rowStart = row * BYTES_PER_ROW;
        int cw = charWidth();
        long len = table.length();
        if (x < textX() - cw) {
            // Hex column; a click left of it counts as the first byte
            int cx = Math.max(0, (x - hexX()) / cw);
            int byteIndex;
            boolean low = false;
            if (cx >= 25) {
                int j = cx - 1;
                byteIndex = Math.min(15, j / 3);
                low = j % 3 == 1;
            } else {
                byteIndex = Math.min(7, cx / 3);
                low = cx % 3 == 1 && cx < 24;
            }
            long off = Math.min(rowStart + byteIndex, len);
            return new Hit(off, Pane.HEX, low && off < len);
        }
        int cell = Math.max(0, Math.min(15, (x - textX()) / cw));
        return new Hit(Math.min(rowStart + cell, len), Pane.TEXT, false);
    }

    // ================================================================ the drawing surface

    private final class Canvas extends JComponent {

        Canvas() {
            setOpaque(true);
            setFocusable(true);
            setFocusTraversalKeysEnabled(false);
            setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            setBackground(background);
            addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) { onKeyPressed(e); }
                @Override public void keyTyped(KeyEvent e) { onKeyTyped(e); }
            });
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    if (!SwingUtilities.isLeftMouseButton(e)) return;
                    Hit h = hit(e.getX(), e.getY());
                    if (h == null) return;
                    setPaneQuietly(h.pane());
                    moveCaret(h.offset(), e.isShiftDown());
                    if (h.lowNibble() && !hasSelection()) {
                        nibblePending = true;
                        repaint();
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (!SwingUtilities.isLeftMouseButton(e)) return;
                    int y = Math.max(headerHeight(), Math.min(e.getY(), getHeight() - 1));
                    Hit h = hit(e.getX(), y);
                    if (h == null) return;
                    // Dragging above or below the rows scrolls
                    if (e.getY() < headerHeight()) setFirstRow(firstRow - 1);
                    else if (e.getY() >= getHeight()) setFirstRow(firstRow + 1);
                    moveCaret(h.offset(), true);
                }

                @Override
                public void mouseWheelMoved(MouseWheelEvent e) {
                    // A trackpad sends many small steps; add them up so none is lost to rounding
                    wheelRemainder += e.getPreciseWheelRotation() * 3;
                    long rows = (long) wheelRemainder;
                    wheelRemainder -= rows;
                    if (rows != 0) setFirstRow(firstRow + rows);
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
            addMouseWheelListener(mouse);
        }

        private void setPaneQuietly(Pane p) {
            if (p != pane) {
                pane = p;
                pendingHighSurrogate = 0;
            }
        }

        @Override
        public Dimension getPreferredSize() {
            return contentSize();
        }

        @Override
        public Dimension getMinimumSize() {
            return new Dimension(200, 100);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                paintRows(g);
            } finally {
                g.dispose();
            }
        }

        private void paintRows(Graphics2D g) {
            g.setColor(background);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            int cw = charWidth();
            int rh = rowHeight();
            int hh = headerHeight();
            int ascent = fm.getAscent();
            int digits = offsetDigits();
            int hexX = hexX();
            int textX = textX();

            // Header
            g.setColor(headerColor);
            g.drawString("Offset", leftPad(), 2 + ascent);
            for (int i = 0; i < BYTES_PER_ROW; i++) {
                g.drawString(HexFormat.byteHex(i, upper), hexX + hexChar(i) * cw, 2 + ascent);
            }
            g.drawString("Text (" + encoding.label() + ")", textX, 2 + ascent);
            g.setColor(lineColor);
            g.drawLine(0, hh - 2, getWidth(), hh - 2);

            long length = table.length();
            int rows = (getHeight() - hh) / rh + 2;
            long startOffset = firstRow * BYTES_PER_ROW;
            if (startOffset > length) return;

            // Read everything on screen with a few bytes around it, so characters that run across a row edge decode
            int behind = (int) Math.min(startOffset, encoding.lookBehind());
            int span = rows * BYTES_PER_ROW;
            byte[] buf = new byte[behind + span + encoding.lookAhead()];
            int got;
            try {
                got = table.read(startOffset - behind, buf, 0, buf.length);
            } catch (RuntimeException e) {
                g.setColor(changedColor);
                g.drawString("Cannot read the file: " + e.getMessage(), leftPad(), hh + ascent);
                return;
            }
            byte[] data = got == buf.length ? buf : Arrays.copyOf(buf, got);
            boolean[] changed = new boolean[span];
            table.changedFlags(startOffset, span, changed);

            long selStart = selectionStart();
            long selEnd = selectionEnd();
            boolean selection = selStart != selEnd;
            Color selStrong = selectionColor;
            Color selSoft = new Color(selectionColor.getRed(), selectionColor.getGreen(), selectionColor.getBlue(), 90);

            for (int r = 0; r < rows; r++) {
                long rowOffset = startOffset + (long) r * BYTES_PER_ROW;
                if (rowOffset > length) break;
                int y = hh + r * rh;
                int base = y + 1 + ascent;
                int count = (int) Math.min(BYTES_PER_ROW, length - rowOffset);

                g.setColor(offsetColor);
                g.drawString(HexFormat.offsetHex(rowOffset, digits, upper), leftPad(), base);

                // Backgrounds: the selection, then the caret
                for (int i = 0; i < count; i++) {
                    long off = rowOffset + i;
                    if (selection && off >= selStart && off < selEnd) {
                        boolean nextSelected = i < 15 && off + 1 < selEnd && i + 1 < count;
                        int x = hexX + hexChar(i) * cw;
                        int w = 2 * cw + (nextSelected ? (i == 7 ? 2 : 1) * cw : 0);
                        g.setColor(pane == Pane.HEX ? selStrong : selSoft);
                        g.fillRect(x, y, w, rh);
                        g.setColor(pane == Pane.TEXT ? selStrong : selSoft);
                        g.fillRect(textX + i * cw, y, cw, rh);
                    }
                }
                if (!selection && caret >= rowOffset && caret < rowOffset + BYTES_PER_ROW) {
                    paintCaret(g, (int) (caret - rowOffset), y, rh, cw, hexX, textX, caret < length);
                }

                // Bytes and characters. Text on the strong selection color is black or white, whichever reads better
                Color onSelection = contrastOn(selectionColor);
                HexTextEncoding.Cell[] cells = encoding.decode(data, (int) (rowOffset - (startOffset - behind)), count);
                for (int i = 0; i < count; i++) {
                    long off = rowOffset + i;
                    int b = data[(int) (rowOffset - (startOffset - behind)) + i] & 0xFF;
                    boolean isChanged = changed[r * BYTES_PER_ROW + i];
                    boolean selected = selection && off >= selStart && off < selEnd;
                    boolean underCaret = !selection && off == caret && !insertMode;
                    boolean hexOnBlock = (selected || underCaret) && pane == Pane.HEX;
                    boolean textOnBlock = (selected || underCaret) && pane == Pane.TEXT;
                    g.setColor(hexOnBlock ? onSelection : isChanged ? changedColor : foreground);
                    g.drawString(HexFormat.byteHex(b, upper), hexX + hexChar(i) * cw, base);
                    HexTextEncoding.Cell cell = cells[i];
                    if (!cell.continuation() && !cell.glyph().isEmpty()) {
                        boolean placeholder = cell.glyph().equals(HexTextEncoding.PLACEHOLDER);
                        g.setColor(textOnBlock ? onSelection : isChanged ? changedColor : placeholder ? offsetColor : foreground);
                        g.drawString(cell.glyph(), textX + i * cw, base);
                    }
                }
            }
        }

        /** The caret: a block over the byte in overwrite mode, a bar before it in insert mode; the other column gets an outline. */
        private void paintCaret(Graphics2D g, int i, int y, int rh, int cw, int hexX, int textX, boolean onByte) {
            int hx = hexX + hexChar(i) * cw;
            int tx = textX + i * cw;
            for (Pane p : Pane.values()) {
                boolean active = p == pane;
                int x = p == Pane.HEX ? hx : tx;
                int w = p == Pane.HEX ? 2 * cw : cw;
                if (active && insertMode) {
                    g.setColor(selectionColor.darker());
                    g.fillRect(x, y, 2, rh);
                } else if (active) {
                    g.setColor(selectionColor);
                    if (onByte) g.fillRect(x, y, w, rh);
                    else g.fillRect(x, y, 2, rh);
                    if (p == Pane.HEX && onByte) {
                        // The half that the next digit will change
                        g.setColor(foreground);
                        int nx = nibblePending ? x + cw : x;
                        g.fillRect(nx, y + rh - 3, cw, 2);
                    }
                } else {
                    g.setColor(selectionColor.darker());
                    g.drawRect(x, y, Math.max(1, w - 1), rh - 1);
                }
            }
        }
    }

    // ================================================================ keyboard

    private void onKeyTyped(KeyEvent e) {
        char c = e.getKeyChar();
        if (e.isMetaDown() || (e.isControlDown() && !e.isAltDown()) || c == KeyEvent.CHAR_UNDEFINED) return;
        if (pane == Pane.HEX) {
            int d = Character.digit(c, 16);
            if (d >= 0 && c < 128) typeHexDigit(d);
            return;
        }
        if (Character.isISOControl(c)) return;
        // A character outside the basic plane arrives as two chars
        if (Character.isHighSurrogate(c)) {
            pendingHighSurrogate = c;
            return;
        }
        if (Character.isLowSurrogate(c)) {
            if (pendingHighSurrogate != 0) typeText(Character.toCodePoint(pendingHighSurrogate, c));
            pendingHighSurrogate = 0;
            return;
        }
        typeText(c);
    }

    private void onKeyPressed(KeyEvent e) {
        boolean shift = e.isShiftDown();
        boolean doc = e.isMetaDown() || e.isControlDown();
        int rows = Math.max(1, visibleRows() - 1);
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT -> moveCaret(caret - 1, shift);
            case KeyEvent.VK_RIGHT -> moveCaret(caret + 1, shift);
            case KeyEvent.VK_UP -> moveCaret(doc ? 0 : caret - BYTES_PER_ROW, shift);
            case KeyEvent.VK_DOWN -> moveCaret(doc ? table.length() : caret + BYTES_PER_ROW, shift);
            case KeyEvent.VK_PAGE_UP -> moveCaret(caret - (long) rows * BYTES_PER_ROW, shift);
            case KeyEvent.VK_PAGE_DOWN -> moveCaret(caret + (long) rows * BYTES_PER_ROW, shift);
            case KeyEvent.VK_HOME -> moveCaret(doc ? 0 : caret - caret % BYTES_PER_ROW, shift);
            case KeyEvent.VK_END -> moveCaret(doc ? table.length()
                    : Math.min(table.length(), caret - caret % BYTES_PER_ROW + BYTES_PER_ROW - 1), shift);
            case KeyEvent.VK_TAB -> {
                if (!e.isMetaDown() && !e.isControlDown()) setPane(pane == Pane.HEX ? Pane.TEXT : Pane.HEX);
            }
            case KeyEvent.VK_INSERT -> setInsertMode(!insertMode);
            case KeyEvent.VK_DELETE -> deleteForward();
            case KeyEvent.VK_BACK_SPACE -> deleteBackward();
            default -> { return; }
        }
        e.consume();
    }
}
