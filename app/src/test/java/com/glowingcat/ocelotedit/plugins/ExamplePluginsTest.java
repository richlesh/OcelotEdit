/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;

/** The example plugins in the repository's plugins folder, loaded as folders and as ZIP files, and run. */
public class ExamplePluginsTest {

    private File examples;
    private File installed;

    @Before
    public void setUp() throws Exception {
        examples = new File("../plugins");
        assertTrue("the examples are in " + examples.getAbsolutePath(), new File(examples, "sort-lines/plugin.json").isFile());
        installed = new File(PluginFiles.tempDir(), "plugins");
        installed.mkdirs();
        for (String name : new String[]{"sort-lines", "text-case", "line-wrap", "insert"}) {
            PluginFiles.zipOf(new File(examples, name), new File(installed, name + ".zip"));
        }
    }

    private PluginRegistry.Plugin plugin(String id, boolean asZip) {
        List<PluginRegistry.Plugin> list = asZip ? new PluginRegistry(installed).refresh() : loadFolders();
        for (PluginRegistry.Plugin p : list) {
            if (p.isUsable() && p.manifest().id().equals(id)) return p;
        }
        throw new AssertionError("no plugin " + id + " in " + list);
    }

    private List<PluginRegistry.Plugin> loadFolders() {
        List<PluginRegistry.Plugin> list = new java.util.ArrayList<>();
        for (String name : new String[]{"sort-lines", "text-case", "line-wrap", "insert"}) list.add(PluginRegistry.load(new File(examples, name)));
        return list;
    }

    private String run(String id, boolean asZip, String function, String text, Map<String, Object> options) throws Exception {
        PluginRegistry.Plugin p = plugin(id, asZip);
        return ScriptRunner.run(p.pkg(), p.manifest(), function, text, options, Map.of("selection", false), () -> false);
    }

    private String sort(String text, Map<String, Object> options) throws Exception {
        Map<String, Object> all = new java.util.HashMap<>(Map.of("order", "Ascending", "numeric", false, "ignoreLeadingWhitespace", false, "caseSensitive", false));
        all.putAll(options);
        String viaFolder = run("com.glowingcat.sort-lines", false, "sortLines", text, all);
        assertEquals("the ZIP behaves like the folder", viaFolder, run("com.glowingcat.sort-lines", true, "sortLines", text, all));
        return viaFolder;
    }

    // ------------------------------------------------------------ packaging

    @Test
    public void everyExampleLoadsAsAFolderAndAsAZip() {
        for (boolean zip : new boolean[]{false, true}) {
            for (String id : new String[]{"com.glowingcat.sort-lines", "com.glowingcat.text-case", "com.glowingcat.line-wrap", "com.glowingcat.insert"}) {
                PluginRegistry.Plugin p = plugin(id, zip);
                assertTrue(p.manifest().description().length() > 20);
                assertEquals("Glowing Cat Software", p.manifest().author());
            }
        }
    }

    @Test
    public void theMenusHaveTheShapeThePluginsPromise() throws Exception {
        PluginManifest sort = plugin("com.glowingcat.sort-lines", true).manifest();
        assertTrue(sort.menu().isCommand());
        assertEquals("dialogs/sort.json", sort.menu().dialog());
        FormSpec form = FormSpec.parse(plugin("com.glowingcat.sort-lines", true).pkg().readText(sort.menu().dialog()));
        assertEquals(List.of("order", "numeric", "ignoreLeadingWhitespace", "caseSensitive"), form.fields().stream().map(FormSpec.Field::id).toList());

        PluginManifest textCase = plugin("com.glowingcat.text-case", true).manifest();
        assertEquals("Text Case", textCase.menu().label());
        assertEquals(List.of("Capitalize lines", "Capitalize sentences", "Title Case", "Lowercase", "Uppercase"), textCase.menu().items().stream().map(PluginManifest.Entry::label).toList());

        PluginRegistry.Plugin wrapPlugin = plugin("com.glowingcat.line-wrap", true);
        PluginManifest wrapManifest = wrapPlugin.manifest();
        assertEquals(List.of("Wrap...", "Unwrap"), wrapManifest.menu().items().stream().map(PluginManifest.Entry::label).toList());
        assertEquals("dialogs/wrap.json", wrapManifest.menu().items().get(0).dialog());
        assertEquals(null, wrapManifest.menu().items().get(1).dialog());
        FormSpec wrapForm = FormSpec.parse(wrapPlugin.pkg().readText("dialogs/wrap.json"));
        assertEquals(80.0, (Double) wrapForm.fields().get(1).defaultValue(), 0);
    }

    // ------------------------------------------------------------ Sort Lines

    @Test
    public void sortAscendingIgnoresCaseAndKeepsEqualLinesInOrder() throws Exception {
        assertEquals("Apple\napple\nbanana\ncherry\n", sort("banana\nApple\ncherry\napple\n", Map.of()));
    }

    @Test
    public void sortDescending() throws Exception {
        assertEquals("cherry\nbanana\nApple\napple\n", sort("banana\nApple\ncherry\napple\n", Map.of("order", "Descending")));
    }

    @Test
    public void sortCaseSensitivePutsCapitalsFirst() throws Exception {
        assertEquals("Banana\nCherry\napple", sort("Banana\napple\nCherry", Map.of("caseSensitive", true)));
        assertEquals("apple\nBanana\nCherry", sort("Banana\napple\nCherry", Map.of("caseSensitive", false)));
    }

