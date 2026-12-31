/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static com.glowingcat.ocelotedit.plugins.PluginHarness.options;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Map;
import org.junit.Test;

/** The Comments example plugin: how comments are written for each kind of file, and toggling them. */
public class CommentsPluginTest {

    private final PluginHarness comments = new PluginHarness("comments");

    private static Map<String, Object> in(String syntax, String fileName) {
        return options("syntax", syntax, "fileName", fileName);
    }

    private String lines(String text, String syntax) throws Exception {
        return comments.run("toggleLines", text, options(), in(syntax, "x"));
    }

    private String block(String text, String syntax) throws Exception {
        return comments.run("toggleBlock", text, options(), in(syntax, "x"));
    }

    // ------------------------------------------------------------ the menu

    @Test
    public void theMenuAsksForLinesAndSelection() {
        PluginManifest.Entry menu = comments.plugin().manifest().menu();
        assertEquals("Comments", menu.label());
        assertEquals("Un/Comment lines", menu.items().get(0).label());
        assertEquals("lines", menu.items().get(0).mode());
        assertEquals("Un/Comment block", menu.items().get(1).label());
        assertEquals("selection", menu.items().get(1).mode());
    }

    // ------------------------------------------------------------ line comments

    @Test
    public void linesAreCommentedAndUncommentedAgainInTheStyleOfTheLanguage() throws Exception {
        String[][] styles = {
            {"text/java", "//"}, {"text/c", "//"}, {"text/cpp", "//"}, {"text/cs", "//"}, {"text/javascript", "//"}, {"text/typescript", "//"},
            {"text/golang", "//"}, {"text/rust", "//"}, {"text/kotlin", "//"}, {"text/scala", "//"}, {"text/php", "//"}, {"text/dart", "//"},
            {"text/groovy", "//"}, {"text/jshintrc", "//"}, {"text/less", "//"}, {"text/delphi", "//"},
            {"text/python", "#"}, {"text/ruby", "#"}, {"text/perl", "#"}, {"text/unix", "#"}, {"text/makefile", "#"}, {"text/yaml", "#"},
            {"text/dockerfile", "#"}, {"text/properties", "#"}, {"text/tcl", "#"}, {"text/hosts", "#"},
            {"text/ini", ";"}, {"text/asm", ";"}, {"text/lisp", ";"}, {"text/clojure", ";"}, {"text/nsis", ";"},
            {"text/sql", "--"}, {"text/lua", "--"}, {"text/latex", "%"}, {"text/fortran", "!"}, {"text/vb", "'"}, {"text/bat", "REM"},
        };
        for (String[] style : styles) {
            String commented = lines("first\n  second\n", style[0]);
            assertEquals(style[0], style[1] + " first\n" + style[1] + "   second\n", commented);
            assertEquals(style[0] + " round trip", "first\n  second\n", lines(commented, style[0]));
        }
    }

    @Test
    public void theMarksLineUpAtTheShallowestIndent() throws Exception {
        assertEquals("    // a();\n    // b();", lines("    a();\n    b();", "text/java"));
        assertEquals("    a();\n    b();", lines("    // a();\n    // b();", "text/java"));
        assertEquals("  //   deeper\n  // shallow", lines("    deeper\n  shallow", "text/java"));
        assertEquals("\t// a\n\t// \tb", lines("\ta\n\t\tb", "text/java"));
        assertEquals("\ta\n\t\tb", lines("\t// a\n\t// \tb", "text/java"));
    }

    @Test
    public void blankLinesAreLeftAlone() throws Exception {
        assertEquals("// a\n\n  \n// b", lines("a\n\n  \nb", "text/java"));
        assertEquals("a\n\n  \nb", lines("// a\n\n  \n// b", "text/java"));
        assertEquals("nothing but blank lines", "\n  \n", lines("\n  \n", "text/java"));
    }

    @Test
    public void someLinesCommentedMeansCommentThemAll() throws Exception {
        assertEquals("// // a\n// b", lines("// a\nb", "text/java"));
        assertEquals("# # x\n# y", lines("# x\ny", "text/python"));
    }

    @Test
    public void thePieceOfTextKeepsItsEnding() throws Exception {
        assertEquals("// a\n// b", lines("a\nb", "text/java"));
        assertEquals("// a\n// b\n", lines("a\nb\n", "text/java"));
        assertEquals("// only", lines("only", "text/java"));
        assertEquals("", lines("", "text/java"));
    }

    @Test
    public void aMarkWithoutASpaceAfterItComesOffToo() throws Exception {
        assertEquals("a\nb", lines("//a\n//b", "text/java"));
        assertEquals("  keep two spaces after the first", lines("//   keep two spaces after the first", "text/java"));
    }

    @Test
    public void iniFilesTakeEitherMarkOff() throws Exception {
        assertEquals("; a\n; b", lines("a\nb", "text/ini"));
        assertEquals("a\nb\nc", lines("# a\n; b\n;c", "text/ini"));
    }

