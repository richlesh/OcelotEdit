/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.folding.FoldingTextArea;
import java.io.File;
import org.fife.ui.rsyntaxtextarea.folding.FoldManager;
import org.junit.Test;

/** Folding in real windows: the Fold menu, collapsed state per file, and opening hidden lines. */
public class FoldingWindowTest extends WindowTestBase {

    private static final String JSON = "{\n  \"a\": [\n    1,\n    2\n  ],\n  \"b\": {\n    \"c\": 3\n  }\n}\n";

    private OcelotWindow windowWith(File... files) throws Exception {
        OcelotWindow w = newWindow();
        for (File f : files) assertTrue(onEdt(() -> w.openFile(f)));
        return w;
    }

    private static FoldingTextArea area(OcelotWindow w) {
        return w.selectedDocument().textArea();
    }

    /** RSyntaxTextArea parses a moment after an edit; a test asks for it now. */
    private static void reparse(OcelotWindow w) throws Exception {
        onEdt(() -> { area(w).getFoldManager().reparse(); return null; });
    }

    private static boolean hidden(OcelotWindow w, int line) throws Exception {
        return onEdt(() -> area(w).getFoldManager().isLineHidden(line));
    }

    @Test
    public void jsonBlocksAreFoundAndCollapseAllHidesThem() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        assertEquals(1, (int) onEdt(() -> area(w).getFoldManager().getFoldCount()));
        assertEquals(2, (int) onEdt(() -> area(w).maxFoldDepth()));
        click(w, "Fold", "Collapse All");
        for (int line = 1; line <= 8; line++) assertTrue("line " + line, hidden(w, line));
        assertFalse(hidden(w, 0));
        click(w, "Fold", "Expand All");
        for (int line = 0; line <= 8; line++) assertFalse("line " + line, hidden(w, line));
    }

    @Test
    public void collapseToLevelTwoOpensTheOuterBlockOnly() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).collapseToLevel(2); return null; });
        assertFalse(hidden(w, 1));
        assertTrue(hidden(w, 2));
        assertTrue(hidden(w, 4));
        assertFalse(hidden(w, 5));
        assertTrue(hidden(w, 7));
        assertFalse(hidden(w, 8));
    }

    @Test
    public void collapseAndExpandWorkOnTheCaretLine() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).setCaretPosition(area(w).getLineStartOffset(1)); return null; });
        click(w, "Fold", "Collapse");
        assertTrue(hidden(w, 2));
        assertFalse(hidden(w, 5));
        click(w, "Fold", "Expand");
        assertFalse(hidden(w, 2));
        // Collapse on a line that starts no block takes the block around it
        onEdt(() -> { area(w).setCaretPosition(area(w).getLineStartOffset(3)); return null; });
        click(w, "Fold", "Collapse");
        assertTrue(hidden(w, 3));
        assertFalse(hidden(w, 5));
    }

    @Test
    public void goToLineOpensTheBlockThatHidesTheLine() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).collapseAll(); return null; });
        assertTrue(hidden(w, 6));
        assertTrue(onEdt(() -> w.goToLine(7)));
        assertFalse(hidden(w, 6));
        assertFalse(hidden(w, 1));
    }

    @Test
    public void aSelectionMadeByFindOpensTheBlock() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).collapseAll(); return null; });
        onEdt(() -> {
            int at = area(w).getText().indexOf("\"c\"");
            area(w).setSelectionStart(at);
            area(w).setSelectionEnd(at + 3);
            return null;
        });
        assertFalse(hidden(w, 6));
    }

    @Test
    public void typingOnACollapsedLineKeepsTheBlockClosed() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).collapseAll(); return null; });
        onEdt(() -> { area(w).insert("x", 1); return null; });
        assertTrue(hidden(w, 1));
    }

    @Test
    public void collapsedStateSurvivesEditsAndReparse() throws Exception {
        OcelotWindow w = windowWith(file("d.json", JSON));
        reparse(w);
        onEdt(() -> { area(w).setCaretPosition(area(w).getLineStartOffset(5)); area(w).collapseAtCaret(); return null; });
        assertTrue(hidden(w, 6));
        // Two lines added above shift the block down; the block keeps its state
        onEdt(() -> { area(w).insert("// one\n// two\n", 0); return null; });
        reparse(w);
        assertTrue(hidden(w, 8));
        assertFalse(hidden(w, 3));
        // An edit that makes a new block adds a fold
        onEdt(() -> { area(w).insert("{\n}\n", 0); return null; });
        reparse(w);
        assertEquals(2, (int) onEdt(() -> area(w).getFoldManager().getFoldCount()));
    }

    @Test
    public void everyFileKeepsItsOwnFoldState() throws Exception {
        File fa = file("a.json", JSON);
        File fb = file("b.json", JSON);
        OcelotWindow w = windowWith(fa, fb);
        FoldingTextArea b = area(w);
        reparse(w);
        onEdt(() -> { b.collapseAll(); return null; });
        assertTrue(onEdt(() -> w.openFile(fa)));
        FoldingTextArea a = area(w);
        reparse(w);
        assertFalse(hidden(w, 2));
        assertTrue(onEdt(() -> w.openFile(fb)));
        assertTrue(hidden(w, 2));
        assertTrue(a != b);
    }

    @Test
    public void foldMenuIsDisabledWithoutBlocksAndInHex() throws Exception {
        OcelotWindow w = windowWith(file("flat.txt", "one\ntwo\n"));
        openMenu(w, "Fold");
        assertFalse(find(w, "Fold", "Collapse All").isEnabled());
        OcelotWindow v = windowWith(file("d.json", JSON));
        reparse(v);
        openMenu(v, "Fold");
        assertTrue(find(v, "Fold", "Collapse All").isEnabled());
        onEdt(() -> { v.showAsHex(v.selectedFile()); return null; });
        openMenu(v, "Fold");
        assertFalse(find(v, "Fold", "Collapse All").isEnabled());
    }

    @Test
    public void htmlAndPythonAndMarkdownFold() throws Exception {
        OcelotWindow w = windowWith(file("p.html", "<html>\n<body>\n<p>x</p>\n</body>\n</html>\n"));
        reparse(w);
        onEdt(() -> { area(w).collapseAll(); return null; });
        assertTrue(hidden(w, 4));
        OcelotWindow py = windowWith(file("p.py", "def f():\n    return 1\n\nx = 2\n"));
        reparse(py);
        onEdt(() -> { area(py).collapseAll(); return null; });
        assertTrue(hidden(py, 1));
        assertFalse(hidden(py, 3));
        OcelotWindow md = windowWith(file("p.md", "# T\ntext\n## S\nmore\n"));
        reparse(md);
        onEdt(() -> { area(md).collapseToLevel(2); return null; });
        assertFalse(hidden(md, 1));
        assertTrue(hidden(md, 3));
    }
}
