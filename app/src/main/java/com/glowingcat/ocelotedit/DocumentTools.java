/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Checks and re-indents JSON and XML text. Nothing here reads files or the network. */
final class DocumentTools {

    private DocumentTools() {}

    /** What is wrong with a document, and where. Line and column count from 1; 0 means unknown. */
    static final class Problem extends Exception {
        final int line;
        final int column;

        Problem(String message, int line, int column) {
            super(message);
            this.line = line;
            this.column = column;
        }
    }

    enum Kind {
        JSON("JSON"), XML("XML");

        final String label;

        Kind(String label) { this.label = label; }
    }

    /** The kind of document a syntax style holds, or null if there are no tools for it. */
    static Kind kindOf(String syntaxStyle) {
        if (SyntaxConstants.SYNTAX_STYLE_JSON.equals(syntaxStyle) || SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS.equals(syntaxStyle)) {
            return Kind.JSON;
        }
        if (SyntaxConstants.SYNTAX_STYLE_XML.equals(syntaxStyle)) return Kind.XML;
        return null;
    }

    static boolean allowsComments(String syntaxStyle) {
        return SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS.equals(syntaxStyle);
    }

    // ================================================================ validate

    /** Throws a {@link Problem} if the text is not a well-formed document of the kind. */
    static void validate(Kind kind, String text, boolean comments) throws Problem {
        if (kind == Kind.JSON) copyJson(text, comments, null);
        else parseXml(text);
    }

    // ================================================================ format

    /**
     * The text laid out with one nesting level per {@code indent}. JSON is copied token by token, so numbers
     * keep their spelling and repeated keys are kept; the rest of the layout is replaced.
     */
    static String format(Kind kind, String text, String indent) throws Problem {
        if (kind == Kind.JSON) {
            StringWriter out = new StringWriter();
            JsonWriter writer = new JsonWriter(out);
            writer.setIndent(indent);
            writer.setHtmlSafe(false);
            writer.setSerializeNulls(true);
            copyJson(text, false, writer);
            return out.toString() + "\n";
        }
        return formatXml(text, indent);
    }

    private static final Pattern GSON_POSITION = Pattern.compile("line (\\d+) column (\\d+)");

    /** Reads every token, so the whole text is checked, and writes them to {@code writer} when there is one. */
    private static void copyJson(String text, boolean comments, JsonWriter writer) throws Problem {
        JsonReader reader = new JsonReader(new StringReader(text));
        reader.setLenient(comments);
        try {
            if (text.isBlank()) throw new Problem("The document is empty.", 1, 1);
            int depth = 0;
            boolean wroteTop = false;
            while (true) {
                JsonToken token = reader.peek();
                if (token == JsonToken.END_DOCUMENT) break;
                if (depth == 0 && wroteTop) throw new Problem("More than one value at the top level.", lineOf(reader), columnOf(reader));
                switch (token) {
                    case BEGIN_ARRAY -> { reader.beginArray(); if (writer != null) writer.beginArray(); depth++; }
                    case END_ARRAY -> { reader.endArray(); if (writer != null) writer.endArray(); depth--; }
                    case BEGIN_OBJECT -> { reader.beginObject(); if (writer != null) writer.beginObject(); depth++; }
                    case END_OBJECT -> { reader.endObject(); if (writer != null) writer.endObject(); depth--; }
                    case NAME -> { String n = reader.nextName(); if (writer != null) writer.name(n); }
                    case STRING -> { String s = reader.nextString(); if (writer != null) writer.value(s); }
                    case NUMBER -> { String n = reader.nextString(); if (writer != null) writer.jsonValue(n); }
                    case BOOLEAN -> { boolean b = reader.nextBoolean(); if (writer != null) writer.value(b); }
                    case NULL -> { reader.nextNull(); if (writer != null) writer.nullValue(); }
                    default -> throw new Problem("Unexpected " + token, lineOf(reader), columnOf(reader));
                }
                if (depth == 0) wroteTop = true;
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof Problem) throw (Problem) e;
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            Matcher m = GSON_POSITION.matcher(message);
            int line = 0, column = 0;
            if (m.find()) {
                line = Integer.parseInt(m.group(1));
                column = Integer.parseInt(m.group(2));
            }
            throw new Problem(plain(message), line, column);
        }
    }

    private static int lineOf(JsonReader r) {
        Matcher m = GSON_POSITION.matcher(r.toString());
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static int columnOf(JsonReader r) {
        Matcher m = GSON_POSITION.matcher(r.toString());
        return m.find() ? Integer.parseInt(m.group(2)) : 0;
    }

    /** Gson's messages end with a link to its troubleshooting page and repeat the position; keep the first sentence. */
    private static String plain(String gson) {
        String s = gson;
        int see = s.indexOf("\nSee ");
        if (see >= 0) s = s.substring(0, see);
        return s.trim();
    }

    // ================================================================ XML

    private static DocumentBuilder xmlBuilder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        f.setCoalescing(false);
        f.setIgnoringComments(false);
        DocumentBuilder b = f.newDocumentBuilder();
        b.setErrorHandler(null); // errors are thrown, not printed
        return b;
    }

