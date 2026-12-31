/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** The fields of a {@link FormSpec} as Swing controls, and a way to read what the user entered. */
public final class FormPanel extends JPanel {

    private final FormSpec spec;
    private final Map<String, JComponent> inputs = new LinkedHashMap<>();
    private final Map<String, FormSpec.Field> fieldsById = new LinkedHashMap<>();

    public FormPanel(FormSpec spec) {
        super(new GridBagLayout());
        this.spec = spec;
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.anchor = GridBagConstraints.NORTHWEST;
        int row = 0;
        for (FormSpec.Field f : spec.fields()) {
            c.gridy = row++;
            switch (f.type()) {
                case LABEL -> {
                    c.gridx = 0;
                    c.gridwidth = 2;
                    c.fill = GridBagConstraints.HORIZONTAL;
                    add(new JLabel("<html><body style='width:320px'>" + escape(f.label()) + "</body></html>"), c);
                    c.gridwidth = 1;
                }
                case CHECKBOX -> {
                    JCheckBox box = new JCheckBox(f.label(), (Boolean) f.defaultValue());
                    tip(box, f);
                    c.gridx = 0;
                    c.gridwidth = 2;
                    c.fill = GridBagConstraints.NONE;
                    add(box, c);
                    c.gridwidth = 1;
                    register(f, box);
                }
                default -> {
                    JComponent input = input(f);
                    tip(input, f);
                    JLabel label = new JLabel(f.label() + (f.required() ? " *" : ""));
                    c.gridx = 0;
                    c.fill = GridBagConstraints.NONE;
                    c.weightx = 0;
                    add(label, c);
                    c.gridx = 1;
                    c.weightx = 1;
                    c.fill = f.type() == FormSpec.Type.TEXTAREA ? GridBagConstraints.BOTH : GridBagConstraints.HORIZONTAL;
                    if (f.type() == FormSpec.Type.TEXTAREA) c.weighty = 1;
                    add(input instanceof JTextArea ? new JScrollPane(input) : input, c);
                    c.weighty = 0;
                    c.weightx = 0;
                    register(f, input);
                }
            }
        }
    }

    private void register(FormSpec.Field f, JComponent input) {
        inputs.put(f.id(), input);
        fieldsById.put(f.id(), f);
    }

    private static void tip(JComponent c, FormSpec.Field f) {
        if (!f.help().isEmpty()) c.setToolTipText(f.help());
    }

    private JComponent input(FormSpec.Field f) {
        switch (f.type()) {
            case TEXTAREA -> {
                JTextArea area = new JTextArea((String) f.defaultValue(), f.rows(), 32);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                return area;
            }
            case PATH -> {
                return new PathInput(f);
            }
            case NUMBER -> {
                JSpinner spinner = new JSpinner(new SpinnerNumberModel(((Number) f.defaultValue()).doubleValue(), f.min(), f.max(), f.step()));
                JSpinner.NumberEditor editor = new JSpinner.NumberEditor(spinner, f.integer() ? "#" : "#.###########");
                spinner.setEditor(editor);
                editor.getTextField().setColumns(10);
                return spinner;
            }
            case CHOICE -> {
                if (f.style().equals("radio")) return new RadioInput(f);
                JComboBox<String> combo = new JComboBox<>(f.options().toArray(new String[0]));
                combo.setSelectedItem(f.defaultValue());
                return combo;
            }
            default -> {
                return new JTextField((String) f.defaultValue(), 28);
            }
        }
    }

    /** The folder the last file chooser was in, so the next one starts there. */
    private static File lastFolder;

    /** One choice out of several, as radio buttons one under another. */
    private static final class RadioInput extends JPanel {
        private final java.util.List<JRadioButton> buttons = new java.util.ArrayList<>();

        RadioInput(FormSpec.Field field) {
            super();
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            ButtonGroup group = new ButtonGroup();
            for (String option : field.options()) {
                JRadioButton b = new JRadioButton(option, option.equals(field.defaultValue()));
                b.setAlignmentX(Component.LEFT_ALIGNMENT);
                group.add(b);
                buttons.add(b);
                add(b);
            }
        }

        String selected() {
            for (JRadioButton b : buttons) if (b.isSelected()) return b.getText();
            return buttons.isEmpty() ? "" : buttons.get(0).getText();
        }

        void select(String option) {
            for (JRadioButton b : buttons) if (b.getText().equals(option)) b.setSelected(true);
        }
    }

