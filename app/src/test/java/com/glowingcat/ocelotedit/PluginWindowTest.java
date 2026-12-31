/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.plugins.PluginFiles;
import com.glowingcat.ocelotedit.plugins.PluginJob;
import java.awt.Component;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The Plugins menu and the Manage Plugins dialog in real windows. */
public class PluginWindowTest extends WindowTestBase {

    private File pluginsDir;

    @Before
    public void plugins() {
        PluginJob.synchronous = true;
        pluginsDir = new File(home.toFile(), ".config/glowingcat/ocelotedit/plugins");
    }

    @After
    public void restoreJobs() {
        PluginJob.synchronous = false;
    }

    private void installExamples() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.zipOf(new File("../plugins/sort-lines"), new File(pluginsDir, "sort-lines.zip"));
        PluginFiles.zipOf(new File("../plugins/text-case"), new File(pluginsDir, "text-case.zip"));
        PluginFiles.folder(pluginsDir, "line-wrap-dev", folderFiles(new File("../plugins/line-wrap")));
    }

    private static Map<String, String> folderFiles(File dir) throws Exception {
        Map<String, String> files = new java.util.LinkedHashMap<>();
        try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(dir.toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk::iterator) {
                if (java.nio.file.Files.isRegularFile(p) && !p.getFileName().toString().startsWith(".")) files.put(dir.toPath().relativize(p).toString().replace('\\', '/'), java.nio.file.Files.readString(p));
            }
        }
        return files;
    }

    /** The item at a path in the menu bar, such as ("Plugins", "Text Case", "Uppercase"). */
    private static JMenuItem menuItem(OcelotWindow w, String... path) throws Exception {
        return onEdt(() -> {
            JMenuBar bar = w.menuBar();
            Component[] level = null;
            for (int i = 0; i < bar.getMenuCount(); i++) if (bar.getMenu(i).getText().equals(path[0])) level = bar.getMenu(i).getMenuComponents();
            if (level == null) throw new AssertionError("No menu " + path[0]);
            JMenuItem found = null;
            for (int d = 1; d < path.length; d++) {
                found = null;
                for (Component c : level) {
                    if (c instanceof JMenuItem mi && path[d].equals(mi.getText())) found = mi;
                }
                if (found == null) throw new AssertionError("No item " + path[d] + " in " + String.join(" > ", path));
                if (found instanceof JMenu m) level = m.getMenuComponents();
            }
            return found;
        });
    }

    private static List<String> labels(OcelotWindow w, String... path) throws Exception {
        return onEdt(() -> {
            JMenuBar bar = w.menuBar();
            Component[] level = null;
            for (int i = 0; i < bar.getMenuCount(); i++) if (bar.getMenu(i).getText().equals(path[0])) level = bar.getMenu(i).getMenuComponents();
            for (int d = 1; d < path.length; d++) {
                for (Component c : level) if (c instanceof JMenu m && path[d].equals(m.getText())) level = m.getMenuComponents();
            }
            List<String> out = new ArrayList<>();
            for (Component c : level) out.add(c instanceof JMenuItem mi ? mi.getText() : "-");
            return out;
        });
    }

    private static void run(OcelotWindow w, String... path) throws Exception {
        openMenu(w, "Plugins");
        JMenuItem item = menuItem(w, path);
        onEdt(() -> { item.doClick(0); return null; });
    }

    private OcelotWindow windowWithText(String text) throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(file("a.txt", text))));
        return w;
    }

    private static String text(OcelotWindow w) throws Exception {
        return onEdt(() -> w.selectedDocument().textArea().getText());
    }

    // ------------------------------------------------------------ the menu

    @Test
    public void theMenuSitsBetweenSearchAndViewWithManagePluginsFirst() throws Exception {
        OcelotWindow w = newWindow();
        openMenu(w, "Plugins");
        List<String> top = onEdt(() -> {
            List<String> names = new ArrayList<>();
            for (int i = 0; i < w.menuBar().getMenuCount(); i++) names.add(w.menuBar().getMenu(i).getText());
            return names;
        });
        int plugins = top.indexOf("Plugins");
        assertEquals("Search", top.get(plugins - 1));
        assertEquals("View", top.get(plugins + 1));
        assertEquals(List.of("Manage Plugins...", "-", "No plugins installed"), labels(w, "Plugins"));
        assertTrue(menuItem(w, "Plugins", "Manage Plugins...").isEnabled());
        assertFalse(menuItem(w, "Plugins", "No plugins installed").isEnabled());
    }

    @Test
    public void installedPluginsAppearAsItemsAndSubmenus() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("x");
        openMenu(w, "Plugins");
        assertEquals(List.of("Manage Plugins...", "-", "Line Wrap", "Sort Lines...", "Text Case"), labels(w, "Plugins"));
        assertEquals(List.of("Capitalize lines", "Capitalize sentences", "Title Case", "Lowercase", "Uppercase"), labels(w, "Plugins", "Text Case"));
        assertEquals(List.of("Wrap...", "Unwrap"), labels(w, "Plugins", "Line Wrap"));
        assertTrue(menuItem(w, "Plugins", "Sort Lines...").isEnabled());
    }

    @Test
    public void aBrokenPluginDoesNotBreakTheMenu() throws Exception {
        installExamples();
        PluginFiles.zip(pluginsDir, "broken.zip", null, PluginFiles.files("plugin.json", "{oops"));
        OcelotWindow w = windowWithText("x");
        openMenu(w, "Plugins");
        assertEquals(List.of("Manage Plugins...", "-", "Line Wrap", "Sort Lines...", "Text Case"), labels(w, "Plugins"));
    }

    @Test
    public void commandsAreOffWithoutATextDocument() throws Exception {
        installExamples();
        OcelotWindow w = newWindow();
        openMenu(w, "Plugins");
        assertFalse(menuItem(w, "Plugins", "Sort Lines...").isEnabled());
        assertFalse(menuItem(w, "Plugins", "Text Case", "Uppercase").isEnabled());
        assertTrue(menuItem(w, "Plugins", "Manage Plugins...").isEnabled());

        assertTrue(onEdt(() -> w.openFile(file("data.bin", new byte[]{0, 1, 2, 3}))));
        openMenu(w, "Plugins");
        assertFalse("the hex editor has no text to give", menuItem(w, "Plugins", "Text Case", "Uppercase").isEnabled());

        assertTrue(onEdt(() -> w.openFile(file("b.txt", "text"))));
        openMenu(w, "Plugins");
        assertTrue(menuItem(w, "Plugins", "Text Case", "Uppercase").isEnabled());
    }

    // ------------------------------------------------------------ running commands

    @Test
    public void aCommandChangesTheSelectionAndKeepsItSelected() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("hello world again");
        onEdt(() -> { w.selectedDocument().textArea().select(6, 11); return null; });
        run(w, "Plugins", "Text Case", "Uppercase");
        assertEquals("hello WORLD again", text(w));
        assertEquals("WORLD", onEdt(() -> w.selectedDocument().textArea().getSelectedText()));
        assertTrue(onEdt(() -> w.selectedFile().isDirty()));
    }

    @Test
    public void withNoSelectionTheWholeDocumentIsUsed() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("the quick brown fox\nsecond line");
        onEdt(() -> { w.selectedDocument().textArea().setCaretPosition(24); return null; });
        run(w, "Plugins", "Text Case", "Title Case");
        assertEquals("The Quick Brown Fox\nSecond Line", text(w));
        assertEquals("the caret stays on its line", 1, (int) onEdt(() -> w.selectedDocument().textArea().getCaretLineNumber()));
    }

    @Test
    public void oneUndoBringsBackTheWholeChange() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("one\ntwo\nthree");
        run(w, "Plugins", "Text Case", "Uppercase");
        assertEquals("ONE\nTWO\nTHREE", text(w));
        onEdt(() -> { w.selectedDocument().textArea().undoLastAction(); return null; });
        assertEquals("one\ntwo\nthree", text(w));
    }

    @Test
    public void aCommandWithADialogGetsTheAnswers() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("banana\nApple\ncherry");
        prompts.forms.add(Map.of("order", "Descending", "numeric", false, "ignoreLeadingWhitespace", false, "caseSensitive", false));
        run(w, "Plugins", "Sort Lines...");
        assertEquals("cherry\nbanana\nApple", text(w));
        assertEquals(List.of("Sort Lines: Sort Lines"), prompts.formsAsked);
    }

    @Test
    public void cancellingTheDialogChangesNothing() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("b\na");
        // With no answers queued the test prompts behave as if the user pressed Cancel
        run(w, "Plugins", "Sort Lines...");
        assertEquals("b\na", text(w));
        assertEquals(1, prompts.formsAsked.size());
        assertFalse(onEdt(() -> w.selectedFile().isDirty()));
        assertTrue(prompts.errors.isEmpty());
    }

    @Test
    public void aPluginThatChangesNothingDoesNotMarkTheFileChanged() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("ALREADY UPPER");
        run(w, "Plugins", "Text Case", "Uppercase");
        assertFalse(onEdt(() -> w.selectedFile().isDirty()));
    }

    @Test
    public void aWrapDialogFromAFolderPluginWorks() throws Exception {
        installExamples();
        OcelotWindow w = windowWithText("the quick brown fox jumps over the lazy dog");
        prompts.forms.add(Map.of("width", 20.0));
        run(w, "Plugins", "Line Wrap", "Wrap...");
        assertEquals("the quick brown fox\njumps over the lazy\ndog", text(w));
        run(w, "Plugins", "Line Wrap", "Unwrap");
        assertEquals("the quick brown fox jumps over the lazy dog", text(w));
    }

    @Test
    public void aFailingPluginShowsItsMessageAndLeavesTheTextAlone() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.folder(pluginsDir, "bad", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("bad", "Bad One", "{\"label\":\"Fail\",\"function\":\"f\"}"),
                "main.js", "function f(t) {\n  throw new Error('no good');\n}"));
        OcelotWindow w = windowWithText("keep me");
        run(w, "Plugins", "Fail");
        assertEquals("keep me", text(w));
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("no good") && prompts.errors.get(0).contains("main.js"));
    }

    @Test
    public void theTimeLimitInSettingsStopsAPlugin() throws Exception {
        Preferences p = Preferences.load();
        p.setPluginTimeoutSeconds(1);
        p.save();
        pluginsDir.mkdirs();
        PluginFiles.folder(pluginsDir, "loop", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("loop", "Loop", "{\"label\":\"Spin\",\"function\":\"f\"}"),
                "main.js", "function f(t) { while (true) {} }"));
        OcelotWindow w = windowWithText("keep me");
        long start = System.currentTimeMillis();
        run(w, "Plugins", "Spin");
        long took = System.currentTimeMillis() - start;
        assertEquals("keep me", text(w));
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("more than 1 second "));
        assertTrue("stopped after the 1 second in Settings, not the default 10: " + took, took < 5000);
    }

    @Test
    public void aPluginThatReturnsTheWrongThingIsReported() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.folder(pluginsDir, "num", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("num", "Num", "{\"label\":\"Number\",\"function\":\"f\"}"),
                "main.js", "function f(t) { return 5; }"));
        OcelotWindow w = windowWithText("keep me");
        run(w, "Plugins", "Number");
        assertEquals("keep me", text(w));
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("must return text"));
    }

    @Test
    public void aPluginSeesTheFileAndTheSelectionState() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.folder(pluginsDir, "ctx", PluginFiles.files(
                "plugin.json", PluginFiles.manifest("ctx", "Ctx", "{\"label\":\"Context\",\"function\":\"f\"}"),
                "main.js", "function f(t, o, c) { return [c.fileName, c.selection, c.syntax, c.lineEnding, t].join('|'); }"));
        OcelotWindow w = newWindow();
        // A file with no line break at all gets the system's line ending, so the test file has one
        assertTrue(onEdt(() -> w.openFile(file("notes.json", "{}\n"))));
        run(w, "Plugins", "Context");
        assertEquals("notes.json|false|text/json|LF|{}\n", text(w));
    }

    // ------------------------------------------------------------ Manage Plugins

    @Test
    public void manageListsInstallsAndUninstalls() throws Exception {
        installExamples();
        OcelotWindow w = newWindow();
        click(w, "Plugins", "Manage Plugins...");
        ManagePluginsDialog d = w.pluginsDialog();
        assertNotNull(d);
        assertTrue(onEdt(d::isVisible));
        assertEquals(3, (int) onEdt(d::pluginCount));
        assertEquals("Line Wrap", onEdt(() -> d.plugin(0).displayName()));
        assertTrue(onEdt(() -> { d.select(0); return d.detailText(); }).contains("folder"));
        assertFalse("a folder cannot be uninstalled here", onEdt(d::isUninstallEnabled));
        assertTrue(onEdt(d::isRevealEnabled));

        File newZip = PluginFiles.zip(PluginFiles.tempDir(), "x.zip", null, PluginFiles.files(
                "plugin.json", PluginFiles.manifest("com.x.rot", "Rot", "{\"label\":\"Rot\",\"function\":\"f\"}"), "main.js", "function f(t){return t;}"));
        onEdt(() -> { d.install(newZip); return null; });
        assertEquals(4, (int) onEdt(d::pluginCount));
        assertTrue(new File(pluginsDir, "com.x.rot.zip").isFile());
        assertTrue(onEdt(d::isUninstallEnabled));
        assertTrue(onEdt(d::detailText).contains("Rot"));

        openMenu(w, "Plugins");
        assertTrue(labels(w, "Plugins").contains("Rot"));

        onEdt(() -> { d.uninstallSelected(); return null; });
        assertEquals(List.of("Rot"), prompts.uninstallAsked);
        assertFalse(new File(pluginsDir, "com.x.rot.zip").exists());
        assertEquals(3, (int) onEdt(d::pluginCount));
        openMenu(w, "Plugins");
        assertFalse(labels(w, "Plugins").contains("Rot"));
    }

    @Test
    public void decliningTheUninstallKeepsThePlugin() throws Exception {
        installExamples();
        OcelotWindow w = newWindow();
        click(w, "Plugins", "Manage Plugins...");
        ManagePluginsDialog d = w.pluginsDialog();
        onEdt(() -> {
            for (int i = 0; i < d.pluginCount(); i++) if (d.plugin(i).displayName().equals("Sort Lines")) d.select(i);
            return null;
        });
        prompts.uninstallPlugin = false;
        onEdt(() -> { d.uninstallSelected(); return null; });
        assertEquals(1, prompts.uninstallAsked.size());
        assertTrue(new File(pluginsDir, "sort-lines.zip").isFile());
        assertEquals(3, (int) onEdt(d::pluginCount));
    }

    @Test
    public void installingAnotherCopyAsksAboutReplacingIt() throws Exception {
        OcelotWindow w = newWindow();
        click(w, "Plugins", "Manage Plugins...");
        ManagePluginsDialog d = w.pluginsDialog();
        File one = PluginFiles.zip(PluginFiles.tempDir(), "v1.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"p\",\"name\":\"Pee\",\"version\":\"1.0\",\"script\":\"main.js\",\"menu\":{\"label\":\"P\",\"function\":\"f\"}}", "main.js", ""));
        File two = PluginFiles.zip(PluginFiles.tempDir(), "v2.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"p\",\"name\":\"Pee\",\"version\":\"2.0\",\"script\":\"main.js\",\"menu\":{\"label\":\"P\",\"function\":\"f\"}}", "main.js", ""));
        onEdt(() -> { d.install(one); return null; });
        assertTrue(prompts.replaceAsked.isEmpty());
        prompts.replacePlugin = false;
        onEdt(() -> { d.install(two); return null; });
        assertEquals(List.of("Pee 1.0 -> 2.0"), prompts.replaceAsked);
        assertTrue(onEdt(d::detailText).contains("1.0"));
        prompts.replacePlugin = true;
        onEdt(() -> { d.install(two); return null; });
        assertEquals(1, (int) onEdt(d::pluginCount));
        assertTrue(onEdt(d::detailText).contains("2.0"));
    }

    @Test
    public void aBadZipIsReportedNotInstalled() throws Exception {
        OcelotWindow w = newWindow();
        click(w, "Plugins", "Manage Plugins...");
        ManagePluginsDialog d = w.pluginsDialog();
        File bad = PluginFiles.zip(PluginFiles.tempDir(), "bad.zip", null, PluginFiles.files("readme.txt", "no plugin here"));
        onEdt(() -> { d.install(bad); return null; });
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("bad.zip"));
        assertEquals(0, (int) onEdt(d::pluginCount));
        assertTrue(onEdt(d::detailText).contains("No plugins are installed"));
        assertNull(w.pluginRegistry().dir().list() == null ? null : (w.pluginRegistry().dir().list().length == 0 ? null : "files"));
    }
}
