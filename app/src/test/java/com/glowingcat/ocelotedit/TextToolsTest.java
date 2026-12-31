/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TextToolsTest {

    @Test
    public void countsWordsAndLines() {
        assertEquals(0, TextTools.words(""));
        assertEquals(3, TextTools.words("one  two\tthree\n"));
        assertEquals(1, TextTools.lines(""));
        assertEquals(3, TextTools.lines("a\nb\nc"));
        assertEquals(3, TextTools.lines("a\nb\n"));
    }

    @Test
    public void tabsBecomeSpaces() {
        assertEquals("    a\n  b    c", TextTools.tabsToSpaces("\ta\n  b\tc", 4));
        assertEquals("  a", TextTools.tabsToSpaces("\ta", 2));
    }

    @Test
    public void onlyLeadingSpacesBecomeTabs() {
        assertEquals("\ta\n\t\tb\n  c  d  \n", TextTools.leadingSpacesToTabs("    a\n        b\n  c  d  \n", 4));
        assertEquals("\t  x", TextTools.leadingSpacesToTabs("      x", 4));
        assertEquals("a    b", TextTools.leadingSpacesToTabs("a    b", 4));
        assertEquals("", TextTools.leadingSpacesToTabs("", 4));
        assertEquals("\n\n", TextTools.leadingSpacesToTabs("\n\n", 4));
    }
}
