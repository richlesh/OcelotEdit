/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.plugins.PluginFiles;
import com.glowingcat.ocelotedit.plugins.PluginJob;
import java.awt.Component;
import java.io.File;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The "lines" and "selection" plugin modes, through the Comments example plugin in a real window. */
public class ModesWindowTest extends WindowTestBase {

    @Before
    public void install() throws Exception {
        PluginJob.synchronous = true;
        File plugins = new File(home.toFile(), ".config/glowingcat/ocelotedit/plugins");
        plugins.mkdirs();
        PluginFiles.zipOf(new File("../plugins/comments"), new File(plugins, "com.glowingcat.comments.zip"));
    }

    @After
    public void restoreJobs() {
        PluginJob.synchronous = false;
    }

    private OcelotWindow windowWith(String name, String text) throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(file(name, text))));
        return w;
    }

    private static void run(OcelotWindow w, String command) throws Exception {
        openMenu(w, "Plugins");
        JMenuItem item = onEdt(() -> {
            Component[] level = null;
            for (int i = 0; i < w.menuBar().getMenuCount(); i++) if (w.menuBar().getMenu(i).getText().equals("Plugins")) level = w.menuBar().getMenu(i).getMenuComponents();
            for (Component c : level) {
                if (c instanceof JMenu m && m.getText().equals("Comments")) {
                    for (Component d : m.getMenuComponents()) if (d instanceof JMenuItem mi && mi.getText().equals(command)) return mi;
                }
            }
            throw new AssertionError("No Comments > " + command);
        });
        onEdt(() -> { item.doClick(0); return null; });
    }

    private static String text(OcelotWindow w) throws Exception {
        return onEdt(() -> w.selectedDocument().textArea().getText());
    }

    private static void select(OcelotWindow w, int start, int end) throws Exception {
        onEdt(() -> { w.selectedDocument().textArea().select(start, end); return null; });
    }

    private static String selected(OcelotWindow w) throws Exception {
        return onEdt(() -> w.selectedDocument().textArea().getSelectedText());
    }

    @Test
    public void withNoSelectionTheCaretLineIsToggled() throws Exception {
        OcelotWindow w = windowWith("A.java", "int a;\nint b;\nint c;\n");
        onEdt(() -> { w.selectedDocument().textArea().setCaretPosition(9); return null; });
        run(w, "Un/Comment lines");
        assertEquals("int a;\n// int b;\nint c;\n", text(w));
        run(w, "Un/Comment lines");
        assertEquals("int a;\nint b;\nint c;\n", text(w));
    }

    @Test
    public void aSelectionTouchingTwoLinesTogglesBothAndOneUndoRestoresThem() throws Exception {
        OcelotWindow w = windowWith("A.java", "int a;\nint b;\nint c;\n");
        select(w, 4, 10);
        run(w, "Un/Comment lines");
        assertEquals("// int a;\n// int b;\nint c;\n", text(w));
        assertEquals("the changed lines stay selected", "// int a;\n// int b;\n", selected(w));
        run(w, "Un/Comment lines");
        assertEquals("int a;\nint b;\nint c;\n", text(w));
        onEdt(() -> { w.selectedDocument().textArea().undoLastAction(); return null; });
        assertEquals("// int a;\n// int b;\nint c;\n", text(w));
    }

    @Test
    public void blockModeWrapsTheExactSelection() throws Exception {
        OcelotWindow w = windowWith("A.java", "int a = 1;\n");
        select(w, 4, 5);
        run(w, "Un/Comment block");
        assertEquals("int /* a */ = 1;\n", text(w));
    }

    @Test
    public void plainTextReportsAnErrorAndChangesNothing() throws Exception {
        OcelotWindow w = windowWith("notes.txt", "hello\n");
        run(w, "Un/Comment lines");
        assertEquals("hello\n", text(w));
        assertEquals(1, prompts.errors.size());
    }
}
