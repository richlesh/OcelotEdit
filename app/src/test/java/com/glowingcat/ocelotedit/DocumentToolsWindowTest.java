/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.Test;

/** Edit > Check and Format JSON or XML, as the menu runs them. */
public class DocumentToolsWindowTest extends WindowTestBase {

    private OcelotWindow windowWith(File f) throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(f)));
        return w;
    }

    @Test
    public void theItemsAreOnlyEnabledForJsonAndXml() throws Exception {
        OcelotWindow w = windowWith(file("a.json", "{}"));
        openMenu(w, "Edit");
        assertTrue(find(w, "Edit", "Format JSON or XML").isEnabled());
        assertTrue(find(w, "Edit", "Check JSON or XML").isEnabled());
        assertTrue(onEdt(() -> w.openFile(file("a.txt", "x"))));
        openMenu(w, "Edit");
        assertFalse(find(w, "Edit", "Format JSON or XML").isEnabled());
        assertFalse(find(w, "Edit", "Check JSON or XML").isEnabled());
    }

    @Test
    public void formattingReplacesTheTextAndOneUndoBringsItBack() throws Exception {
        String original = "{\"a\":[1,2],\"b\":{\"c\":true}}";
        OcelotWindow w = windowWith(file("a.json", original));
        click(w, "Edit", "Format JSON or XML");
        String formatted = onEdt(() -> w.selectedDocument().text());
        assertTrue(formatted, formatted.startsWith("{\n"));
        assertTrue(onEdt(() -> w.selectedFile().isDirty()));
        onEdt(() -> { w.selectedDocument().textArea().undoLastAction(); return null; });
        assertEquals(original, onEdt(() -> w.selectedDocument().text()));
    }

    @Test
    public void checkingGoesToTheErrorAndSaysWhatIsWrong() throws Exception {
        OcelotWindow w = windowWith(file("bad.json", "{\n  \"a\": 1,\n  \"b\": }\n"));
        click(w, "Edit", "Check JSON or XML");
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).startsWith("Line 3"));
        int line = onEdt(() -> w.selectedDocument().textArea().getCaretLineNumber());
        assertEquals(2, line);

        OcelotWindow good = windowWith(file("ok.xml", "<a><b/></a>"));
        click(good, "Edit", "Check JSON or XML");
        assertEquals(1, prompts.infos.size());
        assertTrue(prompts.infos.get(0), prompts.infos.get(0).contains("well-formed XML"));
    }

    @Test
    public void jsonWithCommentsIsCheckedButNotFormatted() throws Exception {
        OcelotWindow w = windowWith(file("c.jsonc", "{ // note\n \"a\": 1 }"));
        click(w, "Edit", "Check JSON or XML");
        assertEquals(1, prompts.infos.size());
        click(w, "Edit", "Format JSON or XML");
        assertEquals(2, prompts.infos.size());
        assertTrue(prompts.infos.get(1), prompts.infos.get(1).contains("comments"));
        assertEquals("{ // note\n \"a\": 1 }", onEdt(() -> w.selectedDocument().text()));
    }
}