    @Test
    public void batchFilesUseREMAndUnderstandColonsAndAnyCase() throws Exception {
        assertEquals("REM echo hi\nREM REM old", lines("echo hi\nREM old", "text/bat"));
        assertEquals("a\nb\nc", lines("REM a\nrem b\n:: c", "text/bat"));
        assertEquals("REMOVE is not a comment", "REM REMOVE x", lines("REMOVE x", "text/bat"));
    }

    // ------------------------------------------------------------ languages with block comments only

    @Test
    public void languagesWithoutLineCommentsGetTheBlockMarksAroundEachLine() throws Exception {
        assertEquals("<!-- <p>a</p> -->\n  <!-- <p>b</p> -->", lines("<p>a</p>\n  <p>b</p>", "text/html"));
        assertEquals("<p>a</p>\n  <p>b</p>", lines("<!-- <p>a</p> -->\n  <!-- <p>b</p> -->", "text/html"));
        assertEquals("/* a { color: red; } */", lines("a { color: red; }", "text/css"));
        assertEquals("a { color: red; }", lines("/* a { color: red; } */", "text/css"));
        assertEquals("<!-- x -->", lines("x", "text/xml"));
        assertEquals("<!-- text -->", lines("text", "text/markdown"));
        assertEquals("<%-- x --%>", lines("x", "text/jsp"));
        assertEquals("/* a */\n\n/* b */", lines("a\n\nb", "text/sas"));
    }

    @Test
    public void aLineThatWouldEndTheCommentEarlyIsRefused() {
        assertTrue(comments.failure("toggleLines", "a --> b", options(), in("text/html", "x")).contains("would end the comment early"));
    }

    // ------------------------------------------------------------ files it cannot know about

    @Test
    public void plainTextAsksForALanguage() {
        String m = comments.failure("toggleLines", "a", options(), in("text/plain", "notes.txt"));
        assertTrue(m, m.contains("does not know how comments are written in notes.txt") && m.contains("syntax item"));
        assertTrue(comments.failure("toggleLines", "a", options(), in("text/zzz", "")).contains("this file"));
    }

    @Test
    public void jsonAndCsvHaveNoComments() {
        assertTrue(comments.failure("toggleLines", "a", options(), in("text/json", "a.json")).contains("JSON with Comments"));
        assertTrue(comments.failure("toggleBlock", "a", options(), in("text/csv", "a.csv")).contains("CSV"));
    }

    @Test
    public void postScriptFilesAreRecognisedByTheirExtension() throws Exception {
        assertEquals("% 1 0 moveto", comments.run("toggleLines", "1 0 moveto", options(), in("text/plain", "drawing.ps")));
        assertEquals("1 0 moveto", comments.run("toggleLines", "% 1 0 moveto", options(), in("text/plain", "drawing.EPS")));
    }

    // ------------------------------------------------------------ block comments

    @Test
    public void aBlockIsWrappedAndUnwrapped() throws Exception {
        assertEquals("/* foo(a, b) */", block("foo(a, b)", "text/java"));
        assertEquals("foo(a, b)", block("/* foo(a, b) */", "text/java"));
        assertEquals("<!-- x -->", block("x", "text/html"));
        assertEquals("x", block("<!-- x -->", "text/html"));
        assertEquals("--[[ x ]]", block("x", "text/lua"));
        assertEquals("{ x }", block("x", "text/delphi"));
        assertEquals("/* x */", block("x", "text/css"));
        assertEquals("x", block("/*x*/", "text/css"));
    }

    @Test
    public void theSpacesAroundTheSelectionStayOutside() throws Exception {
        assertEquals(" /* x */ ", block(" x ", "text/java"));
        assertEquals("  x  ", block("  /* x */  ", "text/java"));
        assertEquals("\n/* x */\n", block("\nx\n", "text/java"));
    }

    @Test
    public void aBlockMayRunOverSeveralLines() throws Exception {
        assertEquals("/* a\nb\nc */", block("a\nb\nc", "text/java"));
        assertEquals("a\nb\nc", block("/* a\nb\nc */", "text/java"));
    }

    @Test
    public void anEmptyCommentGivesNothing() throws Exception {
        assertEquals("", block("/**/", "text/java"));
        assertEquals("", block("/* */", "text/java"));
    }

    @Test
    public void aBlockCannotHoldItsOwnEnd() {
        assertTrue(comments.failure("toggleBlock", "a */ b", options(), in("text/java", "x")).contains("would end the comment early"));
        assertTrue(comments.failure("toggleBlock", "/*/", options(), in("text/java", "x")).contains("would end the comment early"));
    }

    @Test
    public void nothingToCommentAndNoBlockStyleAreExplained() {
        assertTrue(comments.failure("toggleBlock", "   ", options(), in("text/java", "x")).contains("Select the text to comment"));
        assertTrue(comments.failure("toggleBlock", "", options(), in("text/java", "x")).contains("Select the text to comment"));
        String m = comments.failure("toggleBlock", "x", options(), in("text/python", "x.py"));
        assertTrue(m, m.contains("Python has no block comments") && m.contains("Un/Comment lines"));
    }
}
