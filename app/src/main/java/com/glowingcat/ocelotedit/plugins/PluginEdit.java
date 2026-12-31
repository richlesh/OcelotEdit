/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

/**
 * Which part of the document a plugin command works on, worked out from its mode and the selection: the
 * part it is given as {@code text}, and the part its result replaces (the same part). Nothing here touches
 * the editor, so the rules can be tested on plain strings.
 *
 * <ul>
 * <li>{@code replace}: the selection, or the whole document if nothing is selected.</li>
 * <li>{@code insert}: the selection, or nothing (an empty string at the caret).</li>
 * <li>{@code lines}: the whole lines the selection touches, or the caret's line if nothing is selected. A line
 *     keeps its line break, so the text ends with one unless it is the last line of the document. A selection
 *     that ends just after a line break does not include the line after it.</li>
 * <li>{@code selection}: the selection exactly, or the caret's line without its line break if nothing is
 *     selected.</li>
 * </ul>
 *
 * @param from         where the part starts
 * @param to           where it ends
 * @param input        the text of the part
 * @param selected     true if the user had text selected
 * @param mode         the mode this was planned for
 * @param caretColumn  without a selection, how far the caret was from {@code from}
 */
public record PluginEdit(int from, int to, String input, boolean selected, String mode, int caretColumn) {

    public static PluginEdit plan(String mode, String full, int selectionStart, int selectionEnd, int caret) {
        int s = Math.max(0, Math.min(selectionStart, full.length()));
        int e = Math.max(s, Math.min(selectionEnd, full.length()));
        boolean selected = e > s;
        int from;
        int to;
        switch (mode) {
            case PluginManifest.INSERT -> {
                from = s;
                to = e;
            }
            case PluginManifest.LINES -> {
                from = lineStart(full, s);
                // A selection that stops just after a line break has not reached the next line
                int probe = selected && full.charAt(e - 1) == '\n' ? e - 1 : e;
                int newline = full.indexOf('\n', probe);
                to = newline < 0 ? full.length() : newline + 1;
            }
            case PluginManifest.SELECTION -> {
                if (selected) {
                    from = s;
                    to = e;
                } else {
                    from = lineStart(full, s);
                    int newline = full.indexOf('\n', s);
                    to = newline < 0 ? full.length() : newline;
                }
            }
            default -> {
                from = selected ? s : 0;
                to = selected ? e : full.length();
            }
        }
        return new PluginEdit(from, to, full.substring(from, to), selected, mode, Math.max(0, caret - from));
    }

    private static int lineStart(String full, int position) {
        return full.lastIndexOf('\n', position - 1) + 1;
    }

    /** True if the result is selected afterwards, so that the command can be run again on the same part. */
    public boolean selectsResult() {
        return selected && !PluginManifest.INSERT.equals(mode);
    }

    /**
     * Where the caret goes after {@code result} has taken the place of the part, for the modes that keep the
     * caret where it was: it stays at the same place in its line, moved by how much the line grew or shrank.
     * After an insert it is just after what was inserted.
     */
    public int caretAfter(String result) {
        if (PluginManifest.INSERT.equals(mode)) return from + result.length();
        int oldFirstLine = lineLength(input);
        int newFirstLine = lineLength(result);
        int column = Math.max(0, Math.min(newFirstLine, caretColumn + (newFirstLine - oldFirstLine)));
        return from + column;
    }

    private static int lineLength(String text) {
        int newline = text.indexOf('\n');
        return newline < 0 ? text.length() : newline;
    }
}
