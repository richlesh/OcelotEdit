/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.plugins.Background;
import com.glowingcat.ocelotedit.plugins.PluginCatalog;
import com.glowingcat.ocelotedit.plugins.PluginException;
import com.glowingcat.ocelotedit.plugins.PluginRegistry;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manage Plugins > Get Plugins: the plugins that can be downloaded, with what is installed already, and a
 * button that downloads and installs the ones that are selected. The list is read when the window opens.
 */
final class GetPluginsDialog extends JDialog {

    private static final String[] COLUMNS = {"Plugin", "Version", "Author", "Status"};

    private final PluginRegistry registry;
    private final PluginCatalog catalog;
    private final Runnable onInstalled;
    private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JTextArea details = new JTextArea();
    private final JLabel status = new JLabel(" ");
    private final JButton install = new JButton("Install Selected");
    private final JButton refresh = new JButton("Refresh");
    private List<PluginCatalog.Entry> entries = List.of();
    private Map<String, String> installedVersions = Map.of();
    private boolean busy;

    GetPluginsDialog(Window owner, PluginRegistry registry, PluginCatalog catalog, Runnable onInstalled) {
        super(owner, "Get Plugins", ModalityType.MODELESS);
        this.registry = registry;
        this.catalog = catalog;
        this.onInstalled = onInstalled;

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setFillsViewportHeight(true);
        table.setRowHeight(table.getRowHeight() + 6);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getColumnModel().getColumn(1).setPreferredWidth(70);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
        table.getColumnModel().getColumn(3).setPreferredWidth(140);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) selectionChanged();
        });

        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setRows(4);
        details.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        details.setOpaque(false);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(8, 12, 4, 12));
        top.add(status, BorderLayout.CENTER);

        JScrollPane tableScroll = new JScrollPane(table);
        JScrollPane detailScroll = new JScrollPane(details);
        detailScroll.setBorder(BorderFactory.createTitledBorder("About the selected plugin"));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detailScroll);
        split.setResizeWeight(0.7);
        split.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));

        JLabel note = new JLabel("<html>A plugin runs in a sandbox: it cannot open your files or use the network, except a file or folder you pick for it in its own dialog. It can change the text you run it on, so install plugins from people you trust.</html>");
        note.setBorder(BorderFactory.createEmptyBorder(6, 12, 2, 12));
        note.setFont(note.getFont().deriveFont(Font.PLAIN, 11f));

        install.setEnabled(false);
        install.addActionListener(e -> installSelected());
        refresh.addActionListener(e -> load());
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(refresh);
        buttons.add(install);
        buttons.add(close);
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(note, BorderLayout.NORTH);
        bottom.add(buttons, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(install);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setSize(720, 480);
        setMinimumSize(new Dimension(560, 360));
        setLocationRelativeTo(owner);
        load();
    }

    // ================================================================ the list

    /** Downloads the list of plugins again. */
    void load() {
        if (busy) return;
        setBusy(true, "Getting the list of plugins...");
        Background.run(catalog::fetch, (list, error) -> {
            busy = false;
            entries = error == null ? list : List.of();
            showRows();
            refresh.setEnabled(true);
            if (error != null) status.setText(error);
            else status.setText(list.isEmpty() ? "No plugins are available yet." : plural(list.size(), "plugin") + " available. Select the ones to install.");
            selectionChanged();
        });
    }

    private void setBusy(boolean on, String text) {
        busy = on;
        status.setText(text);
        install.setEnabled(false);
        refresh.setEnabled(!on);
    }

    private void showRows() {
        Map<String, String> installed = new HashMap<>();
        for (PluginRegistry.Plugin p : registry.refresh()) {
            if (p.isUsable()) installed.put(p.manifest().id(), p.manifest().version());
        }
        installedVersions = installed;
        List<Integer> selected = new ArrayList<>();
        for (int row : table.getSelectedRows()) selected.add(row);
        model.setRowCount(0);
        for (PluginCatalog.Entry e : entries) model.addRow(new Object[]{e.name(), e.version(), e.author(), statusOf(e)});
        for (int row : selected) if (row < model.getRowCount()) table.addRowSelectionInterval(row, row);
    }

    /** "" for a plugin that is not installed, "Installed", or "Update from 1.0.0" for an older copy. */
    private String statusOf(PluginCatalog.Entry e) {
        String have = installedVersions.get(e.id());
        if (have == null) return "";
        if (have.equals(e.version())) return "Installed";
        return UpdateCheck.isNewer(e.version(), have) ? "Update from " + have : "Installed (" + have + ")";
    }

    private boolean needsInstall(PluginCatalog.Entry e) {
        String s = statusOf(e);
        return s.isEmpty() || s.startsWith("Update");
    }

    private List<PluginCatalog.Entry> selectedToInstall() {
        List<PluginCatalog.Entry> out = new ArrayList<>();
        for (int row : table.getSelectedRows()) {
            if (row < entries.size() && needsInstall(entries.get(row))) out.add(entries.get(row));
        }
        return out;
    }

    private void selectionChanged() {
        install.setEnabled(!busy && !selectedToInstall().isEmpty());
        int row = table.getSelectedRow();
        if (row < 0 || row >= entries.size()) {
            details.setText("");
            return;
        }
        PluginCatalog.Entry e = entries.get(row);
        StringBuilder sb = new StringBuilder(e.name());
        if (!e.version().isEmpty()) sb.append("  ").append(e.version());
        if (!e.author().isEmpty()) sb.append("\nby ").append(e.author());
        if (!e.description().isEmpty()) sb.append("\n\n").append(e.description());
        details.setText(sb.toString());
        details.setCaretPosition(0);
    }

    // ================================================================ installing

    private record Result(List<String> installed, List<String> problems) { }

    /** Downloads and installs the selected plugins that are not installed, or are older. */
    void installSelected() {
        List<PluginCatalog.Entry> wanted = selectedToInstall();
        if (busy || wanted.isEmpty()) return;
        setBusy(true, "Installing " + plural(wanted.size(), "plugin") + "...");
        Background.run(() -> {
            File temp = Files.createTempDirectory("ocelot-get").toFile();
            List<String> installed = new ArrayList<>();
            List<String> problems = new ArrayList<>();
            try {
                for (PluginCatalog.Entry e : wanted) {
                    try {
                        File zip = catalog.download(e, temp);
                        registry.install(zip, existing -> true);
                        installed.add(e.name());
                    } catch (PluginException ex) {
                        problems.add(e.name() + ": " + ex.getMessage());
                    }
                }
            } finally {
                File[] left = temp.listFiles();
                if (left != null) for (File f : left) f.delete();
                temp.delete();
            }
            return new Result(installed, problems);
        }, (result, error) -> {
            busy = false;
            refresh.setEnabled(true);
            showRows();
            if (error != null) {
                status.setText(error);
                OcelotWindow.prompts.error(this, "Get Plugins", error);
            } else {
                status.setText(result.installed().isEmpty() ? "Nothing was installed." : "Installed " + String.join(", ", result.installed()) + ".");
                if (!result.problems().isEmpty()) OcelotWindow.prompts.error(this, "Get Plugins", String.join("\n", result.problems()));
                if (!result.installed().isEmpty()) onInstalled.run();
            }
            selectionChanged();
        });
    }

    private static String plural(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    // ---- for tests

    int rowCount() { return model.getRowCount(); }
    String cell(int row, int column) { return String.valueOf(model.getValueAt(row, column)); }
    void select(int... rows) {
        table.clearSelection();
        for (int r : rows) table.addRowSelectionInterval(r, r);
    }
    boolean isInstallEnabled() { return install.isEnabled(); }
    String statusText() { return status.getText(); }
    String detailText() { return details.getText(); }
}
