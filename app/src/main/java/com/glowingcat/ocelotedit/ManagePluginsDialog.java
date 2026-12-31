/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.plugins.PluginException;
import com.glowingcat.ocelotedit.plugins.PluginRegistry;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

/**
 * Plugins > Manage Plugins: the installed plugins, a way to install a plugin from a ZIP file, and a way to
 * remove one. It is not modal, so a plugin can be tried while it is open.
 */
final class ManagePluginsDialog extends JDialog {

    private final PluginRegistry registry;
    private final Runnable onChange;
    private final java.util.function.Supplier<String> repoUrl;
    private final DefaultListModel<PluginRegistry.Plugin> model = new DefaultListModel<>();
    private final JList<PluginRegistry.Plugin> list = new JList<>(model);
    private final JTextArea details = new JTextArea();
    private final JButton getPlugins = new JButton("Get Plugins...");
    private final JButton install = new JButton("Install...");
    private GetPluginsDialog getDialog;
    private final JButton uninstall = new JButton("Uninstall");
    private final JButton reveal = new JButton("Reveal in File Manager");
    private final JButton openFolder = new JButton("Open Plugins Folder");

    /** @param repoUrl gives the plugins repo address from the settings, each time Get Plugins is pressed */
    ManagePluginsDialog(JFrame owner, PluginRegistry registry, Runnable onChange, java.util.function.Supplier<String> repoUrl) {
        super(owner, "Manage Plugins", false);
        this.registry = registry;
        this.onChange = onChange;
        this.repoUrl = repoUrl;

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected, boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(l, value, index, selected, focus);
                PluginRegistry.Plugin p = (PluginRegistry.Plugin) value;
                label.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
                if (p.isUsable()) {
                    String version = p.manifest().version().isEmpty() ? "" : "  " + p.manifest().version();
                    label.setText(p.displayName() + version + (p.isFolder() ? "  (folder)" : ""));
                } else {
                    label.setText(p.displayName() + "  (cannot be used)");
                    if (!selected) label.setForeground(UIManager.getColor("Label.disabledForeground"));
                }
                return label;
            }
        });
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showDetails();
        });

        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        details.setOpaque(false);

        JScrollPane listScroll = new JScrollPane(list);
        JScrollPane detailScroll = new JScrollPane(details);
        detailScroll.setBorder(BorderFactory.createEmptyBorder());
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, detailScroll);
        split.setResizeWeight(0.4);
        split.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));

        getPlugins.addActionListener(e -> openGetPlugins());
        install.addActionListener(e -> {
            File zip = OcelotWindow.prompts.choosePluginZip(this);
            if (zip != null) install(zip);
        });
        uninstall.addActionListener(e -> uninstallSelected());
        reveal.addActionListener(e -> {
            PluginRegistry.Plugin p = list.getSelectedValue();
            if (p != null) OcelotWindow.revealFile(p.location());
        });
        openFolder.addActionListener(e -> {
            File dir = registry.dir();
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            OcelotWindow.openFolder(dir);
        });
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT));
        left.add(getPlugins);
        left.add(install);
        left.add(uninstall);
        left.add(reveal);
        left.add(openFolder);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.add(left, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        right.add(close);
        buttons.add(right, BorderLayout.EAST);

        add(split, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(close);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setSize(760, 420);
        setMinimumSize(new Dimension(620, 320));
        setLocationRelativeTo(owner);
        reload();
    }

    /** Reads the plugins folder again and shows what is in it. */
    void reload() {
        PluginRegistry.Plugin selected = list.getSelectedValue();
        File selectedLocation = selected == null ? null : selected.location();
        model.clear();
        List<PluginRegistry.Plugin> plugins = registry.refresh();
        for (PluginRegistry.Plugin p : plugins) model.addElement(p);
        int index = -1;
        for (int i = 0; i < model.size(); i++) if (model.get(i).location().equals(selectedLocation)) index = i;
        if (index < 0 && !model.isEmpty()) index = 0;
        if (index >= 0) list.setSelectedIndex(index);
        showDetails();
    }

    private void showDetails() {
        PluginRegistry.Plugin p = list.getSelectedValue();
        uninstall.setEnabled(p != null && !p.isFolder());
        uninstall.setToolTipText(p != null && p.isFolder() ? "A folder of loose files is removed in the file manager" : null);
        reveal.setEnabled(p != null);
        if (p == null) {
            details.setText("No plugins are installed.\n\nChoose Install... to add a plugin from a ZIP file, or put plugins in\n" + registry.dir()
                    + "\n\nThe ZIP file or folder of each plugin goes directly in that folder.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (p.isUsable()) {
            sb.append(p.manifest().name());
            if (!p.manifest().version().isEmpty()) sb.append("  ").append(p.manifest().version());
            sb.append('\n');
            if (!p.manifest().author().isEmpty()) sb.append("by ").append(p.manifest().author()).append('\n');
            if (!p.manifest().description().isEmpty()) sb.append('\n').append(p.manifest().description()).append('\n');
            sb.append("\nId: ").append(p.manifest().id());
        } else {
            sb.append(p.location().getName()).append("\n\nThis plugin cannot be used:\n").append(p.error());
        }
        sb.append("\n\n").append(p.isFolder() ? "Folder: " : "ZIP file: ").append(p.location().getAbsolutePath());
        if (p.isFolder()) sb.append("\nA folder of loose files is for developing a plugin. It is removed in the file manager.");
        details.setText(sb.toString());
        details.setCaretPosition(0);
    }

    /** Opens the window that lists the plugins that can be downloaded. */
    void openGetPlugins() {
        // The address is read from the settings each time, so a change in Settings takes effect at once
        if (getDialog != null && getDialog.isDisplayable()) getDialog.dispose();
        com.glowingcat.ocelotedit.plugins.PluginCatalog catalog;
        try {
            catalog = com.glowingcat.ocelotedit.plugins.PluginCatalog.forRepo(repoUrl.get(), "OcelotEdit/" + AppVersion.get());
        } catch (IllegalArgumentException e) {
            OcelotWindow.prompts.error(this, "Get Plugins", e.getMessage() + "\n\nChange the Plugins repo URL in Settings.");
            return;
        }
        getDialog = new GetPluginsDialog(this, registry, catalog, this::reload);
        getDialog.setVisible(true);
        getDialog.toFront();
    }

    GetPluginsDialog getPluginsDialog() { return getDialog; }

    /** Installs a plugin ZIP and selects it. Problems are shown to the user. */
    void install(File zip) {
        PluginRegistry.Plugin candidate = PluginRegistry.load(zip);
        String newVersion = candidate.isUsable() ? candidate.manifest().version() : "";
        try {
            PluginRegistry.Plugin installed = registry.install(zip,
                    existing -> OcelotWindow.prompts.confirmReplacePlugin(this, existing.displayName(), existing.manifest().version(), newVersion));
            if (installed == null) return;
            reload();
            for (int i = 0; i < model.size(); i++) if (model.get(i).location().equals(installed.location())) list.setSelectedIndex(i);
            onChange.run();
        } catch (PluginException e) {
            OcelotWindow.prompts.error(this, "Install Plugin", e.getMessage());
        }
    }

    /** Deletes the selected plugin's ZIP after asking. A folder cannot be uninstalled here. */
    void uninstallSelected() {
        PluginRegistry.Plugin p = list.getSelectedValue();
        if (p == null || p.isFolder()) return;
        if (!OcelotWindow.prompts.confirmUninstallPlugin(this, p.displayName())) return;
        try {
            registry.uninstall(p);
            reload();
            onChange.run();
        } catch (PluginException e) {
            OcelotWindow.prompts.error(this, "Uninstall Plugin", e.getMessage());
        }
    }

    // ---- for tests

    int pluginCount() { return model.size(); }
    PluginRegistry.Plugin plugin(int index) { return model.get(index); }
    void select(int index) { list.setSelectedIndex(index); }
    String detailText() { return details.getText(); }
    boolean isUninstallEnabled() { return uninstall.isEnabled(); }
    boolean isRevealEnabled() { return reveal.isEnabled(); }
}
