/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.junit.Test;

import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.lines;
import static com.glowingcat.ocelotedit.folding.FoldFinderTestSupport.show;
import static org.junit.Assert.assertEquals;

public class TagFoldFinderTest {

    private final TagFoldFinder html = new TagFoldFinder(true);
    private final TagFoldFinder xml = new TagFoldFinder(false);

    @Test
    public void nestedElements() {
        String text = lines("<html>", "<body>", "<div>", "x", "</div>", "</body>", "</html>");
        assertEquals("0-6, 1-5, 2-4", show(html.find(text)));
    }

    @Test
    public void voidTagsDoNotOpenBlocks() {
        String text = lines("<div>", "<br>", "<img src=a.png>", "<input type=text>", "</div>");
        assertEquals("0-4", show(html.find(text)));
    }

    @Test
    public void xmlTreatsBrAsAnElement() {
        assertEquals("0-4, 1-3", show(xml.find(lines("<a>", "<br>", "x", "</br>", "</a>"))));
    }

    @Test
    public void selfClosingTags() {
        assertEquals("0-3", show(xml.find(lines("<a>", "<b/>", "<c x=\"1\" />", "</a>"))));
    }

    @Test
    public void commentsFoldAndHideTheirTags() {
        String text = lines("<a>", "<!--", "<b>", "-->", "</a>");
        assertEquals("0-4, 1-3", show(xml.find(text)));
    }

    @Test
    public void greaterThanInAttributeValue() {
        assertEquals("0-2", show(xml.find(lines("<a title=\"x > y\"", "  other='>'>", "</a>"))));
    }

    @Test
    public void htmlNamesIgnoreCase() {
        assertEquals("0-2", show(html.find(lines("<DIV>", "x", "</div>"))));
    }

    @Test
    public void xmlNamesKeepCase() {
        assertEquals("", show(xml.find(lines("<DIV>", "x", "</div>"))));
    }

    @Test
    public void scriptAndStyleAreFoldedButNotScanned() {
        String text = lines("<html>", "<script>", "if (a < b) { x = \"</div>\"; }", "var t = '<p>';", "</script>",
                "<style>", "a > b { }", "</style>", "</html>");
        assertEquals("0-8, 1-4, 5-7", show(html.find(text)));
    }

    @Test
    public void optionalEndTagsAreClosedByTheirParent() {
        String text = lines("<ul>", "<li>one", "<li>two", "</ul>", "<p>after");
        assertEquals("0-3", show(html.find(text)));
    }

    @Test
    public void xmlPrologDoctypeAndCdata() {
        String text = lines("<?xml version=\"1.0\"?>", "<!DOCTYPE a [", "<!ENTITY x \"y\">", "]>", "<a>", "<![CDATA[", "<b>", "]]>", "</a>");
        assertEquals("1-3, 4-8, 5-7", show(xml.find(text)));
    }

    @Test
    public void strayEndTagIsIgnored() {
        assertEquals("0-2", show(xml.find(lines("<a>", "</z>", "</a>"))));
    }

    @Test
    public void textWithLessThanSign() {
        assertEquals("0-2", show(html.find(lines("<p>", "1 < 2 and 3 <= 4", "</p>"))));
    }
}
