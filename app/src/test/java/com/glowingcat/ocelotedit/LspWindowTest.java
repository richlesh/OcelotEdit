/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.glowingcat.lsp.LspManager;
import com.glowingcat.lsp.LspPaths;
import com.glowingcat.lsp.swing.RstaLspBinding;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Language servers in a real window, against the library's scripted MockServer. */
public class LspWindowTest extends WindowTestBase {

    private Path root;

    @Before
    public void mockServer() throws Exception {
        root = home.resolve("lsp_servers");
        Files.createDirectories(root);
        System.setProperty(LspPaths.ROOT_PROPERTY, root.toString());
        // A catalog entry for Python and TypeScript that runs the mock server instead of a real one
        Files.writeString(root.resolve("catalog.json"), "{\"servers\":[{\"id\":\"mock\",\"name\":\"Mock (test)\","
                + "\"extensions\":{\".py\":\"python\",\".ts\":\"typescript\",\".tsx\":\"typescriptreact\"},"
                + "\"install\":{\"method\":\"path\",\"bin\":\"no-such-mock\"}}]}");
        String java = new File(System.getProperty("java.home"), "bin/java").getPath();
        String cp = System.getProperty("java.class.path").replace("\\", "\\\\").replace("\"", "\\\"");
        Files.writeString(root.resolve("settings.json"), "{\"servers\":{\"mock\":{\"command\":[\""
                + java.replace("\\", "\\\\") + "\",\"-cp\",\"" + cp + "\",\"com.glowingcat.lsp.MockServer\"]}}}");
        LspSupport.resetManagerForTests();
    }

    @After
    public void stopServers() {
        LspSupport.resetManagerForTests();
        System.clearProperty(LspPaths.ROOT_PROPERTY);
    }

    private static void waitFor(Callable<Boolean> cond) throws Exception {
        long end = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < end) {
            if (onEdt(cond)) return;
            Thread.sleep(100);
        }
        fail("condition not met in time");
    }

    @Test
    public void lookupPathFollowsTheSyntax() throws Exception {
        LspManager m = LspSupport.manager();
        File py = new File(home.toFile(), "a.py");
        File script = new File(home.toFile(), "script");
        File tsx = new File(home.toFile(), "a.tsx");
        assertEquals(py.toPath(), LspSupport.lookupPath(m, py, SyntaxConstants.SYNTAX_STYLE_PYTHON));
        assertEquals("script.py", LspSupport.lookupPath(m, script, SyntaxConstants.SYNTAX_STYLE_PYTHON).getFileName().toString());
        // .tsx keeps its own languageId even though its syntax is TypeScript
        Path tsxLookup = LspSupport.lookupPath(m, tsx, SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT);
        assertEquals(tsx.toPath(), tsxLookup);
        assertEquals("typescriptreact", LspSupport.languageId(m, tsxLookup));
        // no mapping and no extension: no server
        assertNull(m.serverFor(LspSupport.lookupPath(m, script, SyntaxConstants.SYNTAX_STYLE_NONE)));
        // a .rs file has a catalog server (rust-analyzer) that is not installed here
        File rs = new File(home.toFile(), "main.rs");
        assertNotNull(LspSupport.missingHint(m, LspSupport.lookupPath(m, rs, SyntaxConstants.SYNTAX_STYLE_RUST)));
    }

    @Test
    public void preferencesKeepTheLanguageServerSettings() {
        Preferences p = Preferences.load();
        assertTrue(p.isLspEnabled());
        assertFalse(p.isLspFormatOnSave());
        assertFalse(p.isLspOrganizeImportsOnSave());
        p.setLspEnabled(false);
        p.setLspFormatOnSave(true);
        p.setLspOrganizeImportsOnSave(true);
        p.save();
        Preferences again = Preferences.load();
        assertFalse(again.isLspEnabled());
        assertTrue(again.isLspFormatOnSave());
        assertTrue(again.isLspOrganizeImportsOnSave());
    }

    @Test
    public void textFilesGetAServerDiagnosticsAndFormatOnSave() throws Exception {
        Preferences p = Preferences.load();
        p.setLspFormatOnSave(true);
        p.save();
        OcelotWindow w = newWindow();
        File py = file("a.py", "abc def\n");
        assertTrue(onEdt(() -> w.openFile(py)));
        OpenFile entry = onEdt(w::selectedFile);
        waitFor(() -> w.lspBinding(entry) != null && w.lspBinding(entry).isActive());
        RstaLspBinding b = onEdt(() -> w.lspBinding(entry));
        assertEquals("mock", b.server().id);
        waitFor(() -> w.statusBar().lspText().contains("Mock") && w.statusBar().lspText().contains("1 warnings"));
        assertNotNull(find(w, "Language Server", "Go to Definition"));

        // Format on save: the mock server upper-cases the document
        onEdt(() -> { entry.document().textArea().append("x\n"); return null; });
        assertTrue(onEdt(() -> w.saveFile(entry)));
        assertEquals("ABC DEF\nX\n", Files.readString(py.toPath(), StandardCharsets.UTF_8));

        // A file without an extension gets its server from its syntax (shebang)
        File script = file("tool", "#!/usr/bin/env python3\nprint(1)\n");
        assertTrue(onEdt(() -> w.openFile(script)));
        OpenFile scriptEntry = onEdt(w::selectedFile);
        waitFor(() -> w.lspBinding(scriptEntry) != null && w.lspBinding(scriptEntry).isActive());

        // Plain text: the syntax override removes the server
        onEdt(() -> { w.setSyntaxOfSelected(SyntaxConstants.SYNTAX_STYLE_NONE); return null; });
        assertNull(onEdt(() -> w.lspBinding(scriptEntry)));

        // Closing the file detaches it
        onEdt(() -> w.closeFile(entry));
        assertNull(onEdt(() -> w.lspBinding(entry)));
    }
}
