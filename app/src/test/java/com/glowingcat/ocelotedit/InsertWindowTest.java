/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.plugins.PathValue;
import com.glowingcat.ocelotedit.plugins.PluginFiles;
import com.glowingcat.ocelotedit.plugins.PluginJob;
import java.awt.Component;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The Insert example plugin in a real window: what goes in goes at the caret or over the selection, and nothing else changes. */
public class InsertWindowTest extends WindowTestBase {

    @Before
    public void install() throws Exception {
        PluginJob.synchronous = true;
        File plugins = new File(home.toFile(), ".config/glowingcat/ocelotedit/plugins");
        plugins.mkdirs();
        PluginFiles.zipOf(new File("../plugins/insert"), new File(plugins, "com.glowingcat.insert.zip"));
    }

    @After
    public void restoreJobs() {
        PluginJob.synchronous = false;
    }

    private OcelotWindow windowWith(String text) throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(file("a.txt", text))));
        return w;
    }

    private static JMenuItem item(OcelotWindow w, String... path) throws Exception {
        return onEdt(() -> {
            Component[] level = null;
            for (int i = 0; i < w.menuBar().getMenuCount(); i++) if (w.menuBar().getMenu(i).getText().equals(path[0])) level = w.menuBar().getMenu(i).getMenuComponents();
            JMenuItem found = null;
            for (int d = 1; d < path.length; d++) {
                found = null;
                for (Component c : level) if (c instanceof JMenuItem mi && path[d].equals(mi.getText())) found = mi;
                if (found == null) throw new AssertionError("No item " + path[d]);
                if (found instanceof JMenu m) level = m.getMenuComponents();
            }
            return found;
        });
    }

    private static void run(OcelotWindow w, String command) throws Exception {
        openMenu(w, "Plugins");
        JMenuItem item = item(w, "Plugins", "Insert", command);
        onEdt(() -> { item.doClick(0); return null; });
    }

    private static String text(OcelotWindow w) throws Exception {
        return onEdt(() -> w.selectedDocument().textArea().getText());
    }

    private static void caret(OcelotWindow w, int position) throws Exception {
        onEdt(() -> { w.selectedDocument().textArea().setCaretPosition(position); return null; });
    }

    private static int caretNow(OcelotWindow w) throws Exception {
        return onEdt(() -> w.selectedDocument().textArea().getCaretPosition());
    }

    // ------------------------------------------------------------ the menu

    @Test
    public void theInsertMenuHasTheCommandsAndSeparatorsAsAsked() throws Exception {
        OcelotWindow w = windowWith("x");
        openMenu(w, "Plugins");
        JMenu insert = (JMenu) item(w, "Plugins", "Insert");
        List<String> labels = onEdt(() -> {
            List<String> out = new ArrayList<>();
            for (Component c : insert.getMenuComponents()) out.add(c instanceof JMenuItem mi ? mi.getText() : "-");
            return out;
        });
        assertEquals(List.of("File Contents...", "File/Folder Path...", "Folder Listing...", "-", "Lorem Ipsum...", "-",
                "Current Date (short)", "Current Date (long)", "Current Time (short)", "Current Time (long)",
                "Timestamp (short)", "Timestamp (full)", "Unique Identifier", "-", "Emoji from shortcode..."), labels);
    }

    // ------------------------------------------------------------ insert, not replace

    @Test
    public void withNothingSelectedTheTextGoesAtTheCaretAndTheRestStaysPut() throws Exception {
        OcelotWindow w = windowWith("hello world\nsecond line\n");
        caret(w, 5);
        LocalDate before = LocalDate.now();
        run(w, "Current Date (short)");
        LocalDate after = LocalDate.now();
        String t = text(w);
        assertTrue(t, t.startsWith("hello") && t.endsWith(" world\nsecond line\n"));
        String date = t.substring(5, t.length() - " world\nsecond line\n".length());
        assertTrue(date, date.equals(before.toString()) || date.equals(after.toString()));
        assertEquals("the caret is after what was inserted", 5 + date.length(), caretNow(w));
        assertTrue(onEdt(() -> w.selectedFile().isDirty()));
        assertEquals("nothing is selected afterwards", null, onEdt(() -> w.selectedDocument().textArea().getSelectedText()));
    }

    @Test
    public void aSelectionIsReplacedByWhatIsInserted() throws Exception {
        OcelotWindow w = windowWith("hello world again");
        onEdt(() -> { w.selectedDocument().textArea().select(6, 11); return null; });
        prompts.forms.add(Map.of("shortcode", "tada"));
        run(w, "Emoji from shortcode...");
        assertEquals("hello \uD83C\uDF89 again", text(w));
        assertEquals(6 + 2, caretNow(w));
    }

    @Test
    public void oneUndoTakesTheInsertionBack() throws Exception {
        OcelotWindow w = windowWith("a\nb\n");
        caret(w, 2);
        prompts.forms.add(Map.of("unit", "Paragraphs", "count", 3.0, "classic", true));
        run(w, "Lorem Ipsum...");
        assertTrue(text(w).length() > 300);
        assertEquals(3, text(w).substring(2, text(w).length() - 2).split("\n\n").length);
        onEdt(() -> { w.selectedDocument().textArea().undoLastAction(); return null; });
        assertEquals("a\nb\n", text(w));
    }

    @Test
    public void anEmptyDocumentTakesTheInsertion() throws Exception {
        OcelotWindow w = windowWith("");
        run(w, "Unique Identifier");
        assertTrue(text(w), text(w).matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"));
    }

    @Test
    public void insertingTwiceAtTheEndKeepsGoing() throws Exception {
        OcelotWindow w = windowWith("");
        prompts.forms.add(Map.of("shortcode", "heart"));
        prompts.forms.add(Map.of("shortcode", "rocket"));
        run(w, "Emoji from shortcode...");
        run(w, "Emoji from shortcode...");
        assertEquals("\u2764\uFE0F\uD83D\uDE80", text(w));
    }

    // ------------------------------------------------------------ files, folders, dialogs

    @Test
    public void fileContentsAreInsertedAtTheCaretWithoutCarriageReturns() throws Exception {
        File f = new File(PluginFiles.tempDir(), "snippet.txt");
        Files.write(f.toPath(), "line one\r\nline two\r\n".getBytes(StandardCharsets.UTF_8));
        OcelotWindow w = windowWith("before|after");
        caret(w, 7);
        prompts.forms.add(Map.of("file", PathValue.of(f, "text")));
        run(w, "File Contents...");
        assertEquals("before|line one\nline two\nafter", text(w));
        assertFalse(text(w).contains("\r"));
        assertEquals("the dialog was the file one", List.of("Insert: Insert File Contents"), prompts.formsAsked);
    }

    @Test
    public void aFileThatIsNotTextIsReportedAndNothingChanges() throws Exception {
        File f = new File(PluginFiles.tempDir(), "data.bin");
        Files.write(f.toPath(), new byte[]{1, 0, 2});
        OcelotWindow w = windowWith("keep");
        prompts.forms.add(Map.of("file", PathValue.of(f, "text")));
        run(w, "File Contents...");
        assertEquals("keep", text(w));
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("is not a text file"));
    }

    @Test
    public void aPathIsInsertedInTheStyleChosen() throws Exception {
        File dir = PluginFiles.tempDir();
        File f = new File(dir, "report.txt");
        Files.writeString(f.toPath(), "x");
        OcelotWindow w = windowWith("[]");
        caret(w, 1);
        prompts.forms.add(Map.of("item", PathValue.of(f, "none"), "style", "Name only"));
        run(w, "File/Folder Path...");
        assertEquals("[report.txt]", text(w));
        prompts.forms.add(Map.of("item", PathValue.of(dir, "none"), "style", "Full path"));
        run(w, "File/Folder Path...");
        assertEquals("[report.txt" + dir.getAbsolutePath() + "]", text(w));
    }

    @Test
    public void aFolderListingIsInserted() throws Exception {
        File dir = PluginFiles.tempDir();
        Files.writeString(new File(dir, "b.txt").toPath(), "x");
        Files.writeString(new File(dir, "a.txt").toPath(), "x");
        new File(dir, "sub").mkdir();
        OcelotWindow w = windowWith("Files:\n");
        caret(w, 7);
        prompts.forms.add(Map.of("folder", PathValue.of(dir, "listing"), "format", "Names", "folders", true, "hidden", false));
        run(w, "Folder Listing...");
        assertEquals("Files:\na.txt\nb.txt\nsub/", text(w));
    }

    @Test
    public void cancellingTheDialogInsertsNothing() throws Exception {
        OcelotWindow w = windowWith("same");
        run(w, "Lorem Ipsum..."); // no answers queued: the dialog is cancelled
        assertEquals("same", text(w));
        assertFalse(onEdt(() -> w.selectedFile().isDirty()));
        assertTrue(prompts.errors.isEmpty());
    }

    @Test
    public void aShortcodeThatFitsSeveralEmojiListsThem() throws Exception {
        OcelotWindow w = windowWith("same");
        prompts.forms.add(Map.of("shortcode", "smi"));
        run(w, "Emoji from shortcode...");
        assertEquals("same", text(w));
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains(":smile:") && prompts.errors.get(0).contains("Type more"));
    }

    // ------------------------------------------------------------ commands that replace still do

    @Test
    public void aCommandThatIsNotAnInsertStillReplacesTheWholeDocument() throws Exception {
        File plugins = new File(home.toFile(), ".config/glowingcat/ocelotedit/plugins");
        PluginFiles.folder(plugins, "upper", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("up", "Up", "{\"label\":\"Shout\",\"function\":\"f\"}"),
                "main.js", "function f(t, o, c) { return c.mode + ':' + t.toUpperCase(); }"));
        OcelotWindow w = windowWith("abc");
        openMenu(w, "Plugins");
        JMenuItem shout = item(w, "Plugins", "Shout");
        onEdt(() -> { shout.doClick(0); return null; });
        assertEquals("replace:ABC", text(w));
    }
}
