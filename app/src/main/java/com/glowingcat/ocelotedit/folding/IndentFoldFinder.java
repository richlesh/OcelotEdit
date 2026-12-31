/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.ArrayList;
import java.util.List;

/**
 * Folds a line together with the more deeply indented lines that follow it, as in Python and YAML. Blank
 * lines and lines that hold only a {@code #} comment do not end a block. Trailing blank lines are not part
 * of a block.
 * shortcut: the text of multi-line strings (Python triple quotes, YAML block scalars) is treated as code, so
 * an unindented line inside one can end a block early; upgrade if that shows up in real files.
 */
public final class IndentFoldFinder implements FoldFinder {

    private final int tabWidth;

    /** @param tabWidth the number of columns a tab counts as in an indent */
    public IndentFoldFinder(int tabWidth) {
        this.tabWidth = Math.max(1, tabWidth);
    }

    private record Open(int indent, int line) {}

    @Override
    public List<FoldRange> find(String text) {
        List<FoldRange> raw = new ArrayList<>();
        List<Open> stack = new ArrayList<>();
        int lastSignificant = -1;
        int line = 0;
        int pos = 0;
        int n = text.length();
        while (pos <= n) {
            int eol = text.indexOf('\n', pos);
            if (eol < 0) eol = n;
            int indent = 0;
            int p = pos;
            while (p < eol && (text.charAt(p) == ' ' || text.charAt(p) == '\t')) {
                indent = text.charAt(p) == '\t' ? (indent / tabWidth + 1) * tabWidth : indent + 1;
                p++;
            }
            boolean blank = p >= eol || text.charAt(p) == '\r';
            if (!blank && text.charAt(p) != '#') {
                while (!stack.isEmpty() && stack.get(stack.size() - 1).indent() >= indent) {
                    Open o = stack.remove(stack.size() - 1);
                    raw.add(new FoldRange(o.line(), lastSignificant, false));
                }
                stack.add(new Open(indent, line));
                lastSignificant = line;
            }
            line++;
            if (eol >= n) break;
            pos = eol + 1;
        }
        for (Open o : stack) raw.add(new FoldRange(o.line(), lastSignificant, false));
        return FoldRanges.normalize(raw);
    }
}
