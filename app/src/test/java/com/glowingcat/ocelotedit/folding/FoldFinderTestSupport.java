/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import java.util.List;
import java.util.stream.Collectors;

/** Writes fold ranges as text such as {@code 0-3, 1-2} so a test compares one string. */
final class FoldFinderTestSupport {
    private FoldFinderTestSupport() {}

    static String show(List<FoldRange> ranges) {
        return ranges.stream().map(r -> r.startLine() + "-" + r.endLine()).collect(Collectors.joining(", "));
    }

    static String lines(String... lines) {
        return String.join("\n", lines);
    }
}