    private static Document parseXml(String text) throws Problem {
        if (text.isBlank()) throw new Problem("The document is empty.", 1, 1);
        try {
            return xmlBuilder().parse(new InputSource(new StringReader(text)));
        } catch (SAXParseException e) {
            throw new Problem(e.getMessage(), e.getLineNumber(), e.getColumnNumber());
        } catch (Exception e) {
            throw new Problem(e.getMessage() == null ? e.toString() : e.getMessage(), 0, 0);
        }
    }

    private static String formatXml(String text, String indent) throws Problem {
        Document doc = parseXml(text);
        if (doc.getDoctype() != null) {
            throw new Problem("Formatting is not available for a document with a DOCTYPE, because its entities would be changed.", 0, 0);
        }
        if (hasMixedContent(doc)) {
            throw new Problem("Formatting is not available because some text sits beside elements, and its spaces would change.", 0, 0);
        }
        stripBlankText(doc);
        boolean declaration = text.stripLeading().startsWith("<?xml");
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer t = tf.newTransformer();
            t.setOutputProperty(OutputKeys.INDENT, "yes");
            t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "1");
            t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, declaration ? "no" : "yes");
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            if (declaration && doc.getXmlStandalone()) t.setOutputProperty(OutputKeys.STANDALONE, "yes");
            StringWriter out = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(out));
            String result = out.toString().replace("\r\n", "\n");
            if (declaration) {
                // The transformer adds standalone="no" and may run the declaration into the root element
                int end = result.indexOf("?>");
                if (end > 0) {
                    String head = result.substring(0, end + 2);
                    if (!text.substring(0, Math.min(text.length(), text.indexOf("?>") + 2)).contains("standalone")) {
                        head = head.replace(" standalone=\"no\"", "");
                    }
                    String rest = result.substring(end + 2).stripLeading();
                    result = head + "\n" + rest;
                }
            }
            // The transformer indents with one space per level; give each level the wanted indent
            StringBuilder sb = new StringBuilder();
            for (String line : result.split("\n", -1)) {
                int n = 0;
                while (n < line.length() && line.charAt(n) == ' ') n++;
                sb.append(indent.repeat(n)).append(line.substring(n)).append('\n');
            }
            String s = sb.toString();
            while (s.endsWith("\n\n")) s = s.substring(0, s.length() - 1);
            return s;
        } catch (Exception e) {
            throw new Problem(e.getMessage() == null ? e.toString() : e.getMessage(), 0, 0);
        }
    }

    /** True if some element has text (not only spaces) next to child elements. */
    private static boolean hasMixedContent(Node node) {
        boolean text = false, elements = false;
        NodeList kids = node.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node k = kids.item(i);
            switch (k.getNodeType()) {
                case Node.TEXT_NODE, Node.CDATA_SECTION_NODE, Node.ENTITY_REFERENCE_NODE -> {
                    if (!k.getNodeValue().isBlank()) text = true;
                }
                case Node.ELEMENT_NODE -> {
                    elements = true;
                    if (hasMixedContent(k)) return true;
                }
                default -> { }
            }
        }
        return node.getNodeType() == Node.ELEMENT_NODE && text && elements;
    }

    /** Removes the text nodes that are only spaces, so the transformer lays the document out by itself. */
    private static void stripBlankText(Node node) {
        List<Node> blank = new ArrayList<>();
        NodeList kids = node.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node k = kids.item(i);
            if (k.getNodeType() == Node.TEXT_NODE && k.getNodeValue().isBlank() && node.getNodeType() != Node.DOCUMENT_NODE
                    && !hasTextSibling(kids, k)) {
                blank.add(k);
            } else if (k.getNodeType() == Node.TEXT_NODE && k.getNodeValue().isBlank()) {
                if (node.getNodeType() == Node.DOCUMENT_NODE) blank.add(k);
            } else {
                stripBlankText(k);
            }
        }
        for (Node b : blank) node.removeChild(b);
    }

    /** True if the element has real text next to this blank piece, which makes it mixed content whose spaces mean something. */
    private static boolean hasTextSibling(NodeList kids, Node self) {
        for (int i = 0; i < kids.getLength(); i++) {
            Node k = kids.item(i);
            if (k != self && (k.getNodeType() == Node.TEXT_NODE || k.getNodeType() == Node.CDATA_SECTION_NODE) && !k.getNodeValue().isBlank()) {
                return true;
            }
        }
        return false;
    }
}
