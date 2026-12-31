/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.folding;

import javax.swing.*;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.function.Supplier;

/** The Fold menu: collapse and expand the block at the caret, all blocks, or down to a level. */
public final class FoldMenu {

    private FoldMenu() {}

    /** The "Collapse to Level" submenu lists levels 1 to this number. */
    private static final int MAX_LEVEL = 6;

    /**
     * @param editor the text editor of the selected file, or null when the selected file is not shown as text
     */
    public static JMenu create(Supplier<FoldingTextArea> editor) {
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        JMenu menu = new JMenu("Fold");
        JMenuItem collapse = item("Collapse", KeyStroke.getKeyStroke(KeyEvent.VK_OPEN_BRACKET, mask | InputEvent.ALT_DOWN_MASK),
                () -> run(editor, FoldingTextArea::collapseAtCaret));
        JMenuItem expand = item("Expand", KeyStroke.getKeyStroke(KeyEvent.VK_CLOSE_BRACKET, mask | InputEvent.ALT_DOWN_MASK),
                () -> run(editor, FoldingTextArea::expandAtCaret));
        JMenuItem collapseAll = item("Collapse All", KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, mask | InputEvent.SHIFT_DOWN_MASK),
                () -> run(editor, FoldingTextArea::collapseAll));
        JMenuItem expandAll = item("Expand All", KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, mask | InputEvent.SHIFT_DOWN_MASK),
                () -> run(editor, FoldingTextArea::expandAll));
        JMenu levels = new JMenu("Collapse to Level");
        for (int n = 1; n <= MAX_LEVEL; n++) {
            int level = n;
            levels.add(item("Level " + n, null, () -> run(editor, a -> a.collapseToLevel(level))));
        }
        menu.add(collapse);
        menu.add(expand);
        menu.addSeparator();
        menu.add(collapseAll);
        menu.add(expandAll);
        menu.add(levels);
        menu.addMenuListener(new MenuListener() {
            @Override public void menuSelected(MenuEvent e) {
                FoldingTextArea area = editor.get();
                boolean on = area != null && area.hasFolds();
                int depth = on ? area.maxFoldDepth() : 0;
                for (JMenuItem i : new JMenuItem[]{collapse, expand, collapseAll, expandAll, levels}) i.setEnabled(on);
                for (int i = 0; i < levels.getItemCount(); i++) levels.getItem(i).setEnabled(on && i < Math.max(depth, 1));
            }
            @Override public void menuDeselected(MenuEvent e) { /* nothing to undo */ }
            @Override public void menuCanceled(MenuEvent e) { /* nothing to undo */ }
        });
        return menu;
    }

    private static void run(Supplier<FoldingTextArea> editor, java.util.function.Consumer<FoldingTextArea> action) {
        FoldingTextArea area = editor.get();
        if (area != null) action.accept(area);
    }

    private static JMenuItem item(String label, KeyStroke accelerator, Runnable action) {
        JMenuItem item = new JMenuItem(label);
        if (accelerator != null) item.setAccelerator(accelerator);
        item.addActionListener(e -> action.run());
        return item;
    }
}
