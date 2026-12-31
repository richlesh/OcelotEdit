/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.hex.HexFinder;
import com.glowingcat.ocelotedit.hex.HexFormat;
import com.glowingcat.ocelotedit.hex.HexView;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** Find for the hex editor: bytes written as hex, or text in the text column's character set. */
final class HexFindDialog extends JDialog {

    /** Tests set this to search on the calling thread instead of in the background. */
    static boolean synchronous;

    private final JTextField field = new JTextField(26);
    private final JRadioButton hexButton = new JRadioButton("Hex bytes", true);
    private final JRadioButton textButton = new JRadioButton("Text");
    private final JCheckBox ignoreCase = new JCheckBox("Ignore case (ASCII letters)");
    private final JLabel status = new JLabel(" ");
    private final JButton next = new JButton("Find Next");
    private final JButton previous = new JButton("Find Previous");
    private final JButton stop = new JButton("Stop");
    private HexView view;
    private AtomicBoolean running;

    HexFindDialog(JFrame owner, HexView view) {
        super(owner, "Find Bytes", false);
        this.view = view;
        ButtonGroup group = new ButtonGroup();
        group.add(hexButton);
        group.add(textButton);
        ignoreCase.setEnabled(false);
        textButton.addActionListener(e -> ignoreCase.setEnabled(true));
        hexButton.addActionListener(e -> ignoreCase.setEnabled(false));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 14, 6, 14));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 3, 3, 3);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0; c.gridy = 0; form.add(new JLabel("Find:"), c);
        c.gridx = 1; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1; form.add(field, c);
        c.gridwidth = 1; c.fill = GridBagConstraints.NONE; c.weightx = 0;
        c.gridx = 1; c.gridy = 1; form.add(hexButton, c);
        c.gridx = 2; form.add(textButton, c);
        c.gridx = 1; c.gridy = 2; c.gridwidth = 2; form.add(ignoreCase, c);
        c.gridy = 3; c.fill = GridBagConstraints.HORIZONTAL; form.add(status, c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        stop.setVisible(false);
        JButton close = new JButton("Close");
        buttons.add(stop);
        buttons.add(previous);
        buttons.add(next);
        buttons.add(close);
        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);

        next.addActionListener(e -> search(true));
        previous.addActionListener(e -> search(false));
        stop.addActionListener(e -> { if (running != null) running.set(true); });
        close.addActionListener(e -> setVisible(false));
        field.addActionListener(e -> search(true));
        getRootPane().setDefaultButton(next);
        getRootPane().registerKeyboardAction(e -> setVisible(false), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(owner);
    }

    void setView(HexView v) {
        this.view = v;
    }

    /** Sets what to look for, for tests and for a Find that starts from the selection. */
    void setPattern(String text, boolean hex, boolean ignore) {
        field.setText(text);
        hexButton.setSelected(hex);
        textButton.setSelected(!hex);
        ignoreCase.setEnabled(!hex);
        ignoreCase.setSelected(ignore);
    }

    String statusText() { return status.getText(); }

    /** The bytes to look for, or null with a message in the status line. */
    private byte[] pattern() {
        String text = field.getText();
        byte[] p;
        if (hexButton.isSelected()) {
            p = HexFinder.hexPattern(text);
            if (p == null) status.setText("Type whole bytes in hex, such as DE AD BE EF");
        } else {
            p = HexFinder.textPattern(text, view.textEncoding().charset());
            if (p == null) {
                status.setText(text.isEmpty() ? "Type the text to find"
                        : "The text has a character that " + view.textEncoding().label() + " cannot hold");
            }
        }
        return p;
    }

    /** Finds the next or previous match from the caret and selects it. */
    void search(boolean forward) {
        if (view == null || running != null) return;
        byte[] p = pattern();
        if (p == null) return;
        boolean ignore = textButton.isSelected() && ignoreCase.isSelected();
        long from = forward ? (view.hasSelection() ? view.selectionStart() + 1 : view.caret())
                : (view.hasSelection() ? view.selectionStart() : view.caret()) - 1;
        HexView target = view;
        AtomicBoolean cancelled = new AtomicBoolean();
        if (synchronous) {
            show(target, p, HexFinder.find(target.table(), p, from, forward, ignore, cancelled::get));
            return;
        }
        running = cancelled;
        status.setText("Searching...");
        target.setEditable(false);
        next.setEnabled(false);
        previous.setEnabled(false);
        stop.setVisible(true);
        new SwingWorker<HexFinder.Result, Void>() {
            @Override
            protected HexFinder.Result doInBackground() {
                return HexFinder.find(target.table(), p, from, forward, ignore, cancelled::get);
            }

            @Override
            protected void done() {
                running = null;
                target.setEditable(true);
                next.setEnabled(true);
                previous.setEnabled(true);
                stop.setVisible(false);
                try {
                    show(target, p, cancelled.get() ? null : get());
                    if (cancelled.get()) status.setText("Stopped");
                } catch (Exception e) {
                    status.setText("The search failed: " + e.getMessage());
                }
            }
        }.execute();
    }

    private void show(HexView target, byte[] pattern, HexFinder.Result r) {
        if (r == null) {
            status.setText(status.getText().equals("Stopped") ? "Stopped" : "Not found");
            return;
        }
        target.select(r.offset(), pattern.length);
        status.setText(String.format(Locale.US, "Found at offset 0x%s (%,d)%s",
                HexFormat.offsetHex(r.offset(), 1, true), r.offset(),
                r.wrapped() ? ", after starting over" : ""));
    }
}