    /** A file or folder the user picks: a box that shows the choice and a button that opens the file chooser. */
    private static final class PathInput extends JPanel {
        private final FormSpec.Field field;
        private final JTextField shown = new JTextField(26);
        private File chosen;

        PathInput(FormSpec.Field field) {
            super(new BorderLayout(6, 0));
            this.field = field;
            shown.setEditable(false);
            JButton choose = new JButton("Choose...");
            choose.addActionListener(e -> choose());
            add(shown, BorderLayout.CENTER);
            add(choose, BorderLayout.EAST);
        }

        private void choose() {
            JFileChooser chooser = new JFileChooser(chosen != null ? chosen.getParentFile() : lastFolder != null ? lastFolder : new File(System.getProperty("user.home")));
            chooser.setFileSelectionMode(switch (field.choose()) {
                case "folder" -> JFileChooser.DIRECTORIES_ONLY;
                case "any" -> JFileChooser.FILES_AND_DIRECTORIES;
                default -> JFileChooser.FILES_ONLY;
            });
            chooser.setDialogTitle(field.label());
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) set(chooser.getSelectedFile());
        }

        void set(File file) {
            chosen = file == null ? null : file.getAbsoluteFile();
            shown.setText(chosen == null ? "" : chosen.getPath());
            if (chosen != null) lastFolder = chosen.isDirectory() ? chosen : chosen.getParentFile();
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }

    public FormSpec spec() { return spec; }

    /** Puts a value in a field, for a form that remembers earlier answers and for tests. */
    public void setValue(String id, Object value) {
        JComponent c = inputs.get(id);
        if (c == null) throw new IllegalArgumentException("No field " + id);
        if (c instanceof JTextField t) t.setText(String.valueOf(value));
        else if (c instanceof JTextArea a) a.setText(String.valueOf(value));
        else if (c instanceof JCheckBox b) b.setSelected((Boolean) value);
        else if (c instanceof JComboBox<?> x) x.setSelectedItem(value);
        else if (c instanceof JSpinner s) s.setValue(((Number) value).doubleValue());
        else if (c instanceof RadioInput r) r.select(String.valueOf(value));
        else if (c instanceof PathInput p) p.set(value instanceof File file ? file : new File(String.valueOf(value)));
    }

    /** Null if the form is complete, else what is missing. Fields that cannot be wrong (checkboxes, choices) are not checked. */
    public String problem() {
        for (Map.Entry<String, JComponent> e : inputs.entrySet()) {
            FormSpec.Field f = fieldsById.get(e.getKey());
            if (f.required() && (e.getValue() instanceof JTextField || e.getValue() instanceof JTextArea)) {
                String v = e.getValue() instanceof JTextField t ? t.getText() : ((JTextArea) e.getValue()).getText();
                if (v.isBlank()) return "\"" + f.label() + "\" is needed.";
            }
            if (e.getValue() instanceof PathInput p) {
                if (p.chosen == null && f.required()) return "\"" + f.label() + "\" is needed.";
                if (p.chosen != null && !p.chosen.exists()) return p.chosen.getName() + " does not exist.";
            }
            if (e.getValue() instanceof JSpinner s) {
                try {
                    s.commitEdit();
                } catch (java.text.ParseException ex) {
                    return "\"" + f.label() + "\" is not a number.";
                }
            }
        }
        return null;
    }

    /** What the user entered, by field id: text as String, numbers as Double, checkboxes as Boolean. */
    public Map<String, Object> values() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, JComponent> e : inputs.entrySet()) {
            FormSpec.Field f = fieldsById.get(e.getKey());
            JComponent c = e.getValue();
            Object v;
            if (c instanceof JTextField t) v = t.getText();
            else if (c instanceof JTextArea a) v = a.getText();
            else if (c instanceof JCheckBox b) v = b.isSelected();
            else if (c instanceof JComboBox<?> x) v = String.valueOf(x.getSelectedItem());
            else if (c instanceof RadioInput r) v = r.selected();
            else if (c instanceof PathInput p) v = p.chosen == null ? null : PathValue.of(p.chosen, f.read());
            else {
                double d = ((Number) ((JSpinner) c).getValue()).doubleValue();
                v = f.integer() ? (double) Math.round(d) : d;
            }
            out.put(e.getKey(), v);
        }
        return out;
    }
}
