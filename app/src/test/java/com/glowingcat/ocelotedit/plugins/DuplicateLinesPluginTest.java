/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static com.glowingcat.ocelotedit.plugins.PluginHarness.options;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DuplicateLinesPluginTest {

    private final PluginHarness h = new PluginHarness("duplicate-lines");

    private String run(String text, Object... opts) throws Exception {
        return h.run("removeDuplicateLines", text, options(opts));
    }

    @Test
    public void onlyAdjacentDuplicatesGo() throws Exception {
        assertEquals("a\nb\na\n", run("a\na\nb\nb\nb\na\n"));
        assertEquals("a\nb\na", run("a\nb\na"));
    }

    @Test
    public void whitespaceIsSignificantUnlessIgnored() throws Exception {
        assertEquals("a\n a\na \n", run("a\n a\na \n"));
        assertEquals("a\n", run("a\n a\n", "leading", true));
        assertEquals("a\n", run("a\na  \n", "trailing", true));
        assertEquals("a\n", run("a\n  a  \n", "leading", true, "trailing", true));
    }

    @Test
    public void caseMatters() throws Exception {
        assertEquals("a\nA\n", run("a\nA\n"));
    }

    @Test
    public void blankLinesCanBeRemovedFirst() throws Exception {
        assertEquals("a\nb\n", run("a\n\n  \nb\n", "blank", true));
        assertEquals("a\n", run("a\n\na\n", "blank", true));
        assertEquals("a\n\nb\n", run("a\n\n\n\nb\n"));
    }

    @Test
    public void emptyAndNoTrailingNewline() throws Exception {
        assertEquals("", run(""));
        assertEquals("", run("\n\n", "blank", true));
        assertEquals("x", run("x\nx"));
    }
}
