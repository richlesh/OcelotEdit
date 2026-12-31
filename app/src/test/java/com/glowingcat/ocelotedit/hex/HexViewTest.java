/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

/** The hex view without a window: events are delivered straight to its listeners. */
public class HexViewTest {

    private HexView view;
    private PieceTable table;
    private final List<String> events = new ArrayList<>();

    @Before
    public void setUp() {
        System.setProperty("java.awt.headless", "true");
        table = new PieceTable(new ArrayByteSource(sequence(64)));
        view = new HexView(table, HexTextEncoding.ASCII, true);
        view.setListener(new HexView.Listener() {
            @Override public void stateChanged() { events.add("state"); }
            @Override public void edited() { events.add("edited"); }
        });
        view.setSize(900, 400);
        view.doLayout();
        view.canvas().setSize(880, 400);
    }

    private static byte[] sequence(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) i;
        return b;
    }

    private byte[] content() {
        byte[] b = new byte[(int) table.length()];
        table.read(0, b, 0, b.length);
        return b;
    }

    private void key(int code, int modifiers) {
        KeyEvent e = new KeyEvent(view.canvas(), KeyEvent.KEY_PRESSED, 0, modifiers, code, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener l : view.canvas().getKeyListeners()) l.keyPressed(e);
    }

    private void type(String chars) {
        for (char c : chars.toCharArray()) {
            KeyEvent e = new KeyEvent(view.canvas(), KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, c);
            for (KeyListener l : view.canvas().getKeyListeners()) l.keyTyped(e);
        }
    }

    private void mouse(int id, int x, int y, int modifiers) {
        MouseEvent e = new MouseEvent(view.canvas(), id, 0, modifiers, x, y, 1, false, MouseEvent.BUTTON1);
        for (MouseListener l : view.canvas().getMouseListeners()) {
            if (id == MouseEvent.MOUSE_PRESSED) l.mousePressed(e);
        }
        for (MouseMotionListener l : view.canvas().getMouseMotionListeners()) {
            if (id == MouseEvent.MOUSE_DRAGGED) l.mouseDragged(e);
        }
    }

    // ------------------------------------------------------------ typing hex

    @Test
    public void twoHexDigitsOverwriteAByteAndMoveOn() {
        type("AB");
        assertEquals(0xAB, content()[0] & 0xFF);
        assertEquals(1, view.caret());
        assertFalse(view.isNibblePending());
        assertEquals(64, table.length());
        assertTrue(events.contains("edited"));
    }

    @Test
    public void oneDigitChangesOnlyTheHighHalfUntilTheSecondArrives() {
        type("A");
        assertEquals(0xA0, content()[0] & 0xFF);
        assertTrue(view.isNibblePending());
        assertEquals(0, view.caret());
        type("5");
        assertEquals(0xA5, content()[0] & 0xFF);
        assertEquals(1, view.caret());
        // Next byte keeps its low half when only the high half is typed
        type("F");
        assertEquals(0xF1, content()[1] & 0xFF);
    }

    @Test
    public void aWholeBurstOfTypingIsOneUndoStep() {
        type("DEADBEEF");
        assertEquals(4, view.caret());
        assertArrayEquals(new byte[]{(byte) 0xDE, (byte) 0xAD, (byte) 0xBE, (byte) 0xEF}, java.util.Arrays.copyOf(content(), 4));
        view.undo();
        assertArrayEquals(sequence(64), content());
        assertEquals(0, view.caret());
        view.redo();
        assertEquals(0xDE, content()[0] & 0xFF);
        assertEquals(0xEF, content()[3] & 0xFF);
    }

    @Test
    public void movingTheCaretEndsTheBurst() {
        type("AA");
        key(KeyEvent.VK_RIGHT, 0);
        type("BB");
        view.undo();
        assertEquals(0xAA, content()[0] & 0xFF);
        assertEquals(2, content()[2]);
        view.undo();
        assertEquals(0, content()[0]);
    }

    @Test
    public void insertModeAddsBytesInsteadOfReplacingThem() {
        view.setInsertMode(true);
        type("AB");
        assertEquals(65, table.length());
        assertEquals(0xAB, content()[0] & 0xFF);
        assertEquals(0, content()[1]);
        assertEquals(1, content()[2]);
        assertEquals(1, view.caret());
        type("C");
        assertEquals(66, table.length());
        assertEquals(0xC0, content()[1] & 0xFF);
        type("D");
        assertEquals(0xCD, content()[1] & 0xFF);
        assertEquals(66, table.length());
    }

    @Test
    public void typingAtTheEndAppends() {
        view.moveCaret(64, false);
        type("7F");
        assertEquals(65, table.length());
        assertEquals(0x7F, content()[64]);
        assertEquals(65, view.caret());
    }

    @Test
    public void nonHexCharactersAreIgnoredInTheHexColumn() {
        type("xyz!");
        assertArrayEquals(sequence(64), content());
        assertTrue(events.stream().noneMatch(e -> e.equals("edited")));
    }

    @Test
    public void typingOverASelectionInOverwriteModeStartsAtItsStart() {
        view.select(4, 3);
        type("EE");
        assertEquals(0xEE, content()[4] & 0xFF);
        assertEquals(5, content()[5]);
        assertEquals(64, table.length());
        assertFalse(view.hasSelection());
    }

    @Test
    public void typingOverASelectionInInsertModeReplacesIt() {
        view.setInsertMode(true);
        view.select(4, 3);
        type("EE");
        assertEquals(62, table.length());
        assertEquals(0xEE, content()[4] & 0xFF);
        assertEquals(7, content()[5]);
    }

    // ------------------------------------------------------------ typing text

    @Test
    public void typingInTheTextColumnOverwritesWithCharacterBytes() {
        key(KeyEvent.VK_TAB, 0);
        assertEquals(HexView.Pane.TEXT, view.pane());
        type("hi");
        assertEquals('h', content()[0]);
        assertEquals('i', content()[1]);
        assertEquals(2, view.caret());
        assertEquals(64, table.length());
        view.undo();
        assertArrayEquals(sequence(64), content());
    }

    @Test
    public void characterThatTheEncodingCannotHoldIsRefused() {
        key(KeyEvent.VK_TAB, 0);
        type("\u00e9");
        assertArrayEquals(sequence(64), content());
    }

    @Test
    public void multiByteCharactersReplaceOrInsertTheirWholeLength() {
        view.setTextEncoding(HexTextEncoding.UTF_8);
        key(KeyEvent.VK_TAB, 0);
        type("\u65e5");
        assertArrayEquals("\u65e5".getBytes(StandardCharsets.UTF_8), java.util.Arrays.copyOf(content(), 3));
        assertEquals(3, view.caret());
        assertEquals(64, table.length());
        assertEquals(3, content()[3]);
        view.setInsertMode(true);
        type("\u00e9");
        assertEquals(66, table.length());
        assertEquals(5, view.caret());
        assertArrayEquals("\u00e9".getBytes(StandardCharsets.UTF_8), java.util.Arrays.copyOfRange(content(), 3, 5));
        assertEquals(3, content()[5]);

        // In UTF-16 one character is two bytes, written in overwrite mode at the end of the content
        view.setTextEncoding(HexTextEncoding.UTF_16LE);
        view.setInsertMode(false);
        view.moveCaret(table.length(), false);
        long before = table.length();
        type("A");
        assertEquals(before + 2, table.length());
        assertEquals('A', content()[(int) before]);
        assertEquals(0, content()[(int) before + 1]);
    }

    @Test
    public void aCharacterOutsideTheBasicPlaneArrivesAsTwoKeyEvents() {
        view.setTextEncoding(HexTextEncoding.UTF_8);
        key(KeyEvent.VK_TAB, 0);
        type("\ud83d\ude00");
        assertArrayEquals("\ud83d\ude00".getBytes(StandardCharsets.UTF_8), java.util.Arrays.copyOf(content(), 4));
    }

    // ------------------------------------------------------------ deleting

    @Test
    public void deleteAndBackspaceRemoveBytes() {
        view.moveCaret(10, false);
        key(KeyEvent.VK_DELETE, 0);
        assertEquals(63, table.length());
        assertEquals(11, content()[10]);
        assertEquals(10, view.caret());
        key(KeyEvent.VK_BACK_SPACE, 0);
        assertEquals(62, table.length());
        assertEquals(9, view.caret());
        assertEquals(11, content()[9]);
        view.undo();
        view.undo();
        assertArrayEquals(sequence(64), content());
    }

    @Test
    public void deletingASelectionAndTheEdgesOfTheContent() {
        view.select(8, 8);
        key(KeyEvent.VK_DELETE, 0);
        assertEquals(56, table.length());
        assertEquals(16, content()[8]);
        view.moveCaret(0, false);
        key(KeyEvent.VK_BACK_SPACE, 0); // nothing before the start
        assertEquals(56, table.length());
        view.moveCaret(56, false);
        key(KeyEvent.VK_DELETE, 0);     // nothing after the end
        assertEquals(56, table.length());
    }

    // ------------------------------------------------------------ moving

    @Test
    public void arrowKeysMoveByByteAndRowAndShiftExtendsTheSelection() {
        key(KeyEvent.VK_RIGHT, 0);
        key(KeyEvent.VK_RIGHT, 0);
        assertEquals(2, view.caret());
        key(KeyEvent.VK_DOWN, 0);
        assertEquals(18, view.caret());
        key(KeyEvent.VK_UP, 0);
        key(KeyEvent.VK_LEFT, 0);
        assertEquals(1, view.caret());
        key(KeyEvent.VK_LEFT, 0);
        key(KeyEvent.VK_LEFT, 0);
        assertEquals(0, view.caret());

        key(KeyEvent.VK_RIGHT, KeyEvent.SHIFT_DOWN_MASK);
        key(KeyEvent.VK_RIGHT, KeyEvent.SHIFT_DOWN_MASK);
        key(KeyEvent.VK_RIGHT, KeyEvent.SHIFT_DOWN_MASK);
        assertTrue(view.hasSelection());
        assertEquals(0, view.selectionStart());
        assertEquals(3, view.selectionEnd());
        key(KeyEvent.VK_LEFT, KeyEvent.SHIFT_DOWN_MASK);
        assertEquals(2, view.selectionEnd());
        key(KeyEvent.VK_RIGHT, 0);
        assertFalse(view.hasSelection());
    }

    @Test
    public void homeEndAndDocumentKeys() {
        view.moveCaret(37, false);
        key(KeyEvent.VK_HOME, 0);
        assertEquals(32, view.caret());
        key(KeyEvent.VK_END, 0);
        assertEquals(47, view.caret());
        key(KeyEvent.VK_END, KeyEvent.META_DOWN_MASK);
        assertEquals(64, view.caret());
        key(KeyEvent.VK_HOME, KeyEvent.CTRL_DOWN_MASK);
        assertEquals(0, view.caret());
        key(KeyEvent.VK_LEFT, 0);
        assertEquals(0, view.caret());
        view.moveCaret(1000, false);
        assertEquals(64, view.caret());
        key(KeyEvent.VK_DOWN, 0);
        assertEquals(64, view.caret());
    }

    @Test
    public void tabSwitchesColumnsAndInsertTogglesTheMode() {
        assertEquals(HexView.Pane.HEX, view.pane());
        key(KeyEvent.VK_TAB, 0);
        assertEquals(HexView.Pane.TEXT, view.pane());
        key(KeyEvent.VK_TAB, KeyEvent.SHIFT_DOWN_MASK);
        assertEquals(HexView.Pane.HEX, view.pane());
        assertFalse(view.isInsertMode());
        key(KeyEvent.VK_INSERT, 0);
        assertTrue(view.isInsertMode());
        key(KeyEvent.VK_INSERT, 0);
        assertFalse(view.isInsertMode());
    }

    // ------------------------------------------------------------ mouse

    @Test
    public void clickingAByteInEitherColumnPutsTheCaretThere() {
        int row = 1;
        mouse(MouseEvent.MOUSE_PRESSED, view.hexColumnX(5), view.rowCenterY(row), 0);
        assertEquals(16 + 5, view.caret());
        assertEquals(HexView.Pane.HEX, view.pane());
        mouse(MouseEvent.MOUSE_PRESSED, view.textColumnX(9), view.rowCenterY(2), 0);
        assertEquals(32 + 9, view.caret());
        assertEquals(HexView.Pane.TEXT, view.pane());
        // A byte past the group gap
        mouse(MouseEvent.MOUSE_PRESSED, view.hexColumnX(12), view.rowCenterY(0), 0);
        assertEquals(12, view.caret());
        assertEquals(HexView.Pane.HEX, view.pane());
    }

    @Test
    public void shiftClickAndDragExtendTheSelection() {
        mouse(MouseEvent.MOUSE_PRESSED, view.hexColumnX(2), view.rowCenterY(0), 0);
        mouse(MouseEvent.MOUSE_PRESSED, view.hexColumnX(6), view.rowCenterY(1), MouseEvent.SHIFT_DOWN_MASK);
        assertEquals(2, view.selectionStart());
        assertEquals(22, view.selectionEnd());
        mouse(MouseEvent.MOUSE_PRESSED, view.textColumnX(1), view.rowCenterY(0), 0);
        mouse(MouseEvent.MOUSE_DRAGGED, view.textColumnX(4), view.rowCenterY(0), MouseEvent.BUTTON1_DOWN_MASK);
        assertEquals(1, view.selectionStart());
        assertEquals(4, view.selectionEnd());
    }

    @Test
    public void clickingBelowTheLastByteGoesToTheEnd() {
        mouse(MouseEvent.MOUSE_PRESSED, view.hexColumnX(8), view.rowCenterY(4), 0);
        assertEquals(64, view.caret());
    }

    // ------------------------------------------------------------ clipboard and bytes

    @Test
    public void copyTextIsHexInTheHexColumnAndCharactersInTheTextColumn() {
        table.overwrite(0, "ABCD".getBytes(), false);
        view.select(0, 4);
        assertEquals("41 42 43 44", view.copyText());
        key(KeyEvent.VK_TAB, 0);
        assertEquals("ABCD", view.copyText());
        view.setUpperCase(false);
        view.setPane(HexView.Pane.HEX);
        table.overwrite(0, new byte[]{(byte) 0xAB, (byte) 0xCD}, false);
        view.select(0, 2);
        assertEquals("ab cd", view.copyText());
        view.goTo(0);
        assertNull(view.copyText());
    }

    @Test
    public void insertBytesReplacesTheSelectionOrInsertsOrOverwrites() {
        view.select(2, 2);
        view.insertBytes(new byte[]{9, 9, 9});
        assertEquals(65, table.length());
        assertEquals(9, content()[4]);
        assertEquals(5, view.caret());

        view.goTo(10);
        view.insertBytes(new byte[]{7, 7});          // overwrite mode: replaces the next two bytes
        assertEquals(65, table.length());
        assertEquals(7, content()[11]);

        view.setInsertMode(true);
        view.goTo(0);
        view.insertBytes(new byte[]{1, 2});
        assertEquals(67, table.length());

        view.goTo(table.length());
        view.setInsertMode(false);
        view.insertBytes(new byte[]{5});             // nothing to overwrite at the end, so it appends
        assertEquals(68, table.length());
    }

    @Test
    public void aNonEditableViewRefusesEdits() {
        view.setEditable(false);
        type("AB");
        key(KeyEvent.VK_DELETE, 0);
        view.insertBytes(new byte[]{1});
        assertArrayEquals(sequence(64), content());
        view.setEditable(true);
        type("AB");
        assertEquals(0xAB, content()[0] & 0xFF);
    }

    @Test
    public void undoPutsTheCaretWhereTheEditWasAndClampsAfterSelection() {
        view.goTo(20);
        key(KeyEvent.VK_DELETE, 0);
        view.goTo(0);
        view.undo();
        assertEquals(20, view.caret());
        assertFalse(view.hasSelection());
        view.redo();
        assertEquals(20, view.caret());
        assertFalse(view.canRedo());
    }

    // ------------------------------------------------------------ scrolling

    @Test
    public void scrollingKeepsTheCaretVisible() {
        table = new PieceTable(new ArrayByteSource(sequence(16 * 100)));
        view.setTable(table);
        view.canvas().setSize(880, 400); // a layout queued by setTable may have reset it
        int visible = view.visibleRows();
        assertTrue("visible rows " + visible, visible > 5 && visible < 100);
        view.goTo(16 * 50);
        assertTrue(view.firstRow() <= 50 && view.firstRow() + visible > 50);
        view.goTo(0);
        assertEquals(0, view.firstRow());
        view.goTo(16 * 100);
        assertEquals(view.rowCount() - visible, view.firstRow());
        view.setFirstRow(100000);
        assertEquals(view.rowCount() - visible, view.firstRow());
        view.setFirstRow(-5);
        assertEquals(0, view.firstRow());
    }

    @Test
    public void aSixGigabyteContentHasTheRightRowCountAndScrollsToTheEnd() {
        long size = 6L * 1024 * 1024 * 1024;
        PieceTable big = new PieceTable(new ByteSource() {
            @Override public long length() { return size; }
            @Override
            public int read(long offset, byte[] dst, int off, int len) {
                int n = (int) Math.min(len, size - offset);
                for (int i = 0; i < n; i++) dst[off + i] = (byte) (offset + i);
                return n;
            }
        });
        view.setTable(big);
        assertEquals(size / 16 + 1, view.rowCount());
        view.goTo(size);
        assertEquals(size, view.caret());
        assertEquals(view.rowCount() - view.visibleRows(), view.firstRow());
        view.goTo(5_000_000_000L);
        assertTrue(view.firstRow() * 16 <= 5_000_000_000L);
        // The offset column needs 16 digits beyond 4 GB, and drawing still works
        BufferedImage img = new BufferedImage(880, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        view.canvas().paint(g);
        g.dispose();
    }

    // ------------------------------------------------------------ drawing

    private BufferedImage paint() {
        BufferedImage img = new BufferedImage(880, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        view.canvas().paint(g);
        g.dispose();
        return img;
    }

    /** Pixels close to a color; text is anti-aliased, so few of its pixels are exactly the color. */
    private static int countPixels(BufferedImage img, Color c) {
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                Color p = new Color(img.getRGB(x, y));
                int d = Math.abs(p.getRed() - c.getRed()) + Math.abs(p.getGreen() - c.getGreen()) + Math.abs(p.getBlue() - c.getBlue());
                if (d < 60) n++;
            }
        }
        return n;
    }

    @Test
    public void drawingShowsTextSelectionAndChangedBytesInTheirColors() {
        Color bg = Color.WHITE;
        Color changed = new Color(0xCC0000);
        Color selection = new Color(0x00AA00);
        view.setAppearance(view.canvas().getFont(), bg, Color.BLACK, Color.GRAY, selection, changed, Color.GRAY, Color.LIGHT_GRAY);
        view.canvas().setSize(880, 400);

        BufferedImage plain = paint();
        assertTrue("some text is drawn", countPixels(plain, Color.BLACK) > 100);
        assertEquals("nothing is changed or selected yet", 0, countPixels(plain, changed));
        assertTrue("the caret block is drawn", countPixels(plain, selection) > 0);

        type("AB");
        BufferedImage edited = paint();
        assertTrue("the changed byte is drawn in the change color", countPixels(edited, changed) > 20);

        view.select(16, 20);
        BufferedImage selected = paint();
        assertTrue(countPixels(selected, selection) > countPixels(plain, selection));
    }

    @Test
    public void drawingCopesWithEveryContentShape() {
        for (int size : new int[]{0, 1, 15, 16, 17, 100, 5000}) {
            for (HexTextEncoding enc : HexTextEncoding.choices()) {
                table = new PieceTable(new ArrayByteSource(sequence(size)));
                view.setTable(table);
                view.setTextEncoding(enc);
                view.goTo(size);
                paint();
                view.selectAll();
                paint();
            }
        }
        assertNotEquals(0, view.rowCount());
    }
}
