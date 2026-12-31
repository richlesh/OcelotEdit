/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.RSyntaxUtilities;
import org.fife.ui.rsyntaxtextarea.folding.Fold;
import org.fife.ui.rsyntaxtextarea.folding.FoldManager;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * An RSyntaxTextArea with the folding commands of OcelotEdit. RSyntaxTextArea keeps the fold state of this
 * editor, so every open file has its own. This class adds the commands, a marker (three dots and the
 * closing brace or tag) after a collapsed line, and it opens a collapsed block when the caret is put inside it (Find, Go to Line,
 * Undo and so on).
 */
public class FoldingTextArea extends RSyntaxTextArea {

    static {
        FoldParserAdapter.install();
    }

    /** The marker boxes drawn in the last paint, so a click can open the block. */
    private final List<Rectangle2D> markerBoxes = new ArrayList<>();
    private final List<Fold> markerFolds = new ArrayList<>();
    private boolean revealing;

    public FoldingTextArea(int rows, int cols) {
        super(rows, cols);
        addCaretListener(e -> revealCaret());
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                for (int i = 0; i < markerBoxes.size(); i++) {
                    if (markerBoxes.get(i).contains(e.getPoint())) {
                        markerFolds.get(i).setCollapsed(false);
                        possiblyRepaintGutter();
                        return;
                    }
                }
            }
        });
    }

    /** Puts the triangle icons in the gutter of the scroll pane that shows this editor. */
    public static void useTriangles(RTextScrollPane pane) {
        pane.getGutter().setFoldIcons(new TriangleFoldIcon(true), new TriangleFoldIcon(false));
        pane.getGutter().setExpandedFoldRenderStrategy(org.fife.ui.rtextarea.ExpandedFoldRenderStrategy.ALWAYS);
    }

    // ---------------------------------------------------------------- commands

    /** True if the text has any block that can be folded. */
    public boolean hasFolds() {
        return getFoldManager().isCodeFoldingSupportedAndEnabled() && getFoldManager().getFoldCount() > 0;
    }

    private int caretLine() {
        return getCaretLineNumber();
    }

    /** Collapses the block that starts on the caret line, or else the innermost open block around it. */
    public void collapseAtCaret() {
        if (!hasFolds()) return;
        FoldManager fm = getFoldManager();
        Fold f = fm.getFoldForLine(caretLine());
        if (f == null) {
            f = fm.getDeepestOpenFoldContaining(getCaretPosition());
        } else if (f.isCollapsed()) {
            f = f.getParent();
        }
        while (f != null && f.isCollapsed()) f = f.getParent();
        if (f != null) {
            f.setCollapsed(true);
            possiblyRepaintGutter();
        }
    }

    /** Opens the collapsed block on the caret line. */
    public void expandAtCaret() {
        if (!hasFolds()) return;
        Fold f = getFoldManager().getFoldForLine(caretLine());
        if (f != null && f.isCollapsed()) {
            f.setCollapsed(false);
            possiblyRepaintGutter();
        }
    }

    public void collapseAll() {
        collapseToLevel(1);
    }

    public void expandAll() {
        if (!hasFolds()) return;
        FoldManager fm = getFoldManager();
        for (int i = 0; i < fm.getFoldCount(); i++) expandTree(fm.getFold(i));
        possiblyRepaintGutter();
    }

    /**
     * Collapses every block nested {@code level} deep or deeper and opens the shallower ones. Level 1 is the
     * outermost blocks, so level 1 is the same as collapsing everything and level 2 shows the top blocks
     * open with the blocks inside them collapsed.
     */
    public void collapseToLevel(int level) {
        if (!hasFolds()) return;
        FoldManager fm = getFoldManager();
        for (int i = 0; i < fm.getFoldCount(); i++) expandTree(fm.getFold(i));
        for (int i = 0; i < fm.getFoldCount(); i++) collapseTree(fm.getFold(i), 1, Math.max(1, level));
        possiblyRepaintGutter();
    }

    /** The deepest nesting of the blocks, 0 if there are none. */
    public int maxFoldDepth() {
        if (!hasFolds()) return 0;
        FoldManager fm = getFoldManager();
        int max = 0;
        for (int i = 0; i < fm.getFoldCount(); i++) max = Math.max(max, depth(fm.getFold(i)));
        return max;
    }

    private static int depth(Fold f) {
        int d = 0;
        for (int i = 0; i < f.getChildCount(); i++) d = Math.max(d, depth(f.getChild(i)));
        return d + 1;
    }

    // Children first when collapsing and parents first when expanding keeps RSyntaxTextArea's count of hidden lines right
    private static void collapseTree(Fold f, int depth, int level) {
        for (int i = 0; i < f.getChildCount(); i++) collapseTree(f.getChild(i), depth + 1, level);
        if (depth >= level) f.setCollapsed(true);
    }

    private static void expandTree(Fold f) {
        f.setCollapsed(false);
        for (int i = 0; i < f.getChildCount(); i++) expandTree(f.getChild(i));
    }

    private void possiblyRepaintGutter() {
        RSyntaxUtilities.possiblyRepaintGutter(this);
        repaint();
    }

    // ---------------------------------------------------------------- reveal

    private void revealCaret() {
        reveal(getCaretPosition());
    }

    /**
     * Opens the collapsed blocks that hide an offset. RSyntaxTextArea moves a caret that is put on a hidden
     * line back out of the block, so the methods that put the caret somewhere call this first.
     */
    public void reveal(int offset) {
        if (revealing || offset < 0 || offset > getDocument().getLength()
                || !getFoldManager().isCodeFoldingSupportedAndEnabled()) return;
        FoldManager fm = getFoldManager();
        int line = getDocument().getDefaultRootElement().getElementIndex(offset);
        if (fm.getFoldCount() == 0 || !fm.isLineHidden(line)) return;
        revealing = true;
        try {
            for (Fold f = fm.getDeepestFoldContaining(offset); f != null; f = f.getParent()) {
                if (f.isCollapsed() && f.containsLine(line)) f.setCollapsed(false);
            }
        } finally {
            revealing = false;
        }
        possiblyRepaintGutter();
        SwingUtilities.invokeLater(() -> {
            try {
                scrollRectToVisible(modelToView2D(Math.min(offset, getDocument().getLength())).getBounds());
            } catch (BadLocationException ignored) {
                // the text changed again
            }
        });
    }

    @Override
    public void setCaretPosition(int position) {
        reveal(position);
        super.setCaretPosition(position);
    }

    @Override
    public void moveCaretPosition(int position) {
        reveal(position);
        super.moveCaretPosition(position);
    }

    // ---------------------------------------------------------------- marker

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        markerBoxes.clear();
        markerFolds.clear();
        if (!getFoldManager().isCodeFoldingSupportedAndEnabled()) return;
        FoldManager fm = getFoldManager();
        Rectangle clip = g.getClipBounds();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setFont(getFont());
            for (int i = 0; i < fm.getFoldCount(); i++) paintMarkers(g2, fm.getFold(i), clip);
        } finally {
            g2.dispose();
        }
    }

    private void paintMarkers(Graphics2D g, Fold f, Rectangle clip) {
        if (!f.isCollapsed()) {
            for (int i = 0; i < f.getChildCount(); i++) paintMarkers(g, f.getChild(i), clip);
            return;
        }
        try {
            int endOffset = getLineEndOffset(f.getStartLine()) - 1;
            Rectangle2D r = modelToView2D(Math.max(0, endOffset));
            if (r == null || clip != null && (r.getMaxY() < clip.y || r.getY() > clip.getMaxY())) return;
            String text = markerText(f);
            FontMetrics fm = g.getFontMetrics();
            int pad = 4;
            double x = r.getX() + fm.charWidth(' ');
            Rectangle2D box = new Rectangle2D.Double(x, r.getY() + 2, fm.stringWidth(text) + 2 * pad, r.getHeight() - 4);
            Color fg = getForeground();
            g.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 40));
            g.fill(new java.awt.geom.RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(), 8, 8));
            g.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 170));
            g.drawString(text, (float) (box.getX() + pad), (float) (r.getY() + fm.getAscent()));
            markerBoxes.add(box);
            markerFolds.add(f);
        } catch (BadLocationException ignored) {
            // folds are being recomputed; the next paint is right
        }
    }

    /** Three dots, plus the closing line of the block when it is short (a closing brace or end tag). */
    private String markerText(Fold f) throws BadLocationException {
        if (f.getFoldType() != org.fife.ui.rsyntaxtextarea.folding.FoldType.CODE
                || FoldFinders.forStyle(getSyntaxEditingStyle()) == null) {
            return "...";
        }
        int end = f.getEndLine();
        int start = getLineStartOffset(end);
        String closer = getText(start, getLineEndOffset(end) - start).strip();
        return closer.isEmpty() || closer.length() > 24 ? "..." : "... " + closer;
    }
}
