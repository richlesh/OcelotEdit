/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static com.glowingcat.ocelotedit.plugins.PluginHarness.options;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Map;
import org.junit.Test;

/** The Line Numbers example plugin. */
public class LineNumbersPluginTest {

    private final PluginHarness numbers = new PluginHarness("line-numbers");

    private String add(String text, double start, double increment, String after) throws Exception {
        return numbers.run("addNumbers", text, options("start", start, "increment", increment, "after", after));
    }

    private String remove(String text) throws Exception {
        return numbers.run("removeNumbers", text);
    }

    @Test
    public void theMenuHasAddWithADialogAndRemove() {
        PluginManifest.Entry menu = numbers.plugin().manifest().menu();
        assertEquals("Add...", menu.items().get(0).label());
        assertEquals("dialogs/add.json", menu.items().get(0).dialog());
        assertEquals("Remove", menu.items().get(1).label());
        assertEquals(null, menu.items().get(1).dialog());
    }

    @Test
    public void theDialogHasTheThreeFieldsAsked() throws Exception {
        FormSpec form = FormSpec.parse(numbers.plugin().pkg().readText("dialogs/add.json"));
        assertEquals(java.util.List.of("start", "increment", "after"), form.fields().stream().map(FormSpec.Field::id).toList());
        assertEquals("Starting line number", form.fields().get(0).label());
        assertEquals(1.0, (Double) form.fields().get(0).defaultValue(), 0);
        assertEquals("Increment", form.fields().get(1).label());
        assertEquals("Add chars after", form.fields().get(2).label());
    }

    @Test
    public void everyLineGetsANumber() throws Exception {
        assertEquals("1. a\n2. b\n3. c", add("a\nb\nc", 1, 1, ". "));
        assertEquals("10. a\n15. b\n20. c", add("a\nb\nc", 10, 5, ". "));
        assertEquals("3. a\n2. b\n1. c", add("a\nb\nc", 3, -1, ". "));
        assertEquals("-1. a\n0. b\n1. c", add("a\nb\nc", -1, 1, ". "));
        assertEquals("7. a\n7. b", add("a\nb", 7, 0, ". "));
    }

    @Test
    public void blankLinesAreNumberedAndALastLineBreakIsKept() throws Exception {
        assertEquals("1. a\n2. \n3. b", add("a\n\nb", 1, 1, ". "));
        assertEquals("1. a\n2. b\n", add("a\nb\n", 1, 1, ". "));
        assertEquals("1. only", add("only", 1, 1, ". "));
    }

    @Test
    public void theCharactersAfterTheNumberAreYourChoice() throws Exception {
        assertEquals("1: a\n2: b", add("a\nb", 1, 1, ": "));
        assertEquals("1) a", add("a", 1, 1, ") "));
        assertEquals("1 | a", add("a", 1, 1, " | "));
        assertEquals("1a", add("a", 1, 1, ""));
        assertEquals("a tab typed as \\t", "1\ta\n2\tb", add("a\nb", 1, 1, "\\t"));
        assertEquals("1.\u00a0a", add("a", 1, 1, ".\u00a0"));
    }

    @Test
    public void oddValuesFromTheDialogAreTidied() throws Exception {
        assertEquals("2. a\n4. b", add("a\nb", 1.6, 2.2, ". "));
        assertEquals("a missing number starts at 1 and counts by 1; missing characters add nothing", "1a\n2b", numbers.run("addNumbers", "a\nb", options("start", Double.NaN)));
        assertEquals("1a", numbers.run("addNumbers", "a", options()));
    }

    @Test
    public void numbersComeOffInEveryStyleTheyWereAdded() throws Exception {
        for (String after : new String[]{". ", ": ", ") ", "] ", " | ", "\\t", " ", "> ", " - ", "; ", ", "}) {
            String numbered = add("alpha\nbeta\n\ngamma", 1, 1, after);
            assertEquals("after '" + after + "'", "alpha\nbeta\n\ngamma", remove(numbered));
        }
    }

    @Test
    public void bigAndBackwardsNumbersComeOffToo() throws Exception {
        assertEquals("a\nb\nc", remove(add("a\nb\nc", 98, 1, ". ")));
        assertEquals("a\nb\nc", remove(add("a\nb\nc", 3, -1, ". ")));
        assertEquals("a\nb\nc", remove(add("a\nb\nc", -1, 1, ". ")));
        assertEquals("a\nb\nc", remove(add("a\nb\nc", 100, 100, ". ")));
        assertEquals("numbers lined up with spaces in front", "a\nb", remove(" 9. a\n10. b"));
    }

    @Test
    public void textThatStartsWithPunctuationKeepsIt() throws Exception {
        assertEquals("- item\n- item", remove("1. - item\n2. - item"));
        assertEquals("(a) one\n(b) two", remove("1. (a) one\n2. (b) two"));
        assertEquals("> quoted", remove("1. > quoted"));
    }

    @Test
    public void removingKeepsLineBreaksAndBlankLines() throws Exception {
        assertEquals("a\n\nb\n", remove("1. a\n2. \n3. b\n"));
        assertEquals("a\n\nb", remove("1. a\n\n3. b"));
        assertEquals("only", remove("5. only"));
    }

    @Test
    public void linesThatAreNotAllNumberedAreLeftAlone() {
        String m = numbers.failure("removeNumbers", "1. a\nb\n3. c", options(), new java.util.HashMap<>());
        assertTrue(m, m.contains("Not every line starts with a line number"));
        assertTrue(numbers.failure("removeNumbers", "plain text", options(), new java.util.HashMap<>()).contains("Not every line"));
    }

    @Test
    public void numbersThatAreNotInOrderAreNotLineNumbers() {
        String same = numbers.failure("removeNumbers", "2026-12-30 a\n2026-12-31 b", options(), new java.util.HashMap<>());
        assertTrue(same, same.contains("do not go up (or down) in order"));
        assertTrue(numbers.failure("removeNumbers", "1. a\n3. b\n2. c", options(), new java.util.HashMap<>()).contains("in order"));
        assertTrue(numbers.failure("removeNumbers", "1. a\n1. b", options(), new java.util.HashMap<>()).contains("in order"));
    }

    @Test
    public void nothingButBlankLinesIsLeftAlone() throws Exception {
        assertEquals("\n\n", remove("\n\n"));
        assertEquals("", remove(""));
    }
}
