/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;

/** A modal dialog for editing OcelotEdit settings: editor font and tabs, and appearance. */
public class PreferencesDialog extends JDialog {

    private static final Integer[] FONT_SIZES = {8, 9, 10, 11, 12, 13, 14, 16, 18, 20, 22, 24, 28, 32, 36};

    private final JComboBox<String> fontCombo;
    private final JComboBox<Integer> sizeCombo;
    private final JComboBox<String> themeCombo;
    private final JCheckBox useTabsBox;
    private final JSpinner tabSizeSpinner;
    private final JCheckBox hexUpperBox;
    private final JCheckBox lspEnabledBox;
    private final JCheckBox lspFormatBox;
    private final JCheckBox lspOrganizeBox;
    private final JButton lspManageButton;
    private final JTextField ghostscriptField;
    private final JTextField imageConverterField;
    private final JTextField pluginsRepoField;
    private final JSpinner pluginTimeoutSpinner;
    private final Color[] highlightColor;
    private final Color[] buttonHighlightColor;
    private boolean confirmed = false;

    public PreferencesDialog(JFrame owner, Preferences prefs) {
        super(owner, "Settings", true);

        fontCombo = new JComboBox<>(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        fontCombo.setSelectedItem(prefs.getEditorFontFamily());
        sizeCombo = new JComboBox<>(FONT_SIZES);
        sizeCombo.setSelectedItem(prefs.getEditorFontSize());
        themeCombo = new JComboBox<>(new String[]{"Light", "Dark"});
        themeCombo.setSelectedItem(prefs.isDarkMode() ? "Dark" : "Light");
        useTabsBox = new JCheckBox("Use tabs", prefs.isUseTabs());
        tabSizeSpinner = new JSpinner(new SpinnerNumberModel(prefs.getTabSize(), 1, 8, 1));
        hexUpperBox = new JCheckBox("Show hex digits in capitals", prefs.isHexUppercase());
        ghostscriptField = new JTextField(prefs.getGhostscriptPath(), 22);
        ghostscriptField.setToolTipText("Leave blank to look for Ghostscript in the usual places");
        imageConverterField = new JTextField(prefs.getImageConverterPath(), 22);
        imageConverterField.setToolTipText("Converts HEIC, AVIF and JPEG 2000 for the preview (sips, magick, heif-convert or opj_decompress). Leave blank to look in the usual places");
        pluginsRepoField = new JTextField(prefs.getPluginsRepoUrl(), 30);
        pluginsRepoField.setToolTipText("Get Plugins starts here. Leave it as it is to get the plugins of the newest OcelotEdit release.");
        pluginTimeoutSpinner = new JSpinner(new SpinnerNumberModel(prefs.getPluginTimeoutSeconds(),
                Preferences.MIN_PLUGIN_TIMEOUT, Preferences.MAX_PLUGIN_TIMEOUT, 1));
        pluginTimeoutSpinner.setToolTipText("A plugin command that runs longer than this is stopped, and your text is not changed.");
        lspEnabledBox = new JCheckBox("Use language servers", prefs.isLspEnabled());
        lspFormatBox = new JCheckBox("Format on save", prefs.isLspFormatOnSave());
        lspOrganizeBox = new JCheckBox("Organize imports on save", prefs.isLspOrganizeImportsOnSave());
        lspManageButton = new JButton("Manage Language Servers...");
        lspManageButton.addActionListener(e -> LspSupport.openSettingsDialog(this));
        highlightColor = new Color[]{prefs.getHighlightColorObj()};
        buttonHighlightColor = new Color[]{prefs.getButtonHighlightColorObj()};

        JPanel main = buildPanel();
        main.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(main, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton ok = new JButton("OK");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> { confirmed = true; dispose(); });
        cancel.addActionListener(e -> dispose());
        buttons.add(ok);
        buttons.add(cancel);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        pack();
        setLocationRelativeTo(owner);
        setResizable(false);
    }

    private JPanel buildPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.anchor = GridBagConstraints.WEST;
        int row = 0;

        row = header(panel, c, row, "Editor");
        row = field(panel, c, row, "Font:", fontCombo);
        row = field(panel, c, row, "Size:", sizeCombo);
        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.NONE;
        panel.add(useTabsBox, c);
        c.gridwidth = 1;
        row = field(panel, c, row, "Spaces for tab:", tabSizeSpinner);
        row = field(panel, c, row, "Highlight color:", swatch(highlightColor, "Highlight Color"));

        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(10, 6, 10, 6);
        panel.add(new JSeparator(), c);
        c.insets = new Insets(4, 6, 4, 6);
        c.gridwidth = 1;
        row = header(panel, c, row, "Hex editor");
        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.NONE;
        panel.add(hexUpperBox, c);
        c.gridwidth = 1;

        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(10, 6, 10, 6);
        panel.add(new JSeparator(), c);
        c.insets = new Insets(4, 6, 4, 6);
        c.gridwidth = 1;
        row = header(panel, c, row, "Preview");
        row = field(panel, c, row, "Ghostscript:", ghostscriptField);
        row = field(panel, c, row, "Image converter:", imageConverterField);

        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(10, 6, 10, 6);
        panel.add(new JSeparator(), c);
        c.insets = new Insets(4, 6, 4, 6);
        c.gridwidth = 1;
        row = header(panel, c, row, "Plugins");
        row = field(panel, c, row, "Plugins repo URL:", pluginsRepoField);
        row = field(panel, c, row, "Time limit (seconds):", pluginTimeoutSpinner);

        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(10, 6, 10, 6);
        panel.add(new JSeparator(), c);
        c.insets = new Insets(4, 6, 4, 6);
        c.gridwidth = 1;

        row = header(panel, c, row, "Language servers");
        for (JComponent box : new JComponent[]{lspEnabledBox, lspFormatBox, lspOrganizeBox, lspManageButton}) {
            c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.NONE;
            panel.add(box, c);
        }
        c.gridwidth = 1;

        c.gridy = row++; c.gridx = 0; c.gridwidth = 2; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(10, 6, 10, 6);
        panel.add(new JSeparator(), c);
        c.insets = new Insets(4, 6, 4, 6);
        c.gridwidth = 1;

        row = header(panel, c, row, "Appearance");
        row = field(panel, c, row, "Theme:", themeCombo);
        field(panel, c, row, "Button highlight:", swatch(buttonHighlightColor, "Button Highlight Color"));
        return panel;
    }

