/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.junit.Test;

import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.lines;
import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.show;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BraceFoldFinderTest {

    private final BraceFoldFinder java = new BraceFoldFinder(true, true, false, false, true);
    private final BraceFoldFinder json = new BraceFoldFinder(false, false, false, false, false);

    @Test
    public void nestedBlocks() {
        String text = lines("class A {", "  void f() {", "    x();", "  }", "}");
        assertEquals("0-4, 1-3", show(java.find(text)));
    }

    @Test
    public void closingLineIsMarkedClosed() {
        assertTrue(java.find("a {\n b\n}").get(0).closed());
    }

    @Test
    public void oneLineBlocksAreNotFolds() {
        assertEquals("", show(java.find("int[] a = {1, 2};\nif (x) { y(); }\n")));
    }

    @Test
    public void bracesInStringsAndCommentsAreIgnored() {
        String text = lines("a() {", "  s = \"}\";", "  c = '}';", "  // }", "  /* } */", "}");
        assertEquals("0-5", show(java.find(text)));
    }

    @Test
    public void escapedQuoteDoesNotEndString() {
        assertEquals("0-2", show(java.find(lines("a {", "  s = \"\\\" }\";", "}"))));
    }

    @Test
    public void unterminatedQuoteEndsAtLineEnd() {
        // a stray apostrophe (a Rust lifetime, say) must not hide the rest of the file
        assertEquals("1-3", show(java.find(lines("fn f<'a>(x: &'a str)", "{", "  y", "}"))));
    }

    @Test
    public void multiLineBlockCommentFolds() {
        assertEquals("0-2", show(java.find(lines("/**", " * doc {", " */", "int x;"))));
    }

    @Test
    public void textBlockHidesItsBraces() {
        String text = lines("String s = \"\"\"", "  { not code", "  \"\"\";", "void f() {", "}");
        assertEquals("3-4", show(java.find(text)));
    }

    @Test
    public void elseKeepsItsLineVisible() {
        String text = lines("if (a) {", "  x", "} else {", "  y", "}");
        assertEquals("0-1, 2-4", show(java.find(text)));
    }

    @Test
    public void jsonObjectsAndArrays() {
        String text = lines("{", "  \"a\": [", "    1,", "    2", "  ],", "  \"b\": {", "    \"c\": \"}\"", "  }", "}");
        assertEquals("0-8, 1-4, 5-7", show(json.find(text)));
    }

    @Test
    public void jsonArrayOfObjects() {
        String text = lines("[", "  {", "    \"a\": 1", "  }, {", "    \"b\": 2", "  }", "]");
        assertEquals("0-6, 1-2, 3-5", show(json.find(text)));
    }

    @Test
    public void unmatchedClosersAndOpenersDoNotFail() {
        assertEquals("", show(java.find("} ] )\n{\n[\n")));
    }

    @Test
    public void hashCommentsWhenEnabled() {
        BraceFoldFinder perl = new BraceFoldFinder(false, false, true, false, false);
        assertEquals("0-2", show(perl.find(lines("sub f {", "  # }", "}"))));
    }

    @Test
    public void backtickStringsMayRunOverLines() {
        BraceFoldFinder js = new BraceFoldFinder(true, true, false, true, false);
        assertEquals("0-4", show(js.find(lines("f = () => {", "  s = `", "  }", "  `;", "}"))));
    }

    @Test
    public void windowsLineEndings() {
        assertEquals("0-2", show(java.find("a {\r\n  b\r\n}\r\n")));
    }
}
