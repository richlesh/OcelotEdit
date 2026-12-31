/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Folds the lines of an element from its start tag to its end tag, and multi-line comments, CDATA sections
 * and processing instructions. In HTML mode void elements ({@code br}, {@code img} ...) never open a block,
 * names are case-insensitive, the text of {@code script} and {@code style} is not scanned for tags, and an
 * element whose end tag is optional ({@code p}, {@code li}) is closed by the end tag of its parent.
 */
public final class TagFoldFinder implements FoldFinder {

    private static final Set<String> VOID = Set.of("area", "base", "basefont", "bgsound", "br", "col", "command", "embed",
            "frame", "hr", "image", "img", "input", "isindex", "keygen", "link", "meta", "param", "source", "track", "wbr");

    private final boolean html;

    /** @param html true for HTML rules, false for XML rules (case-sensitive, no void elements) */
    public TagFoldFinder(boolean html) {
        this.html = html;
    }

    private record Open(String name, int line) {}

    @Override
    public List<FoldRange> find(String text) {
        List<FoldRange> raw = new ArrayList<>();
        List<Open> stack = new ArrayList<>();
        int n = text.length();
        int line = 0;
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '\n') {
                line++;
                i++;
                continue;
            }
            if (c != '<') {
                i++;
                continue;
            }
            if (text.startsWith("<!--", i)) {
                int from = i;
                i = skipBlock(text, i, "-->", line, raw);
                line += count(text, from, i);
            } else if (text.startsWith("<![CDATA[", i)) {
                int from = i;
                i = skipBlock(text, i, "]]>", line, raw);
                line += count(text, from, i);
            } else if (text.startsWith("<?", i)) {
                int from = i;
                i = skipBlock(text, i, "?>", line, raw);
                line += count(text, from, i);
            } else if (i + 1 < n && text.charAt(i + 1) == '!') {
                int from = i;
                i = skipBlock(text, i, hasInternalSubset(text, i) ? "]>" : ">", line, raw);
                line += count(text, from, i);
            } else if (i + 1 < n && text.charAt(i + 1) == '/') {
                int j = i + 2;
                int nameEnd = nameEnd(text, j);
                String name = normalize(text.substring(j, nameEnd));
                int close = text.indexOf('>', nameEnd);
                int end = close < 0 ? n : close + 1;
                if (!name.isEmpty()) {
                    for (int k = stack.size() - 1; k >= 0; k--) {
                        if (stack.get(k).name().equals(name)) {
                            raw.add(new FoldRange(stack.get(k).line(), line, true));
                            while (stack.size() > k) stack.remove(stack.size() - 1);
                            break;
                        }
                    }
                }
                line += count(text, i, end);
                i = end;
            } else if (i + 1 < n && isNameStart(text.charAt(i + 1))) {
                int nameEnd = nameEnd(text, i + 1);
                String name = normalize(text.substring(i + 1, nameEnd));
                int tagEnd = endOfTag(text, nameEnd);
                boolean selfClosing = tagEnd - 2 >= 0 && text.charAt(tagEnd - 2) == '/';
                int startLine = line;
                line += count(text, i, tagEnd);
                i = tagEnd;
                if (selfClosing || html && VOID.contains(name)) continue;
                if (html && (name.equals("script") || name.equals("style"))) {
                    int close = indexOfIgnoreCase(text, "</" + name, i);
                    if (close < 0) close = n;
                    int rawLines = count(text, i, close);
                    // The element's own end tag is read as the next tag
                    stack.add(new Open(name, startLine));
                    line += rawLines;
                    i = close;
                } else {
                    stack.add(new Open(name, startLine));
                }
            } else {
                i++;
            }
        }
        return FoldRanges.normalize(raw);
    }

    /** Skips a construct that ends with {@code terminator}; a multi-line one becomes a fold. */
    private int skipBlock(String text, int from, String terminator, int line, List<FoldRange> raw) {
        int close = text.indexOf(terminator, from + 2);
        int end = close < 0 ? text.length() : close + terminator.length();
        int lines = count(text, from, end);
        if (lines > 0) raw.add(new FoldRange(line, line + lines, close >= 0));
        return end;
    }

    /** A DOCTYPE such as {@code <!DOCTYPE a [ ... ]>} holds {@code >} characters of its own. */
    private static boolean hasInternalSubset(String text, int from) {
        int gt = text.indexOf('>', from);
        int bracket = text.indexOf('[', from);
        return bracket >= 0 && (gt < 0 || bracket < gt);
    }

    private String normalize(String name) {
        return html ? name.toLowerCase(Locale.ROOT) : name;
    }

    private static boolean isNameStart(char c) {
        return Character.isLetter(c) || c == '_' || c == ':';
    }

    private static int nameEnd(String text, int from) {
        int j = from;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.') j++;
            else break;
        }
        return j;
    }

    /** The index after the {@code >} that ends a start tag, skipping quoted attribute values. */
    private static int endOfTag(String text, int from) {
        int n = text.length();
        int j = from;
        while (j < n) {
            char c = text.charAt(j);
            if (c == '"' || c == '\'') {
                int close = text.indexOf(c, j + 1);
                if (close < 0) return n;
                j = close + 1;
            } else if (c == '>') {
                return j + 1;
            } else {
                j++;
            }
        }
        return n;
    }

    private static int indexOfIgnoreCase(String text, String what, int from) {
        int max = text.length() - what.length();
        for (int i = from; i <= max; i++) if (text.regionMatches(true, i, what, 0, what.length())) return i;
        return -1;
    }

    private static int count(String text, int from, int to) {
        int lines = 0;
        for (int i = from; i < to; i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }
}
