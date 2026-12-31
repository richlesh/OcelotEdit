/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static com.glowingcat.ocelotedit.plugins.PluginHarness.options;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WhitespacePluginTest {

    private final PluginHarness h = new PluginHarness("whitespace");

    private String s2t(String t, Object... o) throws Exception { return h.run("spacesToTabs", t, options(o)); }
    private String t2s(String t, Object... o) throws Exception { return h.run("tabsToSpaces", t, options(o)); }

    @Test
    public void leadingSpacesBecomeTabs() throws Exception {
        assertEquals("\t\tx\n\t  y\nz  w", s2t("        x\n      y\nz  w", "width", 4, "leadingOnly", true));
        assertEquals("\tx", s2t("    x", "width", 4));
    }

    @Test
    public void mixedIndentIsMeasuredByTabStops() throws Exception {
        assertEquals("\t\tx", s2t("  \t    x", "width", 4, "leadingOnly", true));
    }

    @Test
    public void allRunsReachingATabStop() throws Exception {
        assertEquals("a\tb", s2t("a   b", "width", 4, "leadingOnly", false));
        assertEquals("a  b", s2t("a  b", "width", 4, "leadingOnly", false));
        assertEquals("a b", s2t("a b", "width", 4, "leadingOnly", false));
    }

    @Test
    public void widthIsClamped() throws Exception {
        assertEquals("\t\tx", s2t("  x", "width", 0));
        assertEquals("\tx", s2t("                x", "width", 99));
    }

    @Test
    public void tabsToSpacesUsesTabStops() throws Exception {
        assertEquals("    x\nab  c", t2s("\tx\nab\tc", "width", 4));
        assertEquals("  x\ty", t2s("\tx\ty", "width", 2, "leadingOnly", true));
    }

    @Test
    public void stripTrailing() throws Exception {
        assertEquals("a\n\n  b\nc", h.run("stripTrailingWhitespace", "a  \n\t\n  b \t\nc"));
        assertEquals("a\u00A0", h.run("stripTrailingWhitespace", "a\u00A0  "));
    }
}
