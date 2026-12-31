/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.folding.Fold;
import org.fife.ui.rsyntaxtextarea.folding.FoldParser;
import org.fife.ui.rsyntaxtextarea.folding.FoldParserManager;
import org.fife.ui.rsyntaxtextarea.folding.FoldType;

import javax.swing.text.BadLocationException;
import java.util.ArrayList;
import java.util.List;

/**
 * Gives a {@link FoldFinder}'s blocks to RSyntaxTextArea, which keeps the collapsed state of blocks that are
 * still there after an edit and calls the parser again a moment after typing stops.
 */
public final class FoldParserAdapter implements FoldParser {

    /** Fold type of a block that does not end in a closing line (indentation and Markdown blocks). */
    public static final int OPEN_ENDED = FoldType.FOLD_TYPE_USER_DEFINED_MIN;

    private final FoldFinder finder;

    public FoldParserAdapter(FoldFinder finder) {
        this.finder = finder;
    }

    /** Replaces RSyntaxTextArea's own fold parser for every style that has a finder. Safe to call twice. */
    public static void install() {
        for (String style : FoldFinders.styles()) {
            FoldParserManager.get().addFoldParserMapping(style, new FoldParserAdapter(FoldFinders.forStyle(style)));
        }
    }

    @Override
    public List<Fold> getFolds(RSyntaxTextArea textArea) {
        List<FoldRange> ranges = finder.find(textArea.getText());
        List<Fold> top = new ArrayList<>();
        List<Fold> open = new ArrayList<>();
        List<FoldRange> openRanges = new ArrayList<>();
        int lines = textArea.getLineCount();
        try {
            for (FoldRange r : ranges) {
                if (r.endLine() >= lines) continue;
                while (!openRanges.isEmpty() && openRanges.get(openRanges.size() - 1).endLine() < r.startLine()) {
                    openRanges.remove(openRanges.size() - 1);
                    open.remove(open.size() - 1);
                }
                int type = r.closed() ? FoldType.CODE : OPEN_ENDED;
                int start = textArea.getLineStartOffset(r.startLine());
                Fold fold = open.isEmpty() ? new Fold(type, textArea, start) : open.get(open.size() - 1).createChild(type, start);
                fold.setEndOffset(Math.max(start, textArea.getLineEndOffset(r.endLine()) - 1));
                if (open.isEmpty()) top.add(fold);
                open.add(fold);
                openRanges.add(r);
            }
        } catch (BadLocationException e) {
            // The text changed while parsing; the next pass sees the new text
        }
        return top;
    }
}
