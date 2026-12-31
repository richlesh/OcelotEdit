/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.hex.HexTextEncoding;
import com.glowingcat.ocelotedit.hex.HexView;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** The hex editor in real windows: opening, editing, saving, switching between text and hex, find and go to. */
public class HexEditingTest extends WindowTestBase {

    @Before
    public void searchOnTheTestThread() {
        HexFindDialog.synchronous = true;
    }

    @After
    public void restoreSearch() {
        HexFindDialog.synchronous = false;
    }

    private static byte[] b(int... v) {
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (byte) v[i];
        return out;
    }

    private static HexView view(OcelotWindow w) {
        return w.selectedHex().view();
    }

    private static byte[] bytes(OcelotWindow w) {
        return w.selectedHex().bytes();
    }

    private OcelotWindow windowWith(File... files) throws Exception {
        OcelotWindow w = newWindow();
        for (File f : files) assertTrue(onEdt(() -> w.openFile(f)));
        return w;
    }

    private static void type(OcelotWindow w, String chars) throws Exception {
        onEdt(() -> {
            for (char c : chars.toCharArray()) {
                KeyEvent e = new KeyEvent(view(w).focusTarget(), KeyEvent.KEY_TYPED, 0, 0, KeyEvent.VK_UNDEFINED, c);
                for (KeyListener l : view(w).focusTarget().getKeyListeners()) l.keyTyped(e);
            }
            return null;
        });
    }

    private static void press(OcelotWindow w, int code) throws Exception {
        onEdt(() -> {
            KeyEvent e = new KeyEvent(view(w).focusTarget(), KeyEvent.KEY_PRESSED, 0, 0, code, KeyEvent.CHAR_UNDEFINED);
            for (KeyListener l : view(w).focusTarget().getKeyListeners()) l.keyPressed(e);
            return null;
        });
    }

    private File binary() throws Exception {
        return file("data.bin", b(0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88, 0x99, 0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0xFF, 0x01, 0x02));
    }

    // ------------------------------------------------------------ opening