    @Test
    public void sortNumericUsesTheNumberAtTheStartOfTheLine() throws Exception {
        String text = "10 apples\n2 pears\nzebra\n1 fig\n-5 cold\n3.5 half\napple";
        assertEquals("-5 cold\n1 fig\n2 pears\n3.5 half\n10 apples\napple\nzebra", sort(text, Map.of("numeric", true)));
        assertEquals("10 apples\n3.5 half\n2 pears\n1 fig\n-5 cold\nzebra\napple", sort(text, Map.of("numeric", true, "order", "Descending")));
        assertEquals("without numeric, 10 sorts before 2", "-5 cold\n1 fig\n10 apples\n2 pears\n3.5 half\napple\nzebra", sort(text, Map.of()));
        assertEquals("1 a\n1 b", sort("1 b\n1 a", Map.of("numeric", true)));
        assertEquals("  7 x\n 12 y", sort(" 12 y\n  7 x", Map.of("numeric", true)));
    }

    @Test
    public void sortCanIgnoreLeadingWhitespace() throws Exception {
        String text = "  b\na\n\tc";
        assertEquals("a\n  b\n\tc", sort(text, Map.of("ignoreLeadingWhitespace", true)));
        assertEquals("\tc\n  b\na", sort(text, Map.of()));
    }

    @Test
    public void sortKeepsTheEndOfTheText() throws Exception {
        assertEquals("", sort("", Map.of()));
        assertEquals("only", sort("only", Map.of()));
        assertEquals("\na\nb", sort("b\n\na", Map.of()));
        assertEquals("a\nb\n", sort("b\na\n", Map.of()));
        assertEquals("the blank line sorts first", "\na\nb\n", sort("b\na\n\n", Map.of()));
    }

    @Test
    public void sortHandlesAccentsAndEmojiWithoutLosingAnything() throws Exception {
        String sorted = sort("\u00e9clair\n\uD83D\uDE00 smile\nzoo\napple", Map.of());
        assertEquals("apple\nzoo\n\u00e9clair\n\uD83D\uDE00 smile", sorted);
    }

    // ------------------------------------------------------------ Text Case

    @Test
    public void textCase() throws Exception {
        for (boolean zip : new boolean[]{false, true}) {
            String id = "com.glowingcat.text-case";
            assertEquals("HELLO WORLD \u00c9T\u00c9", run(id, zip, "upperCase", "Hello World \u00e9t\u00e9", Map.of()));
            assertEquals("hello world \u00e9t\u00e9", run(id, zip, "lowerCase", "Hello WORLD \u00c9T\u00c9", Map.of()));
            assertEquals("Hello World, It's A Don't-Stop (Test) \"Quoted\" Caf\u00e9\nNext Line",
                    run(id, zip, "titleCase", "hello WORLD, it's a don't-stop (test) \"quoted\" caf\u00e9\nnext line", Map.of()));
            assertEquals("", run(id, zip, "titleCase", "", Map.of()));
            assertEquals("Hello there\n  Second line\n\nThird", run(id, zip, "capitalizeLines", "hello there\n  second line\n\nthird", Map.of()));
            assertEquals("Hello there. How are you? Fine! Ok.", run(id, zip, "capitalizeSentences", "hello there. how are you? fine! ok.", Map.of()));
            assertEquals("Emoji \uD83D\uDE00 And \uD801\uDC00", run(id, zip, "titleCase", "emoji \uD83D\uDE00 and \uD801\uDC00", Map.of()));
        }
    }

    // ------------------------------------------------------------ Line Wrap

    private String wrap(String text, int width) throws Exception {
        return run("com.glowingcat.line-wrap", true, "wrap", text, Map.of("width", (double) width));
    }

    private String unwrap(String text) throws Exception {
        return run("com.glowingcat.line-wrap", true, "unwrap", text, Map.of());
    }

    @Test
    public void wrapBreaksLongLinesAtSpaces() throws Exception {
        assertEquals("the quick brown fox\njumps over the lazy\ndog", wrap("the quick brown fox jumps over the lazy dog", 20));
        assertEquals("short line stays\n\nanother", wrap("short line stays\n\nanother", 20));
        assertEquals("ends with a break\n", wrap("ends with a break\n", 80));
    }

    @Test
    public void wrapKeepsTheIndentationAndLongWords() throws Exception {
        assertEquals("    one two\n    three four\n    five", wrap("    one two three four five", 14));
        assertEquals("short\nsupercalifragilistic\nend", wrap("short supercalifragilistic end", 10));
        assertEquals("a\nb\nc", wrap("a b c", 1));
    }

    @Test
    public void wrapOnlyTouchesLongLines() throws Exception {
        assertEquals("keep   these   spaces\nthis is a longer line\nthat wraps", wrap("keep   these   spaces\nthis is a longer line that wraps", 21));
    }

    @Test
    public void unwrapJoinsEachParagraphAndKeepsBlankLines() throws Exception {
        assertEquals("one two three\n\nfour five\n", unwrap("one\ntwo\nthree\n\nfour\nfive\n"));
        assertEquals("  one two", unwrap("  one\n  two"));
        assertEquals("a b\n  \nc", unwrap("a  \nb\n  \nc"));
        assertEquals("single", unwrap("single"));
        assertEquals("", unwrap(""));
    }

    @Test
    public void unwrapUndoesWrap() throws Exception {
        String paragraph = "the quick brown fox jumps over the lazy dog and keeps running through the long field";
        assertEquals(paragraph, unwrap(wrap(paragraph, 30)));
    }
}
