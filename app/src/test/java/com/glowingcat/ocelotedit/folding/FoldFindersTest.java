/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Random;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FoldFindersTest {

    @Test
    public void commonSyntaxesHaveAFinder() {
        for (String s : new String[]{SyntaxConstants.SYNTAX_STYLE_JAVA, SyntaxConstants.SYNTAX_STYLE_JSON, SyntaxConstants.SYNTAX_STYLE_HTML,
                SyntaxConstants.SYNTAX_STYLE_XML, SyntaxConstants.SYNTAX_STYLE_PYTHON, SyntaxConstants.SYNTAX_STYLE_YAML,
                SyntaxConstants.SYNTAX_STYLE_MARKDOWN, SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, SyntaxConstants.SYNTAX_STYLE_C}) {
            assertNotNull(s, FoldFinders.forStyle(s));
        }
        assertNull(FoldFinders.forStyle(SyntaxConstants.SYNTAX_STYLE_NONE));
    }

    /** Random text must give sorted, nested, multi-line blocks with one block per start line, and no exception. */
    @Test
    public void everyFinderReturnsWellFormedRanges() {
        String alphabet = "{}[]<>/ \n\t\"'`#*abc-:!?=\\";
        Random random = new Random(42);
        for (String style : FoldFinders.styles()) {
            FoldFinder finder = FoldFinders.forStyle(style);
            for (int round = 0; round < 300; round++) {
                StringBuilder sb = new StringBuilder();
                int len = random.nextInt(80);
                for (int i = 0; i < len; i++) sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
                String text = sb.toString();
                int lineCount = text.split("\n", -1).length;
                java.util.List<FoldRange> ranges = new ArrayList<>(finder.find(text));
                int prevStart = -1;
                java.util.ArrayDeque<FoldRange> open = new java.util.ArrayDeque<>();
                for (FoldRange r : ranges) {
                    String msg = style + " " + ranges + " in " + text.replace("\n", "\\n");
                    assertTrue(msg, r.startLine() >= 0 && r.endLine() > r.startLine() && r.endLine() < lineCount);
                    assertTrue(msg, r.startLine() > prevStart);
                    while (!open.isEmpty() && open.peek().endLine() < r.startLine()) open.pop();
                    assertTrue(msg, open.isEmpty() || r.endLine() <= open.peek().endLine());
                    open.push(r);
                    prevStart = r.startLine();
                }
            }
        }
    }
}
