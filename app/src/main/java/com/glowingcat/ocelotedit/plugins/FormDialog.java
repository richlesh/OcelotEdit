/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import javax.swing.*;
import java.awt.*;
import java.util.Map;

/** Shows a {@link FormSpec} in a dialog and returns what the user entered, or null if they cancelled. */
public final class FormDialog {

    private FormDialog() {}

    public static Map<String, Object> show(Component parent, String pluginName, FormSpec spec) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, spec.title().isEmpty() ? pluginName : spec.title(), Dialog.ModalityType.APPLICATION_MODAL);
        FormPanel form = new FormPanel(spec);
        form.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
        JLabel problem = new JLabel(" ");
        problem.setForeground(new Color(0xC0, 0x30, 0x30));
        problem.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
        Map<String, Object>[] result = new Map[1];
        JButton ok = new JButton("OK");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> {
            String p = form.problem();
            if (p != null) {
                problem.setText(p);
                return;
            }
            result[0] = form.values();
            dialog.dispose();
        });
        cancel.addActionListener(e -> dialog.dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(ok);
        JPanel south = new JPanel(new BorderLayout());
        south.add(problem, BorderLayout.NORTH);
        south.add(buttons, BorderLayout.SOUTH);
        dialog.add(form, BorderLayout.CENTER);
        dialog.add(south, BorderLayout.SOUTH);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(360, 0));
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return result[0];
    }
}