    private static int header(JPanel panel, GridBagConstraints c, int row, String text) {
        c.gridx = 0; c.gridy = row; c.gridwidth = 2; c.fill = GridBagConstraints.NONE;
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        panel.add(label, c);
        c.gridwidth = 1;
        return row + 1;
    }

    private static int field(JPanel panel, GridBagConstraints c, int row, String label, JComponent comp) {
        c.gridy = row; c.gridx = 0; c.fill = GridBagConstraints.NONE; c.weightx = 0;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.fill = comp instanceof JComboBox ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        c.weightx = 1;
        panel.add(comp, c);
        c.weightx = 0;
        return row + 1;
    }

    private JPanel swatch(Color[] holder, String title) {
        JPanel swatch = new JPanel();
        swatch.setBackground(holder[0]);
        swatch.setPreferredSize(new Dimension(60, 24));
        swatch.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
        swatch.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        swatch.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                Color chosen = JColorChooser.showDialog(PreferencesDialog.this, title, holder[0]);
                if (chosen != null) {
                    holder[0] = chosen;
                    swatch.setBackground(chosen);
                }
            }
        });
        return swatch;
    }

    public boolean isConfirmed() { return confirmed; }

    /** Copies the dialog's values into {@code prefs}. */
    public void applyTo(Preferences prefs) {
        prefs.setEditorFontFamily((String) fontCombo.getSelectedItem());
        prefs.setEditorFontSize((Integer) sizeCombo.getSelectedItem());
        prefs.setTheme("Dark".equals(themeCombo.getSelectedItem()) ? "dark" : "light");
        prefs.setUseTabs(useTabsBox.isSelected());
        prefs.setTabSize((Integer) tabSizeSpinner.getValue());
        prefs.setHexUppercase(hexUpperBox.isSelected());
        prefs.setGhostscriptPath(ghostscriptField.getText());
        prefs.setImageConverterPath(imageConverterField.getText());
        prefs.setPluginsRepoUrl(pluginsRepoField.getText());
        try {
            pluginTimeoutSpinner.commitEdit(); // a number typed but not yet confirmed with Return
        } catch (java.text.ParseException e) {
            // keep the last good value
        }
        prefs.setPluginTimeoutSeconds(((Number) pluginTimeoutSpinner.getValue()).intValue());
        prefs.setLspEnabled(lspEnabledBox.isSelected());
        prefs.setLspFormatOnSave(lspFormatBox.isSelected());
        prefs.setLspOrganizeImportsOnSave(lspOrganizeBox.isSelected());
        prefs.setHighlightColor(highlightColor[0]);
        prefs.setButtonHighlightColor(buttonHighlightColor[0]);
    }
}
