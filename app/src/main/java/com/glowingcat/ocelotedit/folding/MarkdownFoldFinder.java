/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.ArrayList;
import java.util.List;

/**
 * Folds a Markdown heading with everything up to the next heading of the same or a higher level, and
 * fenced code blocks. Headings inside a code block are ignored.
 */
public final class MarkdownFoldFinder implements FoldFinder {

    private record Heading(int level, int line) {}

    @Override
    public List<FoldRange> find(String text) {
        List<FoldRange> raw = new ArrayList<>();
        List<Heading> stack = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        int lastContent = -1;
        String fence = null;
        int fenceLine = 0;
        for (int i = 0; i < lines.length; i++) {
            String s = lines[i].stripTrailing();
            String t = s.stripLeading();
            boolean indentedCode = s.length() - t.length() >= 4;
            if (fence != null) {
                if (t.startsWith(fence) && t.strip().replace(fence.substring(0, 1), "").isEmpty()) {
                    raw.add(new FoldRange(fenceLine, i, true));
                    fence = null;
                }
                lastContent = i;
                continue;
            }
            if (!indentedCode && (t.startsWith("```") || t.startsWith("~~~"))) {
                char ch = t.charAt(0);
                int len = 0;
                while (len < t.length() && t.charAt(len) == ch) len++;
                fence = String.valueOf(ch).repeat(len);
                fenceLine = i;
                lastContent = i;
                continue;
            }
            int level = indentedCode ? 0 : headingLevel(t);
            if (level > 0) {
                while (!stack.isEmpty() && stack.get(stack.size() - 1).level() >= level) {
                    Heading h = stack.remove(stack.size() - 1);
                    raw.add(new FoldRange(h.line(), lastContent, false));
                }
                stack.add(new Heading(level, i));
            }
            if (!s.isEmpty()) lastContent = i;
        }
        for (Heading h : stack) raw.add(new FoldRange(h.line(), lastContent, false));
        if (fence != null) raw.add(new FoldRange(fenceLine, lastContent, false)); // never closed
        return FoldRanges.normalize(raw);
    }

    /** 1 to 6 for a line such as {@code ## Title}, else 0. */
    private static int headingLevel(String t) {
        int n = 0;
        while (n < t.length() && t.charAt(n) == '#') n++;
        if (n >= 1 && n <= 6 && (n == t.length() || t.charAt(n) == ' ' || t.charAt(n) == '\t')) return n;
        return 0;
    }
}
