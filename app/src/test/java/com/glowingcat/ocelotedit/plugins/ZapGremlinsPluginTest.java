/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static com.glowingcat.ocelotedit.plugins.PluginHarness.options;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import org.junit.Test;

public class ZapGremlinsPluginTest {

    private final PluginHarness h = new PluginHarness("zap-gremlins");

    private String run(String text, Object... opts) throws Exception {
        return h.run("zapGremlins", text, options(opts));
    }

    private static final String DEL = "Delete";
    private static final String ASCII = "Replace with ASCII equivalent";
    private static final String CHARS = "Replace with character(s)";
    private static final String HEX = "Replace with HTML hex entity";
    private static final String NAMED = "Replace with HTML named entity";

    @Test
    public void categoriesAreIndependent() throws Exception {
        String t = "a\u00E9\u0001b\u0000c\td\n";
        assertEquals("a\u0001b\u0000c\td\n", run(t, "nonAscii", true, "action", DEL));
        assertEquals("a\u00E9b\u0000c\td\n", run(t, "control", true, "action", DEL));
        assertEquals("a\u00E9\u0001bc\td\n", run(t, "nul", true, "action", DEL));
    }

    @Test
    public void controlSkipsTabAndLineBreaksAndIncludesDelAndC1() throws Exception {
        assertEquals("a\tb\r\nc", run("a\tb\r\n\u007Fc\u0085", "control", true, "action", DEL));
    }

    @Test
    public void asciiEquivalents() throws Exception {
        assertEquals("cafe \"hi\" it's -- ok... (c)", run("caf\u00E9\u00A0\u201Chi\u201D it\u2019s \u2014 ok\u2026 \u00A9", "nonAscii", true, "action", ASCII));
        assertEquals("a\uD83D\uDE00b", run("a\uD83D\uDE00b", "nonAscii", true, "action", ASCII));
        assertEquals("e", run("e\u0301", "nonAscii", true, "action", ASCII));
    }

    @Test
    public void replaceWithCharacters() throws Exception {
        assertEquals("a?b?", run("a\u00E9b\u00E8", "nonAscii", true, "action", CHARS, "characters", "?"));
        assertEquals("a?b", run("a\uD83D\uDE00b", "nonAscii", true, "action", CHARS, "characters", "?"));
    }

    @Test
    public void entities() throws Exception {
        assertEquals("caf&#xE9;&#x1F600;", run("caf\u00E9\uD83D\uDE00", "nonAscii", true, "action", HEX));
        assertEquals("caf&eacute;&nbsp;&mdash;&#x1F600;&#x4E2D;", run("caf\u00E9\u00A0\u2014\uD83D\uDE00\u4E2D", "nonAscii", true, "action", NAMED));
        assertEquals("a&#x1;b", run("a\u0001b", "control", true, "action", NAMED));
    }

    @Test
    public void errors() throws Exception {
        assertTrue(h.failure("zapGremlins", "x", options("action", DEL), new HashMap<>()).contains("at least one"));
        assertTrue(h.failure("zapGremlins", "x", options("nul", true, "action", CHARS, "characters", ""), new HashMap<>()).contains("Type the character"));
    }

    @Test
    public void cleanTextIsUnchanged() throws Exception {
        assertEquals("plain\ttext\n", run("plain\ttext\n", "nonAscii", true, "control", true, "nul", true, "action", DEL));
    }
}