    @Test
    public void aBinaryFileOpensInTheHexEditorWithTheHexStatusBar() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        assertNull(w.selectedDocument());
        assertNotNull(w.selectedHex());
        assertEquals(18, w.selectedHex().table().length());
        EditorStatusBar s = w.statusBar();
        assertTrue(s.isHexMode());
        assertEquals("Offset: 0x00000000 (0)", s.positionText());
        assertEquals("Hex", s.syntaxText());
        assertTrue(s.encodingText(), s.encodingText().startsWith("ASCII"));
        assertEquals("Overwrite", s.lineEndingText());
        assertEquals("18 bytes", s.countsText());
        assertTrue(s.savedText(), s.savedText().startsWith("Saved: 20"));
        assertEquals(f.getAbsolutePath(), w.pathText());
        openMenu(w, "View");
        assertFalse("a binary file cannot be shown as text", find(w, "View", "Show as Text").isEnabled());
        assertFalse(find(w, "View", "Show as Hex").isEnabled());
    }

    @Test
    public void theStatusBarFollowsTheCaretTheSelectionAndTheMode() throws Exception {
        OcelotWindow w = windowWith(binary());
        onEdt(() -> { view(w).goTo(0x10); return null; });
        assertEquals("Offset: 0x00000010 (16)", w.statusBar().positionText());
        onEdt(() -> { view(w).select(2, 5); return null; });
        assertEquals("5 of 18 bytes selected", w.statusBar().countsText());
        press(w, KeyEvent.VK_INSERT);
        assertEquals("Insert", w.statusBar().lineEndingText());
        onEdt(() -> { w.toggleInsertModeOfSelected(); return null; });
        assertEquals("Overwrite", w.statusBar().lineEndingText());
        onEdt(() -> { w.setHexEncodingOfSelected(HexTextEncoding.UTF_8); return null; });
        assertTrue(w.statusBar().encodingText(), w.statusBar().encodingText().startsWith("UTF-8"));
        assertEquals(HexTextEncoding.UTF_8, view(w).textEncoding());
    }

    @Test
    public void goingBackToTheStatusOfTextFilesRestoresTheTextBar() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "hello\n"), binary());
        assertTrue(w.statusBar().isHexMode());
        onEdt(() -> { w.openFiles().get(0); return null; });
        onEdt(() -> { w.openFile(w.openFiles().get(0).file()); return null; });
        assertFalse(w.statusBar().isHexMode());
        assertTrue(w.statusBar().syntaxButtonEnabled());
        assertTrue(w.statusBar().lineEndingText(), w.statusBar().lineEndingText().startsWith("Unix"));
        assertEquals("L: 1  C: 1", w.statusBar().positionText());
    }

    // ------------------------------------------------------------ editing and saving

    @Test
    public void typingHexChangesBytesMarksTheFileUnsavedAndSaveWritesThem() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        type(w, "ABCD");
        assertArrayEquals(b(0xAB, 0xCD, 0x22), Arrays.copyOf(bytes(w), 3));
        assertTrue(w.selectedFile().isDirty());
        assertEquals("\u2022 data.bin", w.selectedFile().toString());
        assertEquals("Offset: 0x00000002 (2)", w.statusBar().positionText());

        click(w, "File", "Save");
        assertArrayEquals(b(0xAB, 0xCD, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88, 0x99, 0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0xFF, 0x01, 0x02),
                Files.readAllBytes(f.toPath()));
        assertFalse(w.selectedFile().isDirty());
        assertFalse("saving leaves no history", w.selectedHex().table().canUndo());
        assertEquals(18, w.selectedHex().table().length());
        // Keep working on the saved file
        type(w, "99");
        click(w, "File", "Save");
        assertEquals(0x99, Files.readAllBytes(f.toPath())[2] & 0xFF);
    }

    @Test
    public void undoAndRedoFromTheEditMenuAlsoSetAndClearTheUnsavedMark() throws Exception {
        OcelotWindow w = windowWith(binary());
        type(w, "FF");
        assertTrue(w.selectedFile().isDirty());
        click(w, "Edit", "Undo");
        assertEquals(0, bytes(w)[0]);
        assertFalse("undone back to the file's own bytes", w.selectedFile().isDirty());
        click(w, "Edit", "Redo");
        assertEquals(0xFF, bytes(w)[0] & 0xFF);
        assertTrue(w.selectedFile().isDirty());
    }

    @Test
    public void insertAndDeleteChangeTheLengthAndSavedFile() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        onEdt(() -> { view(w).setInsertMode(true); view(w).goTo(1); return null; });
        type(w, "EE");
        assertEquals(19, w.selectedHex().table().length());
        assertEquals("19 bytes", w.statusBar().countsText());
        onEdt(() -> { view(w).select(10, 4); return null; });
        press(w, KeyEvent.VK_DELETE);
        assertEquals(15, w.selectedHex().table().length());
        click(w, "File", "Save");
        byte[] saved = Files.readAllBytes(f.toPath());
        assertEquals(15, saved.length);
        assertEquals(0xEE, saved[1] & 0xFF);
        assertEquals(0x11, saved[2] & 0xFF);
    }

    @Test
    public void saveAsWritesANewFileAndKeepsTheOldOneAndRenamesTheDocument() throws Exception {
        File f = binary();
        byte[] original = Files.readAllBytes(f.toPath());
        OcelotWindow w = windowWith(f);
        type(w, "7E");
        File target = new File(Files.createTempDirectory("ocelot-saveas").toFile(), "copy.bin");
        prompts.saveTarget = target;
        click(w, "File", "Save As...");
        assertEquals(0x7E, Files.readAllBytes(target.toPath())[0] & 0xFF);
        assertArrayEquals(original, Files.readAllBytes(f.toPath()));
        assertEquals("copy.bin", w.selectedFile().name());
        assertEquals("OcelotEdit - copy.bin", w.frame().getTitle());
        assertFalse(w.selectedFile().isDirty());
    }

    @Test
    public void revertThrowsAwayEditsAfterAsking() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        type(w, "ABCD");
        prompts.revert = false;
        click(w, "File", "Revert to Saved");
        assertEquals(0xAB, bytes(w)[0] & 0xFF);
        assertEquals(1, prompts.revertAsked);
        prompts.revert = true;
        click(w, "File", "Revert to Saved");
        assertEquals(0, bytes(w)[0]);
        assertFalse(w.selectedFile().isDirty());
    }

    @Test
    public void aFileChangedOnDiskIsReloadedIntoTheHexEditor() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        long before = f.lastModified();
        Files.write(f.toPath(), b(1, 2, 3));
        assertTrue(f.setLastModified(before + 10_000));
        onEdt(() -> { w.checkForExternalChanges(); return null; });
        assertEquals(java.util.List.of("data.bin"), prompts.reloadAsked);
        assertArrayEquals(b(1, 2, 3), bytes(w));
        assertEquals("3 bytes", w.statusBar().countsText());
    }

    @Test
    public void closingAFileReleasesItSoItCanBeDeleted() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        OpenFile open = w.selectedFile();
        onEdt(() -> w.closeFile(open));
        // Windows will not delete a file that is still open
        Files.delete(f.toPath());
        assertFalse(f.exists());

        File g = binary();
        OcelotWindow w2 = windowWith(g);
        onEdt(() -> { w2.frame().dispose(); return null; });
        // The window reports that it closed a moment later, and that is when it lets go of its files
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try {
                Files.delete(g.toPath());
                break;
            } catch (java.nio.file.FileSystemException e) {
                if (System.currentTimeMillis() > end) throw e;
                Thread.sleep(50);
            }
        }
    }

    @Test
    public void unsavedHexEditsAreAskedAboutWhenClosing() throws Exception {
        File f = binary();
        OcelotWindow w = windowWith(f);
        type(w, "AA");
        OpenFile open = w.selectedFile();
        prompts.saveChoices.add(Prompts.SaveChoice.CANCEL);
        assertFalse(onEdt(() -> w.closeFile(open)));
        prompts.saveChoices.add(Prompts.SaveChoice.SAVE);
        assertTrue(onEdt(() -> w.closeFile(open)));
        assertEquals(0xAA, Files.readAllBytes(f.toPath())[0] & 0xFF);
    }

    // ------------------------------------------------------------ large files

    @Test
    public void aFileOverTheTextLimitOpensInstantlyAndCanBeEditedAtTheEnd() throws Exception {
        File big = file("huge.txt", "x");
        long size = TextDocument.MAX_BYTES + 4096;
        try (RandomAccessFile raf = new RandomAccessFile(big, "rw")) {
            byte[] text = new byte[FileKind.SNIFF_BYTES];
            Arrays.fill(text, (byte) 'a');
            raf.write(text);
            raf.setLength(size);
            raf.seek(size - 3);
            raf.write("end".getBytes());
        }
        OcelotWindow w = windowWith(big);
        assertEquals(size, w.selectedHex().table().length());
        assertEquals(HexTextEncoding.ASCII, view(w).textEncoding());
        onEdt(() -> { assertTrue(w.goToOffset(size - 3)); return null; });
        assertEquals(size - 3, view(w).caret());
        onEdt(() -> { view(w).setInsertMode(true); view(w).goTo(size); return null; });
        type(w, "21");
        assertEquals(size + 1, w.selectedHex().table().length());
        click(w, "File", "Save");
        assertEquals(size + 1, big.length());
        try (RandomAccessFile raf = new RandomAccessFile(big, "r")) {
            raf.seek(size - 3);
            byte[] tail = new byte[4];
            raf.readFully(tail);
            assertEquals("end!", new String(tail, StandardCharsets.ISO_8859_1));
        }
        openMenu(w, "View");
        // Too large to show as text
        click(w, "View", "Show as Text");
        assertNotNull("still hex", w.selectedHex());
        assertEquals(1, prompts.infos.size());
    }

    // ------------------------------------------------------------ switching between text and hex

    @Test
    public void aTextFileShownAsHexHasItsExactBytesItsEncodingAndItsCaret() throws Exception {
        File f = file("a.txt", "h\u00e9llo\n");
        OcelotWindow w = windowWith(f);
        onEdt(() -> { w.selectedDocument().textArea().setCaretPosition(2); return null; }); // after the e-acute
        click(w, "View", "Show as Hex");
        assertNull(w.selectedDocument());
        assertArrayEquals("h\u00e9llo\n".getBytes(StandardCharsets.UTF_8), bytes(w));
        assertEquals(HexTextEncoding.UTF_8, view(w).textEncoding());
        assertEquals(3, view(w).caret());
        assertFalse(w.selectedFile().isDirty());
        assertTrue(w.statusBar().isHexMode());
        openMenu(w, "View");
        assertTrue(find(w, "View", "Show as Text").isEnabled());
        assertFalse(find(w, "View", "Show as Hex").isEnabled());
    }

    @Test
    public void editingBytesAndGoingBackToTextShowsTheChange() throws Exception {
        File f = file("a.txt", "hello\n");
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        type(w, "6A"); // h becomes j
        assertTrue(w.selectedFile().isDirty());
        click(w, "View", "Show as Text");
        assertNull(w.selectedHex());
        assertEquals("jello\n", w.selectedDocument().text());
        assertTrue("the unsaved mark carries over", w.selectedFile().isDirty());
        assertEquals(0, prompts.lossyDecodeAsked);
        assertTrue(onEdt(() -> w.saveFile(w.selectedFile())));
        assertEquals("jello\n", Files.readString(f.toPath()));
    }

    @Test
    public void aCleanRoundTripThroughHexLeavesTheFileCleanAndKeepsMode() throws Exception {
        File f = file("data.json", "{\"a\": 1}\n");
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        click(w, "View", "Show as Text");
        assertEquals("{\"a\": 1}\n", w.selectedDocument().text());
        assertFalse(w.selectedFile().isDirty());
        assertEquals(org.fife.ui.rsyntaxtextarea.SyntaxConstants.SYNTAX_STYLE_JSON, w.selectedDocument().syntax());
        assertTrue(w.statusBar().encodingText().startsWith("UTF-8"));
        assertEquals(0, prompts.lossyDecodeAsked);
    }

    @Test
    public void unsavedTextBecomesUnsavedBytesAndStaysUnsaved() throws Exception {
        File f = file("a.txt", "abc\n");
        OcelotWindow w = windowWith(f);
        onEdt(() -> { w.selectedDocument().textArea().insert("X", 0); return null; });
        assertTrue(w.selectedFile().isDirty());
        click(w, "View", "Show as Hex");
        assertArrayEquals("Xabc\n".getBytes(), bytes(w));
        assertTrue(w.selectedFile().isDirty());
        assertEquals("the file on disk is untouched", "abc\n", Files.readString(f.toPath()));
        // Even if every edit is undone, the bytes still differ from the file
        type(w, "41");
        click(w, "Edit", "Undo");
        assertTrue(w.selectedFile().isDirty());
        click(w, "File", "Save");
        assertEquals("Xabc\n", Files.readString(f.toPath()));
        assertFalse(w.selectedFile().isDirty());
    }

    @Test
    public void aNewUntitledDocumentCanBeShownAsHexAndSaved() throws Exception {
        OcelotWindow w = newWindow();
        OpenFile fresh = onEdt(w::newFile);
        onEdt(() -> { fresh.document().textArea().append("hi"); return null; });
        click(w, "View", "Show as Hex");
        assertArrayEquals("hi".getBytes(), bytes(w));
        File target = new File(Files.createTempDirectory("ocelot-new").toFile(), "new.bin");
        prompts.saveTarget = target;
        click(w, "File", "Save");
        assertEquals("hi", Files.readString(target.toPath()));
        assertEquals("new.bin", w.selectedFile().name());
        assertFalse(w.selectedFile().isDirty());
    }

    @Test
    public void bytesThatAreNotValidTextAskBeforeSwitchingToText() throws Exception {
        File f = file("a.txt", "abc\n");
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        onEdt(() -> { view(w).setInsertMode(true); view(w).goTo(1); return null; });
        type(w, "FF"); // not valid UTF-8
        prompts.lossyDecode = false;
        click(w, "View", "Show as Text");
        assertEquals(1, prompts.lossyDecodeAsked);
        assertNotNull("declined: still hex", w.selectedHex());
        prompts.lossyDecode = true;
        click(w, "View", "Show as Text");
        assertEquals(2, prompts.lossyDecodeAsked);
        assertNull(w.selectedHex());
        assertTrue(w.selectedDocument().text().startsWith("a"));
    }

    @Test
    public void mixedLineEndingsAskBecauseTextModeWouldMakeThemAllTheSame() throws Exception {
        File f = file("a.txt", b('a', '\r', '\n', 'b', '\n'));
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        click(w, "View", "Show as Text");
        assertEquals(1, prompts.lossyDecodeAsked);
        assertEquals("a\nb\n", w.selectedDocument().text());
    }

    @Test
    public void aByteOrderMarkSurvivesTheRoundTrip() throws Exception {
        byte[] data = concat(b(0xEF, 0xBB, 0xBF), "hi\n".getBytes());
        File f = file("bom.txt", data);
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        assertArrayEquals(data, bytes(w));
        click(w, "View", "Show as Text");
        assertEquals("hi\n", w.selectedDocument().text());
        assertEquals("UTF-8 with BOM", w.selectedDocument().encoding().label());
        assertEquals(0, prompts.lossyDecodeAsked);
    }

    private static byte[] concat(byte[] a, byte[] c) {
        byte[] out = new byte[a.length + c.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(c, 0, out, a.length, c.length);
        return out;
    }

    @Test
    public void theCaretFollowsTheSwitchBackToText() throws Exception {
        File f = file("a.txt", "h\u00e9llo\nworld\n");
        OcelotWindow w = windowWith(f);
        click(w, "View", "Show as Hex");
        onEdt(() -> { view(w).goTo(7); return null; }); // h(1) e-acute(2) llo(3) newline(1), then the w
        click(w, "View", "Show as Text");
        assertEquals(6, w.selectedDocument().textArea().getCaretPosition());
        assertEquals("L: 2  C: 1", w.statusBar().positionText());
    }

    // ------------------------------------------------------------ find and go to

    @Test
    public void findSelectsTheMatchAndWrapsAround() throws Exception {
        File f = file("pat.bin", concat(b(0, 0, 0xDE, 0xAD, 0, 0), concat("hello".getBytes(), b(0xDE, 0xAD, 0))));
        OcelotWindow w = windowWith(f);
        click(w, "Search", "Find...");
        HexFindDialog d = w.hexFindDialog();
        assertNotNull(d);
        onEdt(() -> { d.setPattern("de ad", true, false); d.search(true); return null; });
        assertEquals(2, view(w).selectionStart());
        assertEquals(4, view(w).selectionEnd());
        onEdt(() -> { d.search(true); return null; });
        assertEquals(11, view(w).selectionStart());
        onEdt(() -> { d.search(true); return null; });
        assertEquals("wrapped to the first match", 2, view(w).selectionStart());
        assertTrue(d.statusText(), d.statusText().contains("starting over"));
        onEdt(() -> { d.search(false); return null; });
        assertEquals("backwards wraps to the last", 11, view(w).selectionStart());
        onEdt(() -> { d.setPattern("HELLO", false, true); view(w).goTo(0); d.search(true); return null; });
        assertEquals(6, view(w).selectionStart());
        assertEquals(11, view(w).selectionEnd());
        onEdt(() -> { d.setPattern("nothing", false, false); d.search(true); return null; });
        assertEquals("Not found", d.statusText());
        onEdt(() -> { d.setPattern("zz", true, false); d.search(true); return null; });
        assertTrue(d.statusText(), d.statusText().startsWith("Type whole bytes"));
    }

    @Test
    public void findingTextUsesTheTextColumnsCharacterSet() throws Exception {
        File f = file("u.bin", concat(b(0, 1, 2, 3), "caf\u00e9".getBytes(StandardCharsets.UTF_8)));
        OcelotWindow w = windowWith(f);
        // The file is valid UTF-8 with non-ASCII text, so the column starts out as UTF-8
        assertEquals(HexTextEncoding.UTF_8, view(w).textEncoding());
        click(w, "Search", "Find...");
        HexFindDialog d = w.hexFindDialog();
        onEdt(() -> { w.setHexEncodingOfSelected(HexTextEncoding.ASCII); return null; });
        onEdt(() -> { d.setPattern("caf\u00e9", false, false); d.search(true); return null; });
        assertEquals("The text has a character that ASCII cannot hold", d.statusText());
        assertFalse(view(w).hasSelection());
        onEdt(() -> { w.setHexEncodingOfSelected(HexTextEncoding.UTF_8); d.search(true); return null; });
        assertEquals(4, view(w).selectionStart());
        assertEquals(9, view(w).selectionEnd());
    }

    @Test
    public void goToOffsetAcceptsDecimalHexAndRelativeValues() throws Exception {
        OcelotWindow w = windowWith(binary());
        prompts.offset = "0x0A";
        click(w, "Search", "Go to Offset...");
        assertEquals(10, view(w).caret());
        prompts.offset = "+4";
        click(w, "Search", "Go to Offset...");
        assertEquals(14, view(w).caret());
        prompts.offset = "999";
        click(w, "Search", "Go to Offset...");
        assertEquals(18, view(w).caret());
        prompts.offset = "not a number";
        click(w, "Search", "Go to Offset...");
        assertEquals("unchanged", 18, view(w).caret());
        prompts.offset = null;
        click(w, "Search", "Go to Offset...");
        assertEquals(18, view(w).caret());
        // Not in hex mode: nothing to do
        OcelotWindow t = windowWith(file("a.txt", "x"));
        assertFalse(onEdt(() -> t.goToOffset(0)));
    }

    @Test
    public void theGoToShortcutBelongsToWhicheverGoToAppliesToTheMode() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "x\ny\n"));
        openMenu(w, "Search");
        assertNotNull(find(w, "Search", "Go to Line...").getAccelerator());
        assertNull(find(w, "Search", "Go to Offset...").getAccelerator());
        click(w, "View", "Show as Hex");
        openMenu(w, "Search");
        assertNull(find(w, "Search", "Go to Line...").getAccelerator());
        assertNotNull(find(w, "Search", "Go to Offset...").getAccelerator());
    }

    // ------------------------------------------------------------ clipboard, menus, theme

    @Test
    public void selectAllCopyAndPasteWorkThroughTheEditMenu() throws Exception {
        Assume.assumeFalse("needs a clipboard", GraphicsEnvironment.isHeadless());
        OcelotWindow w = windowWith(binary());
        click(w, "Edit", "Select All");
        assertEquals(0, view(w).selectionStart());
        assertEquals(18, view(w).selectionEnd());
        onEdt(() -> { view(w).select(1, 3); return null; });
        click(w, "Edit", "Copy");
        String copied;
        try {
            copied = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
        } catch (Exception e) {
            Assume.assumeNoException("clipboard is not available", e);
            return;
        }
        assertEquals("11 22 33", copied);
        onEdt(() -> { view(w).goTo(10); return null; });
        click(w, "Edit", "Paste");
        assertArrayEquals(b(0x11, 0x22, 0x33), Arrays.copyOfRange(bytes(w), 10, 13));
        assertEquals(18, w.selectedHex().table().length());
        assertEquals(13, view(w).caret());

        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection("DE AD"), null);
        onEdt(() -> { view(w).setInsertMode(true); view(w).goTo(0); return null; });
        click(w, "Edit", "Paste");
        assertEquals(20, w.selectedHex().table().length());
        assertEquals(0xDE, bytes(w)[0] & 0xFF);
        click(w, "Edit", "Cut");
        assertEquals(20, w.selectedHex().table().length()); // nothing was selected, so nothing was cut
    }

    @Test
    public void replaceAndPrintExplainThemselvesInHexMode() throws Exception {
        OcelotWindow w = windowWith(binary());
        click(w, "Search", "Replace...");
        click(w, "File", "Print...");
        assertEquals(2, prompts.infos.size());
        assertTrue(prompts.infos.get(0), prompts.infos.get(0).contains("Replace works on text"));
        assertTrue(prompts.infos.get(1), prompts.infos.get(1).contains("Printing works on text"));
    }

    @Test
    public void reopenWithEncodingExplainsItselfInHexMode() throws Exception {
        OcelotWindow w = windowWith(binary());
        onEdt(() -> { w.reopenWithEncoding(w.selectedFile(), TextEncoding.UTF_8); return null; });
        assertEquals(1, prompts.infos.size());
        assertArrayEquals(b(0x00, 0x11), Arrays.copyOf(bytes(w), 2));
    }

    @Test
    public void theThemeAndHexCaseSettingsReachTheHexEditor() throws Exception {
        OcelotWindow w = windowWith(binary());
        onEdt(() -> { view(w).select(0, 0); return null; });
        assertEquals(Theme.LIGHT.editorBackground, view(w).focusTarget().getBackground());
        click(w, "View", "Toggle Dark Mode");
        assertEquals(Theme.DARK.editorBackground, view(w).focusTarget().getBackground());

        Preferences p = Preferences.load();
        p.setHexUppercase(false);
        p.save();
        click(w, "View", "Toggle Dark Mode"); // re-reads the settings in every window
        onEdt(() -> { view(w).select(10, 2); return null; });
        assertEquals("aa bb", view(w).copyText());
        p = Preferences.load();
        p.setHexUppercase(true);
        p.save();
        click(w, "View", "Toggle Dark Mode");
        assertEquals("AA BB", view(w).copyText());
    }
}
