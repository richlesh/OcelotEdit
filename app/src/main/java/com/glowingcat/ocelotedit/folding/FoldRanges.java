/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Helpers shared by the fold finders. */
final class FoldRanges {

    private FoldRanges() {}

    /**
     * Sorts, drops one-line blocks, keeps only the outermost block when several start on one line, and drops a
     * block that crosses another one (possible only with malformed text).
     * shortcut: when two blocks start on the same line (such as {@code [{}) the inner one is not foldable,
     * because the gutter has one triangle per line.
     */
    static List<FoldRange> normalize(List<FoldRange> raw) {
        List<FoldRange> sorted = new ArrayList<>();
        for (FoldRange r : raw) if (r.endLine() > r.startLine()) sorted.add(r);
        sorted.sort(Comparator.comparingInt(FoldRange::startLine).thenComparing(Comparator.comparingInt(FoldRange::endLine).reversed()));
        List<FoldRange> out = new ArrayList<>();
        List<FoldRange> open = new ArrayList<>();
        int lastStart = -1;
        for (FoldRange r : sorted) {
            if (r.startLine() == lastStart) continue;
            while (!open.isEmpty() && open.get(open.size() - 1).endLine() < r.startLine()) open.remove(open.size() - 1);
            if (!open.isEmpty() && r.endLine() > open.get(open.size() - 1).endLine()) continue; // crosses its parent
            // A block that starts on the line where its parent ends would be hidden with the parent's last line
            if (!open.isEmpty() && r.startLine() == open.get(open.size() - 1).endLine()) continue;
            lastStart = r.startLine();
            out.add(r);
            open.add(r);
        }
        return out;
    }
}
