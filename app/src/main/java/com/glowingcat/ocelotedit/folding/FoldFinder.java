/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.List;

/** Finds the blocks of a text that can be folded. Implementations hold no state between calls. */
public interface FoldFinder {

    /**
     * @return the foldable blocks that span at least two lines, sorted by start line and, for equal
     *         starts, by larger end first. No two blocks start on the same line, and blocks nest properly.
     */
    List<FoldRange> find(String text);
}
