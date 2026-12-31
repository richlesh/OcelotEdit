/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.junit.Test;

import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.lines;
import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.show;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class IndentAndMarkdownFoldFinderTest {

    private final IndentFoldFinder indent = new IndentFoldFinder(4);
    private final MarkdownFoldFinder md = new MarkdownFoldFinder();

    @Test
    public void pythonFunctionsAndBlocks() {
        String text = lines("def f(x):", "    if x:", "        return 1", "    else:", "        return 2", "", "y = 3");
        assertEquals("0-4, 1-2, 3-4", show(indent.find(text)));
    }

    @Test
    public void trailingBlankLinesAreNotPartOfTheBlock() {
        assertEquals("0-1", show(indent.find(lines("a:", "  b", "", "", "c"))));
    }

    @Test
    public void commentLinesDoNotEndABlock() {
        assertEquals("0-3", show(indent.find(lines("def f():", "    x", "# note", "    y"))));
    }

    @Test
    public void yamlMappingsAndLists() {
        String text = lines("a:", "  b:", "    - c", "    - d", "  e: 1", "f:", "  - g");
        assertEquals("0-4, 1-3, 5-6", show(indent.find(text)));
    }

    @Test
    public void tabsCountAsTheTabWidth() {
        assertEquals("0-2, 1-2", show(new IndentFoldFinder(4).find("a\n\tb\n\t\tc\n")));
        assertEquals("0-1", show(new IndentFoldFinder(4).find("a\n    b\nc\n")));
    }

    @Test
    public void emptyAndFlatTextHaveNoFolds() {
        assertEquals("", show(indent.find("")));
        assertEquals("", show(indent.find("a\nb\nc\n")));
    }

    @Test
    public void markdownHeadingsNest() {
        String text = lines("# One", "text", "## Two", "text", "", "## Three", "text", "# Four", "text");
        assertEquals("0-6, 2-3, 5-6, 7-8", show(md.find(text)));
    }

    @Test
    public void markdownFencedCodeFoldsAndHidesHeadings() {
        String text = lines("# One", "```", "# not a heading", "```", "after");
        assertEquals("0-4, 1-3", show(md.find(text)));
    }

    @Test
    public void markdownHashWithoutSpaceIsNotAHeading() {
        assertEquals("", show(md.find(lines("#tag", "text", "####### seven"))));
    }

    @Test
    public void markdownBlocksAreNotMarkedClosedExceptFences() {
        assertFalse(md.find("# a\nb\n").get(0).closed());
        assertEquals(true, md.find("```\nx\n```\n").get(0).closed());
    }
}
