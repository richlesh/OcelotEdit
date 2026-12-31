/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The Insert example plugin: every command, run with the files and times the app would give it. */
public class InsertPluginTest {

    private TimeZone savedZone;
    private PluginRegistry.Plugin plugin;

    @Before
    public void setUp() {
        savedZone = TimeZone.getDefault();
        plugin = PluginRegistry.load(new File("../plugins/insert"));
        assertTrue(plugin.error(), plugin.isUsable());
    }

    @After
    public void restoreZone() {
        TimeZone.setDefault(savedZone);
    }

    private String run(String function, Map<String, Object> options) throws Exception {
        return run(function, options, new HashMap<>());
    }

    private String run(String function, Map<String, Object> options, Map<String, Object> context) throws Exception {
        return ScriptRunner.run(plugin.pkg(), plugin.manifest(), function, "", options, context, () -> false);
    }

    private static Map<String, Object> at(String zone, int y, int mo, int d, int h, int mi, int s) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        long millis = ZonedDateTime.of(y, mo, d, h, mi, s, 0, ZoneId.of(zone)).toInstant().toEpochMilli();
        Map<String, Object> context = new HashMap<>();
        context.put("now", (double) millis);
        return context;
    }

    private static Map<String, Object> options(Object... keysAndValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) m.put((String) keysAndValues[i], keysAndValues[i + 1]);
        return m;
    }

    // ------------------------------------------------------------ the menu

    @Test
    public void theMenuIsTheOneTheUserAskedFor() {
        PluginManifest.Entry menu = plugin.manifest().menu();
        assertEquals("Insert", menu.label());
        assertEquals(List.of("File Contents...", "File/Folder Path...", "Folder Listing...", "-", "Lorem Ipsum...", "-",
                "Current Date (short)", "Current Date (long)", "Current Time (short)", "Current Time (long)",
                "Timestamp (short)", "Timestamp (full)", "Unique Identifier", "-", "Emoji from shortcode..."),
                menu.items().stream().map(e -> e.separator() ? "-" : e.label()).toList());
        for (PluginManifest.Entry command : plugin.manifest().commands()) {
            assertTrue(command.label() + " puts its result at the caret", command.isInsert());
        }
        assertEquals(List.of("File Contents...", "File/Folder Path...", "Folder Listing...", "Lorem Ipsum...", "Emoji from shortcode..."),
                plugin.manifest().commands().stream().filter(c -> c.dialog() != null).map(PluginManifest.Entry::label).toList());
    }

    // ------------------------------------------------------------ date and time

    @Test
    public void dateAndTimeInWinter() throws Exception {
        Map<String, Object> c = at("America/Chicago", 2026, 12, 30, 23, 42, 7);
        assertEquals("2026-12-30", run("dateShort", options(), c));
        assertEquals("Wednesday, December 30, 2026", run("dateLong", options(), c));
        assertEquals("23:42", run("timeShort", options(), c));
        assertEquals("23:42:07", run("timeLong", options(), c));
        assertEquals("2026-12-30 23:42", run("timestampShort", options(), c));
        assertEquals("2026-12-30T23:42:07-06:00", run("timestampFull", options(), c));
    }

    @Test
    public void singleDigitsArePaddedAndDaylightTimeIsInTheOffset() throws Exception {
        Map<String, Object> c = at("America/Chicago", 2026, 7, 4, 8, 5, 9);
        assertEquals("2026-07-04", run("dateShort", options(), c));
        assertEquals("Saturday, July 4, 2026", run("dateLong", options(), c));
        assertEquals("08:05", run("timeShort", options(), c));
        assertEquals("08:05:09", run("timeLong", options(), c));
        assertEquals("2026-07-04T08:05:09-05:00", run("timestampFull", options(), c));
    }

    @Test
    public void theOffsetCanBeEastOfGreenwichAndNotWholeHours() throws Exception {
        assertEquals("2026-03-01T00:00:00+05:30", run("timestampFull", options(), at("Asia/Kolkata", 2026, 3, 1, 0, 0, 0)));
        assertEquals("2026-03-01T12:30:45+00:00", run("timestampFull", options(), at("UTC", 2026, 3, 1, 12, 30, 45)));
        assertEquals("2026-01-01T09:00:00+09:00", run("timestampFull", options(), at("Asia/Tokyo", 2026, 1, 1, 9, 0, 0)));
    }

    @Test
    public void withoutATimeFromTheAppTheClockIsUsed() throws Exception {
        assertTrue(run("dateShort", options()).matches("\\d{4}-\\d{2}-\\d{2}"));
        assertTrue(run("timestampFull", options(), new HashMap<>()).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}[+-]\\d{2}:\\d{2}"));
    }

    // ------------------------------------------------------------ unique identifier

    @Test
    public void uniqueIdentifiersAreVersion4UuidsAndDiffer() throws Exception {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 60; i++) {
            String id = run("uniqueIdentifier", options());
            assertTrue(id, id.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"));
            assertTrue("repeated " + id, seen.add(id));
        }
    }

    // ------------------------------------------------------------ files and folders

    private static File temp() throws Exception {
        return Files.createTempDirectory("ocelot-insert").toFile();
    }

    @Test
    public void fileContentsAreInsertedWithPlainLineBreaks() throws Exception {
        File dir = temp();
        File f = new File(dir, "notes.txt");
        Files.write(f.toPath(), "caf\u00e9\r\nsecond\rthird\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("caf\u00e9\nsecond\nthird\n", run("fileContents", options("file", PathValue.of(f, "text"))));

        File bom = new File(dir, "bom.txt");
        Files.write(bom.toPath(), new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'h', 'i'});
        assertEquals("hi", run("fileContents", options("file", PathValue.of(bom, "text"))));

        File empty = new File(dir, "empty.txt");
        Files.write(empty.toPath(), new byte[0]);
        assertEquals("", run("fileContents", options("file", PathValue.of(empty, "text"))));
    }

    private String failure(String function, Map<String, Object> options) throws Exception {
        try {
            run(function, options);
        } catch (PluginException e) {
            return e.getMessage();
        }
        fail("expected an error from " + function);
        return null;
    }

    @Test
    public void fileContentsSaysWhyAFileCannotBeInserted() throws Exception {
        File dir = temp();
        File binary = new File(dir, "data.bin");
        Files.write(binary.toPath(), new byte[]{1, 2, 0, 3});
        assertTrue(failure("fileContents", options("file", PathValue.of(binary, "text"))).contains("is not a text file"));

        File latin1 = new File(dir, "latin1.txt");
        Files.write(latin1.toPath(), new byte[]{'c', 'a', 'f', (byte) 0xE9});
        assertTrue(failure("fileContents", options("file", PathValue.of(latin1, "text"))).contains("not UTF-8"));

        File big = new File(dir, "big.txt");
        Files.write(big.toPath(), new byte[PathValue.MAX_TEXT_BYTES + 1]);
        assertTrue(failure("fileContents", options("file", PathValue.of(big, "text"))).contains("larger than"));

        assertTrue(failure("fileContents", options("file", PathValue.of(dir, "text"))).contains("is a folder"));
        assertTrue(failure("fileContents", options()).contains("Choose a file"));
        Map<String, Object> none = new HashMap<>();
        none.put("file", null);
        assertTrue(failure("fileContents", none).contains("Choose a file"));
    }

    @Test
    public void pathsCanBeFullNameOnlyOrTheFolder() throws Exception {
        File dir = temp();
        File f = new File(dir, "report.txt");
        Files.writeString(f.toPath(), "x");
        Map<String, Object> file = PathValue.of(f, "none");
        assertEquals(f.getAbsolutePath(), run("filePath", options("item", file, "style", "Full path")));
        assertEquals("report.txt", run("filePath", options("item", file, "style", "Name only")));
        assertEquals(dir.getAbsolutePath(), run("filePath", options("item", file, "style", "Containing folder")));
        assertEquals("a folder works too", dir.getAbsolutePath(), run("filePath", options("item", PathValue.of(dir, "none"), "style", "Full path")));
        assertEquals("the default is the full path", f.getAbsolutePath(), run("filePath", options("item", file)));
        assertTrue(failure("filePath", options()).contains("Choose a file or folder"));
    }

    private File folderWithThings() throws Exception {
        File dir = temp();
        Files.writeString(new File(dir, "beta.txt").toPath(), "12345");
        Files.writeString(new File(dir, "Alpha.txt").toPath(), "");
        Files.write(new File(dir, "big.dat").toPath(), new byte[3 * 1024 * 1024 + 512 * 1024]);
        Files.writeString(new File(dir, ".hidden").toPath(), "x");
        new File(dir, "sub").mkdir();
        new File(dir, ".git").mkdir();
        return dir;
    }

    @Test
    public void aFolderListingHasNamesSizesOrFullPaths() throws Exception {
        File dir = folderWithThings();
        Map<String, Object> folder = PathValue.of(dir, "listing");

        assertEquals("Alpha.txt\nbeta.txt\nbig.dat\nsub/",
                run("folderListing", options("folder", folder, "format", "Names", "folders", true, "hidden", false)));
        assertEquals("with hidden items", ".git/\n.hidden\nAlpha.txt\nbeta.txt\nbig.dat\nsub/",
                run("folderListing", options("folder", folder, "format", "Names", "folders", true, "hidden", true)));
        assertEquals("without folders", "Alpha.txt\nbeta.txt\nbig.dat",
                run("folderListing", options("folder", folder, "format", "Names", "folders", false, "hidden", false)));

        String sep = File.separator.equals("\\") ? "/" : "/"; // the plugin uses the separator it sees in the path
        String base = dir.getAbsolutePath() + (dir.getAbsolutePath().contains("\\") ? "\\" : "/");
        assertEquals(base + "Alpha.txt\n" + base + "beta.txt\n" + base + "big.dat\n" + base + "sub/",
                run("folderListing", options("folder", folder, "format", "Full paths", "folders", true, "hidden", false)));
        assertEquals(sep, "/");

        String sizes = run("folderListing", options("folder", folder, "format", "Names and sizes", "folders", true, "hidden", false));
        String[] lines = sizes.split("\n");
        assertEquals(4, lines.length);
        assertTrue(lines[0], lines[0].matches("Alpha\\.txt +0 B"));
        assertTrue(lines[1], lines[1].matches("beta\\.txt +5 B"));
        assertTrue(lines[2], lines[2].matches("big\\.dat +3\\.5 MB"));
        assertTrue(lines[3], lines[3].matches("sub/ +-"));
        assertEquals("the sizes line up", lines[0].indexOf('0'), lines[1].indexOf('5'));
    }

    @Test
    public void aFolderListingExplainsAnEmptyOrWrongChoice() throws Exception {
        File empty = temp();
        assertTrue(failure("folderListing", options("folder", PathValue.of(empty, "listing"), "format", "Names", "folders", true, "hidden", false))
                .contains("nothing to list"));
        File f = new File(empty, "a.txt");
        Files.writeString(f.toPath(), "x");
        assertTrue(failure("folderListing", options("folder", PathValue.of(f, "listing"))).contains("is not a folder"));
        assertTrue(failure("folderListing", options()).contains("Choose a folder"));

        Map<String, Object> cut = PathValue.of(folderWithThings(), "listing");
        cut = new HashMap<>(cut);
        cut.put("truncated", true);
        String listing = run("folderListing", options("folder", cut, "format", "Names", "folders", true, "hidden", false));
        assertTrue(listing, listing.endsWith("... and more (only the first 4 items are listed)"));
    }

    // ------------------------------------------------------------ lorem ipsum

    private static final String CLASSIC = "Lorem ipsum dolor sit amet, consectetur adipiscing elit.";

    @Test
    public void paragraphsSentencesAndWordsAreCounted() throws Exception {
        String paragraphs = run("loremIpsum", options("unit", "Paragraphs", "count", 3.0, "classic", true));
        assertEquals(3, paragraphs.split("\n\n").length);
        assertTrue(paragraphs.startsWith(CLASSIC + " "));
        assertFalse(paragraphs.contains("\n\n\n"));

        String sentences = run("loremIpsum", options("unit", "Sentences", "count", 5.0, "classic", true));
        assertTrue(sentences.startsWith(CLASSIC + " "));
        assertEquals(5, sentences.split("(?<=\\.) ").length);

        String words = run("loremIpsum", options("unit", "Words", "count", 12.0, "classic", true));
        assertEquals(12, words.split(" ").length);
        assertTrue(words, words.startsWith("lorem ipsum dolor sit amet consectetur adipiscing elit "));
        assertEquals("a short count takes the start of the classic text", "lorem ipsum dolor",
                run("loremIpsum", options("unit", "Words", "count", 3.0, "classic", true)));
    }

    @Test
    public void theClassicOpeningIsOptional() throws Exception {
        String plain = run("loremIpsum", options("unit", "Paragraphs", "count", 2.0, "classic", false));
        assertFalse(plain.startsWith("Lorem ipsum dolor sit amet, consectetur"));
        assertEquals(2, plain.split("\n\n").length);
        String words = run("loremIpsum", options("unit", "Words", "count", 10.0, "classic", false));
        assertFalse(words.startsWith("lorem ipsum dolor sit amet"));
        assertEquals(10, words.split(" ").length);
    }

    @Test
    public void theSameRequestGivesTheSameTextAndItLooksLikeLatin() throws Exception {
        Map<String, Object> o = options("unit", "Paragraphs", "count", 4.0, "classic", true);
        String text = run("loremIpsum", o);
        assertEquals(text, run("loremIpsum", o));
        assertTrue(text, text.matches("[A-Za-z ,.\\n]+"));
        for (String paragraph : text.split("\n\n")) {
            assertTrue(paragraph, paragraph.matches("[A-Z].*\\."));
            assertTrue(paragraph.length() > 100);
        }
    }

    @Test
    public void aCountBelowOneGivesOneAndTheDefaultsWork() throws Exception {
        assertEquals(1, run("loremIpsum", options("unit", "Paragraphs", "count", 0.0, "classic", true)).split("\n\n").length);
        assertEquals(1, run("loremIpsum", options("unit", "Words", "count", -4.0)).split(" ").length);
        String defaults = run("loremIpsum", options());
        assertTrue(defaults.startsWith(CLASSIC));
        assertEquals(1, defaults.split("\n\n").length);
        assertEquals(500, run("loremIpsum", options("unit", "Words", "count", 500.0, "classic", true)).split(" ").length);
    }

    // ------------------------------------------------------------ emoji

    @Test
    public void shortcodesGiveEmoji() throws Exception {
        assertEquals("\uD83D\uDE04", run("emoji", options("shortcode", "smile")));
        assertEquals("\uD83C\uDF89", run("emoji", options("shortcode", ":tada:")));
        assertEquals("\uD83C\uDF89", run("emoji", options("shortcode", "  TADA ")));
        assertEquals("\uD83D\uDC4D", run("emoji", options("shortcode", "+1")));
        assertEquals("\uD83D\uDC4D", run("emoji", options("shortcode", ":thumbsup:")));
        assertEquals("a sign with its variation selector", "\u2764\uFE0F", run("emoji", options("shortcode", "heart")));
        assertEquals("\uD83D\uDCAF", run("emoji", options("shortcode", "100")));
    }

    @Test
    public void severalNamesGiveSeveralEmoji() throws Exception {
        assertEquals("\u2764\uFE0F\uD83C\uDF89\uD83D\uDE80", run("emoji", options("shortcode", ":heart: tada,rocket")));
    }

    @Test
    public void aPartOfANameWorksWhenItFitsOneEmoji() throws Exception {
        assertEquals("\uD83E\uDD73", run("emoji", options("shortcode", "partying")));
        assertEquals("a name inside another name", "\uD83D\uDE0E", run("emoji", options("shortcode", "sunglass")));
    }

    @Test
    public void whenSeveralFitTheErrorListsThem() throws Exception {
        String m = failure("emoji", options("shortcode", "smi"));
        assertTrue(m, m.contains(":smile:") && m.contains(":smiley:") && m.contains("Type more"));
        String many = failure("emoji", options("shortcode", "face"));
        assertTrue(many, many.contains("...") && many.contains(" emoji: "));
    }

    @Test
    public void unknownOrMissingNamesAreExplained() throws Exception {
        assertTrue(failure("emoji", options("shortcode", "zzzzzz")).contains("no emoji called \"zzzzzz\""));
        assertTrue(failure("emoji", options("shortcode", "smile zzzzzz")).contains("zzzzzz"));
        assertTrue(failure("emoji", options("shortcode", "  ")).contains("Type the name"));
        assertTrue(failure("emoji", options("shortcode", ":::")).contains("Type the name"));
        assertTrue(failure("emoji", options()).contains("Type the name"));
    }

    @Test
    public void namesLikeToStringDoNotFindThingsOnTheObjectPrototype() throws Exception {
        assertTrue(failure("emoji", options("shortcode", "constructor")).length() > 0);
        assertTrue(failure("emoji", options("shortcode", "tostring")).length() > 0);
        assertTrue(failure("emoji", options("shortcode", "__proto__")).length() > 0);
    }
}
