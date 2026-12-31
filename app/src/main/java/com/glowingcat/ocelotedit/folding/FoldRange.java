/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

/**
 * A block of lines that can be collapsed. Lines are 0-based. The line {@code startLine} stays visible
 * when the block is collapsed and lines {@code startLine + 1} to {@code endLine} are hidden.
 *
 * @param closed true if the last line closes the block (a brace or an end tag), so a collapsed block can
 *               show it after the marker, as in {@code { ... }}
 */
public record FoldRange(int startLine, int endLine, boolean closed) {
}
