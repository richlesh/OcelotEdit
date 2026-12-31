/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.ArrayList;
import java.util.List;

/**
 * Folds the lines between matching {@code { }} and {@code [ ]}, and multi-line block comments. Text in
 * strings and comments is ignored. Used for the C family, Java, JavaScript, Go, Rust, CSS, JSON and so on.
 */
public final class BraceFoldFinder implements FoldFinder {

    private final boolean slashSlash;
    private final boolean slashStar;
    private final boolean hash;
    private final boolean backtick;
    private final boolean tripleQuote;

    /**
     * @param slashSlash  {@code //} starts a comment
     * @param slashStar   {@code /* ... *}{@code /} is a comment
     * @param hash        {@code #} starts a comment
     * @param backtick    a backtick string may run over several lines (JavaScript, Go)
     * @param tripleQuote a {@code """} string may run over several lines (Java text blocks, Kotlin, Scala)
     */
    public BraceFoldFinder(boolean slashSlash, boolean slashStar, boolean hash, boolean backtick, boolean tripleQuote) {
        this.slashSlash = slashSlash;
        this.slashStar = slashStar;
        this.hash = hash;
        this.backtick = backtick;
        this.tripleQuote = tripleQuote;
    }

    private record Open(char ch, int line) {}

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
            } else if (slashSlash && c == '/' && i + 1 < n && text.charAt(i + 1) == '/' || hash && c == '#') {
                i = endOfLine(text, i);
            } else if (slashStar && c == '/' && i + 1 < n && text.charAt(i + 1) == '*') {
                int close = text.indexOf("*/", i + 2);
                int end = close < 0 ? n : close + 2;
                int endLine = line + count(text, i, end);
                raw.add(new FoldRange(line, endLine, close >= 0));
                line = endLine;
                i = end;
            } else if (tripleQuote && text.startsWith("\"\"\"", i)) {
                int close = text.indexOf("\"\"\"", i + 3);
                int end = close < 0 ? n : close + 3;
                line += count(text, i, end);
                i = end;
            } else if (c == '"' || c == '\'') {
                i = endOfString(text, i, c);
            } else if (c == '`' && backtick) {
                int j = i + 1;
                while (j < n && text.charAt(j) != '`') {
                    if (text.charAt(j) == '\\') j++;
                    j++;
                }
                int end = Math.min(n, j + 1);
                line += count(text, i, end);
                i = end;
            } else if (c == '{' || c == '[') {
                stack.add(new Open(c, line));
                i++;
            } else if (c == '}' || c == ']') {
                char want = c == '}' ? '{' : '[';
                int k = stack.size() - 1;
                while (k >= 0 && stack.get(k).ch() != want) k--;
                if (k >= 0) {
                    Open open = stack.get(k);
                    while (stack.size() > k) stack.remove(stack.size() - 1);
                    // "} else {" and "}, {": the closing line also opens the next block, so it stays visible
                    boolean opensAgain = opensOnRestOfLine(text, i + 1);
                    raw.add(opensAgain ? new FoldRange(open.line(), line - 1, false) : new FoldRange(open.line(), line, true));
                }
                i++;
            } else {
                i++;
            }
        }
        return FoldRanges.normalize(raw);
    }

    private int endOfLine(String text, int from) {
        int e = text.indexOf('\n', from);
        return e < 0 ? text.length() : e;
    }

    /** A quote ends at the same character that opened it, or at the end of the line. */
    private static int endOfString(String text, int from, char quote) {
        int n = text.length();
        int j = from + 1;
        while (j < n) {
            char d = text.charAt(j);
            if (d == '\n') return j;
            if (d == '\\') {
                j += 2;
                continue;
            }
            if (d == quote) return j + 1;
            j++;
        }
        return n;
    }

    private static int count(String text, int from, int to) {
        int lines = 0;
        for (int i = from; i < to; i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }

    /** True if an opening brace or bracket follows on the line, outside of a string or a trailing comment. */
    private boolean opensOnRestOfLine(String text, int from) {
        int n = text.length();
        int i = from;
        while (i < n && text.charAt(i) != '\n') {
            char c = text.charAt(i);
            if (c == '{' || c == '[') return true;
            if (c == '"' || c == '\'') {
                i = endOfString(text, i, c);
                continue;
            }
            if (slashSlash && c == '/' && i + 1 < n && text.charAt(i + 1) == '/' || hash && c == '#') return false;
            if (slashStar && c == '/' && i + 1 < n && text.charAt(i + 1) == '*') return false;
            i++;
        }
        return false;
    }
}
