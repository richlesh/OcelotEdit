/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.glowingcat.ocelotedit.DocumentTools.Kind;
import com.glowingcat.ocelotedit.DocumentTools.Problem;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.junit.Test;

public class DocumentToolsTest {

    private static Problem problem(Kind kind, String text) {
        try {
            DocumentTools.validate(kind, text, false);
        } catch (Problem p) {
            return p;
        }
        fail("expected a problem for: " + text);
        return null;
    }

    @Test
    public void onlyJsonAndXmlStylesHaveTools() {
        assertEquals(Kind.JSON, DocumentTools.kindOf(SyntaxConstants.SYNTAX_STYLE_JSON));
        assertEquals(Kind.JSON, DocumentTools.kindOf(SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS));
        assertEquals(Kind.XML, DocumentTools.kindOf(SyntaxConstants.SYNTAX_STYLE_XML));
        assertNull(DocumentTools.kindOf(SyntaxConstants.SYNTAX_STYLE_YAML));
        assertNull(DocumentTools.kindOf(SyntaxConstants.SYNTAX_STYLE_NONE));
    }

    @Test
    public void goodJsonPassesAndBadJsonSaysWhere() throws Exception {
        DocumentTools.validate(Kind.JSON, "{\"a\": [1, 2.50, true, null, \"x\"]}", false);
        DocumentTools.validate(Kind.JSON, "[]", false);
        DocumentTools.validate(Kind.JSON, "42", false);

        Problem p = problem(Kind.JSON, "{\n  \"a\": 1,\n  \"b\": }\n");
        assertEquals(3, p.line);
        assertTrue(p.getMessage(), p.column > 0);
        assertTrue("no link to Gson's web page: " + p.getMessage(), !p.getMessage().contains("http"));

        assertTrue(problem(Kind.JSON, "{\"a\": 1,}").getMessage().length() > 0);
        assertTrue("single quotes are not JSON", problem(Kind.JSON, "{'a': 1}").getMessage().length() > 0);
        assertTrue("comments are not JSON", problem(Kind.JSON, "{\"a\": 1 /* x */}").getMessage().length() > 0);
        assertEquals("empty", 1, problem(Kind.JSON, "  \n").line);
        assertTrue("two values", problem(Kind.JSON, "{} {}").getMessage().length() > 0);
        assertTrue("unterminated", problem(Kind.JSON, "{\"a\": [1, 2").getMessage().length() > 0);
    }

    @Test
    public void jsonWithCommentsAllowsThem() throws Exception {
        DocumentTools.validate(Kind.JSON, "{\"a\": 1 /* x */, // y\n \"b\": 2}", true);
    }

    @Test
    public void jsonIsFormattedWithTheIndentAndNothingElseChanges() throws Exception {
        String in = "{\"b\":[1,2,{\"c\":null}],\"a\":\"\\u00e9 <&>\",\"n\":1.50,\"big\":12345678901234567890123,\"e\":1E5,\"empty\":{},\"list\":[]}";
        String out = DocumentTools.format(Kind.JSON, in, "  ");
        String expected = "{\n  \"b\": [\n    1,\n    2,\n    {\n      \"c\": null\n    }\n  ],\n"
                + "  \"a\": \"\u00e9 <&>\",\n  \"n\": 1.50,\n  \"big\": 12345678901234567890123,\n  \"e\": 1E5,\n"
                + "  \"empty\": {},\n  \"list\": []\n}\n";
        assertEquals(expected, out);
        assertEquals("formatting twice changes nothing", out, DocumentTools.format(Kind.JSON, out, "  "));
        assertTrue(DocumentTools.format(Kind.JSON, in, "\t").contains("\n\t\"b\""));
    }

    @Test
    public void repeatedJsonKeysAndKeyOrderSurviveFormatting() throws Exception {
        String out = DocumentTools.format(Kind.JSON, "{\"k\":1,\"a\":2,\"k\":3}", "  ");
        assertEquals("{\n  \"k\": 1,\n  \"a\": 2,\n  \"k\": 3\n}\n", out);
    }

    @Test
    public void badJsonIsNotFormatted() {
        try {
            DocumentTools.format(Kind.JSON, "{\"a\":", "  ");
            fail();
        } catch (Problem expected) {
            // fine
        }
    }

    @Test
    public void xmlIsCheckedWithLineAndColumn() throws Exception {
        DocumentTools.validate(Kind.XML, "<?xml version=\"1.0\"?><a x=\"1\"><b/>text<!-- c --></a>", false);
        Problem p = problem(Kind.XML, "<a>\n  <b>\n</a>");
        assertEquals(3, p.line);
        assertTrue(p.getMessage(), p.getMessage().length() > 0);
        assertEquals(1, problem(Kind.XML, "").line);
        assertTrue(problem(Kind.XML, "<a/><b/>").getMessage().length() > 0);
        assertTrue(problem(Kind.XML, "<a attr=1/>").getMessage().length() > 0);
    }

    @Test
    public void xmlIsFormattedAndKeepsItsContent() throws Exception {
        String in = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><root a=\"1\"><!-- note --><item id=\"1\">one</item><item id=\"2\"><sub/></item><cdata><![CDATA[a < b]]></cdata></root>";
        String out = DocumentTools.format(Kind.XML, in, "  ");
        assertTrue(out, out.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"));
        assertTrue(out, out.contains("\n<root a=\"1\">\n  <!-- note -->\n  <item id=\"1\">one</item>\n  <item id=\"2\">\n    <sub/>\n  </item>\n"));
        assertTrue("character data is kept", out.contains("a &lt; b") || out.contains("<![CDATA[a < b]]>"));
        assertTrue(out.endsWith("</root>\n"));
        assertEquals("formatting twice changes nothing", out, DocumentTools.format(Kind.XML, out, "  "));
        DocumentTools.validate(Kind.XML, out, false);
    }

    @Test
    public void xmlWithoutADeclarationGetsNone() throws Exception {
        String out = DocumentTools.format(Kind.XML, "<a><b>x</b></a>", "\t");
        assertEquals("<a>\n\t<b>x</b>\n</a>\n", out);
    }

    @Test
    public void textBesideElementsIsNotReformatted() throws Exception {
        try {
            DocumentTools.format(Kind.XML, "<p>Hello <b>big</b> world</p>", "  ");
            fail();
        } catch (Problem p) {
            assertTrue(p.getMessage(), p.getMessage().contains("spaces"));
        }
    }

    @Test
    public void aDoctypeOrExternalEntityIsNeverFetchedOrFormatted() throws Exception {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>";
        // Checking is fine and reads nothing; formatting is refused
        DocumentTools.validate(Kind.XML, xxe, false);
        try {
            DocumentTools.format(Kind.XML, xxe, "  ");
            fail();
        } catch (Problem p) {
            assertTrue(p.getMessage(), p.getMessage().contains("DOCTYPE"));
        }
    }
}
