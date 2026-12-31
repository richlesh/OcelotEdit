/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

/** Small text operations behind the Edit menu and the status bar. */
final class TextTools {

    private TextTools() {}

    /** Number of words: runs of non-white-space characters. */
    static long words(String text) {
        long words = 0;
        boolean inWord = false;
        for (int i = 0; i < text.length(); i++) {
            boolean space = Character.isWhitespace(text.charAt(i));
            if (!space && !inWord) words++;
            inWord = !space;
        }
        return words;
    }

    /** Number of lines: one more than the line breaks, so an empty text has one. */
    static long lines(String text) {
        long lines = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') lines++;
        return lines;
    }

    /** Replaces every tab with {@code tabSize} spaces. */
    static String tabsToSpaces(String text, int tabSize) {
        return text.replace("\t", " ".repeat(tabSize));
    }

    /** Replaces each run of {@code tabSize} spaces at the start of a line with a tab. Spaces elsewhere are left alone. */
    static String leadingSpacesToTabs(String text, int tabSize) {
        String unit = " ".repeat(tabSize);
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder(text.length());
        for (int n = 0; n < lines.length; n++) {
            String line = lines[n];
            int i = 0;
            while (line.startsWith(unit, i)) {
                out.append('\t');
                i += tabSize;
            }
            out.append(line, i, line.length());
            if (n < lines.length - 1) out.append('\n');
        }
        return out.toString();
    }
}
