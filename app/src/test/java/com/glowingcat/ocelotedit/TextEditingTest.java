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

import java.awt.event.WindowEvent;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.Test;

/** Opening, editing, saving and reloading text files in real windows. */
public class TextEditingTest extends WindowTestBase {

    private static TextDocument doc(OcelotWindow w) {
        return w.selectedDocument();
    }

    private OcelotWindow windowWith(File... files) throws Exception {
        OcelotWindow w = newWindow();
        for (File f : files) assertTrue(onEdt(() -> w.openFile(f)));
        return w;
    }

    private static void type(OcelotWindow w, String text) throws Exception {
        onEdt(() -> { doc(w).textArea().insert(text, 0); return null; });
    }

    // ------------------------------------------------------------ opening

    @Test
    public void aTextFileOpensWithItsTextSyntaxAndStatus() throws Exception {
        OcelotWindow w = windowWith(file("data.json", "{\"a\": 1}\n"));
        assertEquals("{\"a\": 1}\n", doc(w).text());
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JSON, doc(w).syntax());
        EditorStatusBar s = w.statusBar();
        assertTrue(s.syntaxText(), s.syntaxText().startsWith("JSON"));
        assertTrue(s.encodingText(), s.encodingText().startsWith("UTF-8"));
        assertTrue(s.lineEndingText(), s.lineEndingText().startsWith("Unix (LF)"));
        assertEquals("L: 1  C: 1", s.positionText());
        assertEquals("9 chars  2 words  2 lines", s.countsText());
        assertTrue(s.savedText(), s.savedText().startsWith("Saved: 20"));
        assertEquals(w.selectedFile().file().getAbsolutePath(), w.pathText());
        assertFalse(w.selectedFile().isDirty());
    }

    @Test
    public void theStatusBarFollowsTheCaretAndTheSelection() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "a\nbc\nd"));
        onEdt(() -> { assertTrue(w.goToLine(2)); return null; });
        assertEquals("L: 2  C: 1", w.statusBar().positionText());
        onEdt(() -> { doc(w).textArea().setCaretPosition(3); return null; });
        assertEquals("L: 2  C: 2", w.statusBar().positionText());
        onEdt(() -> { doc(w).textArea().select(0, 4); return null; });
        assertEquals("L: 2  C: 3", w.statusBar().positionText());
        Thread.sleep(400); // the counts follow the selection after a short pause
        onEdt(() -> null);
        assertEquals("4 chars  2 words  2 lines", w.statusBar().countsText());
    }

    @Test
    public void severalFilesKeepTheirOwnTextAndState() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "alpha"), file("b.txt", "beta"));
        assertEquals("beta", doc(w).text());
        onEdt(() -> { w.selectedFile(); return null; });
        OpenFile a = w.openFiles().get(0);
        OpenFile b = w.openFiles().get(1);
        onEdt(() -> { a.document().textArea().insert("X", 0); return null; });
        assertTrue(a.isDirty());
        assertFalse(b.isDirty());
        assertEquals("Xalpha", a.document().text());
        assertEquals("beta", b.document().text());
    }

    @Test
    public void binaryImageAndOversizedFilesOpenAsBytesNotText() throws Exception {
        File bin = file("blob.bin", new byte[]{1, 2, 0, 3, 0, 0, 4});
        File png = file("pic.png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0});
        File big = file("huge.txt", "x");
        try (RandomAccessFile raf = new RandomAccessFile(big, "rw")) {
            byte[] text = new byte[FileKind.SNIFF_BYTES];
            java.util.Arrays.fill(text, (byte) 'a');
            raf.write(text);
            raf.setLength(TextDocument.MAX_BYTES + 1024);
        }
        OcelotWindow w = windowWith(bin, png, big);
        List<OpenFile> open = w.openFiles();
        assertEquals(FileKind.BINARY, open.get(0).kind());
        assertEquals(FileKind.RASTER_IMAGE, open.get(1).kind());
        assertEquals(FileKind.TEXT, open.get(2).kind());
        for (OpenFile f : open) {
            assertNull(f.name(), f.document());
            assertNotNull(f.name(), f.hex());
        }
        assertEquals(7, open.get(0).hex().table().length());
        assertEquals(TextDocument.MAX_BYTES + 1024, open.get(2).hex().table().length());
        assertTrue(w.statusBar().isHexMode());
        assertEquals("Hex", w.statusBar().syntaxText());
        assertFalse(w.statusBar().syntaxButtonEnabled());
    }

    @Test
    public void aNewDocumentIsEmptyUntitledAndNumbered() throws Exception {
        OcelotWindow w = newWindow();
        OpenFile one = onEdt(w::newFile);
        OpenFile two = onEdt(w::newFile);
        assertEquals("Untitled", one.name());
        assertEquals("Untitled 2", two.name());
        assertTrue(one.isUntitled());
        assertFalse(one.isDirty());
        assertEquals("", one.document().text());
        assertEquals("(not saved yet)", w.pathText());
        assertEquals("OcelotEdit - Untitled 2", w.frame().getTitle());
        assertEquals("Saved: not yet", w.statusBar().savedText());
    }

    // ------------------------------------------------------------ saving

    @Test
    public void editingMarksTheFileUnsavedAndSavingKeepsCrLfLineEndings() throws Exception {
        File f = file("crlf.txt", "a\r\nb\r\n");
        OcelotWindow w = windowWith(f);
        assertTrue(w.statusBar().lineEndingText().startsWith("Windows (CRLF)"));
        type(w, "X");
        assertTrue(w.selectedFile().isDirty());
        assertEquals("\u2022 crlf.txt", w.selectedFile().toString());
        click(w, "File", "Save");
        assertEquals("Xa\r\nb\r\n", Files.readString(f.toPath()));
        assertFalse(w.selectedFile().isDirty());
        assertEquals("crlf.txt", w.selectedFile().toString());
    }

    @Test
    public void savingKeepsTheOriginalEncodingAndByteOrderMark() throws Exception {
        byte[] latin = "caf\u00e9\n".getBytes(Charset.forName("windows-1252"));
        File latinFile = file("latin.txt", latin);
        byte[] utf16 = concat(new byte[]{(byte) 0xFF, (byte) 0xFE}, "h\u00e9\n".getBytes(StandardCharsets.UTF_16LE));
        File utf16File = file("utf16.txt", utf16);
        byte[] bomUtf8 = concat(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, "\u65e5\n".getBytes(StandardCharsets.UTF_8));
        File bomFile = file("bom.txt", bomUtf8);

        OcelotWindow w = windowWith(latinFile, utf16File, bomFile);
        for (OpenFile f : w.openFiles()) {
            onEdt(() -> { f.document().textArea().append("!"); return null; });
        }
        for (OpenFile f : w.openFiles()) assertTrue(onEdt(() -> w.saveFile(f)));

        assertArrayEquals("caf\u00e9\n!".getBytes(Charset.forName("windows-1252")), Files.readAllBytes(latinFile.toPath()));
        assertArrayEquals(concat(new byte[]{(byte) 0xFF, (byte) 0xFE}, "h\u00e9\n!".getBytes(StandardCharsets.UTF_16LE)),
                Files.readAllBytes(utf16File.toPath()));
        assertArrayEquals(concat(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, "\u65e5\n!".getBytes(StandardCharsets.UTF_8)),
                Files.readAllBytes(bomFile.toPath()));
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    @Test
    public void saveAsGivesANewDocumentItsNameModeAndPlaceInTheRecentList() throws Exception {
        OcelotWindow w = newWindow();
        OpenFile f = onEdt(w::newFile);
        type(w, "{\"x\": 1}");
        assertTrue(f.isDirty());

        // Cancelling the save dialog saves nothing
        prompts.saveTarget = null;
        click(w, "File", "Save");
        assertTrue(f.isUntitled());
        assertTrue(f.isDirty());

        File target = new File(Files.createTempDirectory("ocelot-save").toFile(), "new.json");
        prompts.saveTarget = target;
        click(w, "File", "Save");
        assertEquals("{\"x\": 1}", Files.readString(target.toPath()));
        assertFalse(f.isUntitled());
        assertEquals("new.json", f.name());
        assertFalse(f.isDirty());
        assertEquals(SyntaxConstants.SYNTAX_STYLE_JSON, f.document().syntax());
        assertEquals("OcelotEdit - new.json", w.frame().getTitle());
        assertEquals(target.getAbsolutePath(), Preferences.getRecentFiles().get(0));
        // Once saved, Save writes to the same file without asking
        prompts.saveTarget = null;
        type(w, " ");
        click(w, "File", "Save");
        assertEquals(" {\"x\": 1}", Files.readString(target.toPath()));
    }

    @Test
    public void saveAsCannotOverwriteAnotherOpenDocument() throws Exception {
        File other = file("other.txt", "keep me");
        OcelotWindow w = windowWith(other);
        OpenFile fresh = onEdt(w::newFile);
        type(w, "new text");
        prompts.saveTarget = other;
        assertFalse(onEdt(() -> w.saveFileAs(fresh)));
        assertEquals("keep me", Files.readString(other.toPath()));
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("already open"));
        assertTrue(fresh.isUntitled());
    }

    @Test
    public void savingCharactersTheEncodingCannotHoldAsksFirst() throws Exception {
        File f = file("a.txt", "plain");
        OcelotWindow w = windowWith(f);
        onEdt(() -> { w.setEncodingOfSelected(new TextEncoding(StandardCharsets.US_ASCII, false)); return null; });
        assertTrue("changing the encoding is an unsaved change", w.selectedFile().isDirty());
        type(w, "caf\u00e9 ");
        prompts.lossy = false;
        assertFalse(onEdt(() -> w.saveFile(w.selectedFile())));
        assertEquals(1, prompts.lossyAsked);
        assertEquals("plain", Files.readString(f.toPath()));
        assertTrue(w.selectedFile().isDirty());

        prompts.lossy = true;
        assertTrue(onEdt(() -> w.saveFile(w.selectedFile())));
        assertEquals("caf? plain", Files.readString(f.toPath()));
    }

    @Test
    public void changingTheLineEndingOrModeFromTheStatusBarTakesEffect() throws Exception {
        File f = file("a.txt", "one\ntwo\n");
        OcelotWindow w = windowWith(f);
        onEdt(() -> { w.setLineEndingOfSelected(FileText.CR); return null; });
        assertTrue(w.selectedFile().isDirty());
        assertTrue(w.statusBar().lineEndingText().startsWith("Legacy Mac (CR)"));
        onEdt(() -> { w.setSyntaxOfSelected(SyntaxConstants.SYNTAX_STYLE_YAML); return null; });
        assertEquals(SyntaxConstants.SYNTAX_STYLE_YAML, doc(w).syntax());
        assertTrue(w.statusBar().syntaxText().startsWith("YAML"));
        assertTrue(onEdt(() -> w.saveFile(w.selectedFile())));
        assertEquals("one\rtwo\r", Files.readString(f.toPath()));
    }

    // ------------------------------------------------------------ closing

    @Test
    public void closingAnUnsavedFileOffersSaveDiscardOrCancel() throws Exception {
        File f = file("a.txt", "orig");
        OcelotWindow w = windowWith(f);
        type(w, "X");
        OpenFile open = w.selectedFile();

        prompts.saveChoices.add(Prompts.SaveChoice.CANCEL);
        assertFalse(onEdt(() -> w.closeFile(open)));
        assertEquals(1, w.openFiles().size());

        prompts.saveChoices.add(Prompts.SaveChoice.DISCARD);
        assertTrue(onEdt(() -> w.closeFile(open)));
        assertTrue(w.openFiles().isEmpty());
        assertEquals("orig", Files.readString(f.toPath()));
        assertEquals(List.of("a.txt", "a.txt"), prompts.saveAsked);

        OcelotWindow w2 = windowWith(f);
        type(w2, "Y");
        OpenFile open2 = w2.selectedFile();
        prompts.saveChoices.add(Prompts.SaveChoice.SAVE);
        assertTrue(onEdt(() -> w2.closeFile(open2)));
        assertEquals("Yorig", Files.readString(f.toPath()));
    }

    @Test
    public void ifTheSaveFailsOrIsCancelledTheFileStaysOpen() throws Exception {
        OcelotWindow w = newWindow();
        OpenFile fresh = onEdt(w::newFile);
        type(w, "text");
        prompts.saveTarget = null; // the save dialog is cancelled
        prompts.saveChoices.add(Prompts.SaveChoice.SAVE);
        assertFalse(onEdt(() -> w.closeFile(fresh)));
        assertEquals(1, w.openFiles().size());
    }

    @Test
    public void closingTheWindowAsksAboutEachUnsavedFileAndCanBeCancelled() throws Exception {
        File a = file("a.txt", "a");
        File b = file("b.txt", "b");
        OcelotWindow w = windowWith(a, b);
        for (OpenFile f : w.openFiles()) onEdt(() -> { f.document().textArea().insert("!", 0); return null; });

        prompts.saveChoices.add(Prompts.SaveChoice.CANCEL);
        onEdt(() -> { w.frame().dispatchEvent(new WindowEvent(w.frame(), WindowEvent.WINDOW_CLOSING)); return null; });
        assertTrue("the window stays open", OcelotWindow.openInstances.contains(w));
        assertEquals(1, prompts.saveAsked.size());

        prompts.saveChoices.add(Prompts.SaveChoice.SAVE);
        prompts.saveChoices.add(Prompts.SaveChoice.DISCARD);
        assertTrue(onEdt(w::confirmClose));
        assertEquals("!a", Files.readString(a.toPath()));
        assertEquals("b", Files.readString(b.toPath()));
    }

    // ------------------------------------------------------------ reloading

    @Test
    public void aFileChangedOnDiskIsReloadedWhenTheUserAgrees() throws Exception {
        File f = file("a.txt", "old");
        OcelotWindow w = windowWith(f);
        long before = f.lastModified();
        Files.writeString(f.toPath(), "new text");
        assertTrue(f.setLastModified(before + 10_000));

        onEdt(() -> { w.checkForExternalChanges(); return null; });
        assertEquals(List.of("a.txt"), prompts.reloadAsked);
        assertEquals("new text", doc(w).text());
        assertFalse(w.selectedFile().isDirty());

        // Nothing changed since: no second question
        onEdt(() -> { w.checkForExternalChanges(); return null; });
        assertEquals(1, prompts.reloadAsked.size());
    }

    @Test
    public void decliningTheReloadKeepsTheEditorsTextAndDoesNotAskAgain() throws Exception {
        File f = file("a.txt", "old");
        OcelotWindow w = windowWith(f);
        type(w, "mine ");
        prompts.reload = false;
        long before = f.lastModified();
        Files.writeString(f.toPath(), "theirs");
        f.setLastModified(before + 10_000);

        onEdt(() -> { w.checkForExternalChanges(); return null; });
        onEdt(() -> { w.checkForExternalChanges(); return null; });
        assertEquals(List.of("a.txt (unsaved)"), prompts.reloadAsked);
        assertEquals("mine old", doc(w).text());
        assertTrue(w.selectedFile().isDirty());
    }

    @Test
    public void revertDiscardsChangesAfterAskingAndStartsAgainWithCleanUndo() throws Exception {
        File f = file("a.txt", "orig");
        OcelotWindow w = windowWith(f);
        type(w, "edit ");
        prompts.revert = false;
        click(w, "File", "Revert to Saved");
        assertEquals("edit orig", doc(w).text());
        assertEquals(1, prompts.revertAsked);

        prompts.revert = true;
        click(w, "File", "Revert to Saved");
        assertEquals("orig", doc(w).text());
        assertFalse(w.selectedFile().isDirty());
        assertFalse("the undo history is gone", doc(w).textArea().canUndo());
    }

    @Test
    public void reopeningWithAnEncodingFixesAWronglyGuessedFile() throws Exception {
        File f = file("jp.txt", "\u65e5\u672c\u8a9e\n".getBytes(Charset.forName("Shift_JIS")));
        OcelotWindow w = windowWith(f);
        assertFalse("the guess is wrong", doc(w).text().startsWith("\u65e5\u672c\u8a9e"));
        TextEncoding sjis = TextEncoding.choices().stream()
                .filter(e -> e.charset().name().equals("Shift_JIS")).findFirst().orElseThrow();
        onEdt(() -> { w.reopenWithEncoding(w.selectedFile(), sjis); return null; });
        assertEquals("\u65e5\u672c\u8a9e\n", doc(w).text());
        assertTrue(w.statusBar().encodingText(), w.statusBar().encodingText().startsWith("Shift_JIS"));
        assertFalse(w.selectedFile().isDirty());
    }

    // ------------------------------------------------------------ edit menu and view

    @Test
    public void undoAndRedoFromTheEditMenu() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "base"));
        type(w, "one ");
        click(w, "Edit", "Undo");
        assertEquals("base", doc(w).text());
        click(w, "Edit", "Redo");
        assertEquals("one base", doc(w).text());
    }

    @Test
    public void tabsAndSpacesCanBeConvertedAndUndone() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "\tx\n\t\ty\n"));
        click(w, "Edit", "Convert Tabs to Spaces");
        assertEquals("    x\n        y\n", doc(w).text());
        assertTrue(w.selectedFile().isDirty());
        click(w, "Edit", "Convert Spaces to Tabs");
        assertEquals("\tx\n\t\ty\n", doc(w).text());
        click(w, "Edit", "Undo");
        assertEquals("    x\n        y\n", doc(w).text());
    }

    @Test
    public void goToLineMovesTheCaretAndClamps() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "1\n2\n3\n4"));
        prompts.line = "3";
        click(w, "Search", "Go to Line...");
        assertEquals("L: 3  C: 1", w.statusBar().positionText());
        prompts.line = "99";
        click(w, "Search", "Go to Line...");
        assertEquals("L: 4  C: 1", w.statusBar().positionText());
        prompts.line = "not a number";
        click(w, "Search", "Go to Line..."); // beeps, does not throw
        assertEquals("L: 4  C: 1", w.statusBar().positionText());
        OcelotWindow empty = newWindow();
        assertFalse(onEdt(() -> empty.goToLine(1)));
    }

    @Test
    public void wordWrapAndInvisibleCharactersApplyToOpenAndLaterFiles() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "one"));
        click(w, "View", "Word Wrap");
        click(w, "View", "Show Invisible Characters");
        assertTrue(w.isWordWrap() && w.isInvisiblesVisible());
        assertTrue(doc(w).textArea().getLineWrap());
        assertTrue(doc(w).textArea().isWhitespaceVisible());
        onEdt(() -> w.openFile(fileUnchecked("b.txt", "two")));
        assertTrue(doc(w).textArea().getLineWrap());
        assertTrue(doc(w).textArea().isWhitespaceVisible());
        click(w, "View", "Word Wrap");
        assertFalse(w.openFiles().get(0).document().textArea().getLineWrap());
    }

    private File fileUnchecked(String name, String content) {
        try {
            return file(name, content);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void theDarkThemeRestylesEveryEditor() throws Exception {
        OcelotWindow w = windowWith(file("a.txt", "x"), file("b.txt", "y"));
        assertEquals(Theme.LIGHT.editorBackground, doc(w).textArea().getBackground());
        click(w, "View", "Toggle Dark Mode");
        for (OpenFile f : w.openFiles()) {
            assertEquals(Theme.DARK.editorBackground, f.document().textArea().getBackground());
        }
        assertEquals(Theme.DARK.panelBackground, w.statusBar().getBackground());
        click(w, "View", "Toggle Dark Mode");
        assertEquals(Theme.LIGHT.editorBackground, doc(w).textArea().getBackground());
    }

    @Test
    public void fontAndTabSettingsReachTheEditorsInEveryWindow() throws Exception {
        OcelotWindow first = windowWith(file("a.txt", "x"));
        OcelotWindow second = windowWith(file("b.txt", "y"));
        Preferences p = Preferences.load();
        p.setEditorFontSize(22);
        p.setTabSize(2);
        p.setUseTabs(true);
        p.save();
        // The dark mode button re-reads the settings for all windows
        click(second, "View", "Toggle Dark Mode");
        for (OcelotWindow w : List.of(first, second)) {
            assertEquals(22, doc(w).textArea().getFont().getSize());
            assertEquals(2, doc(w).textArea().getTabSize());
            assertFalse(doc(w).textArea().getTabsEmulated());
        }
        assertNotNull(Preferences.load());
    }
}
