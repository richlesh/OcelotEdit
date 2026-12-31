/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * An OcelotEdit window: a list of open files on the left, the editor in the middle and a
 * preview that can be shown or hidden on the right.
 */
public class OcelotWindow {

    static final List<OcelotWindow> openInstances = new ArrayList<>();
    /** What happens when the last window closes. Tests replace it so the test JVM stays alive. */
    static Runnable lastWindowClosed = () -> System.exit(0);
    /** How a file that cannot be opened is reported. Tests replace it so no dialog blocks them. */
    static java.util.function.BiConsumer<Component, String> openErrorReporter = (parent, message) ->
            JOptionPane.showMessageDialog(parent, message, "Open", JOptionPane.ERROR_MESSAGE);
    private static final boolean IS_MAC = System.getProperty("os.name", "").toLowerCase().contains("mac");

    private final JFrame frame;
    private final Preferences preferences;

    private final DefaultListModel<OpenFile> files = new DefaultListModel<>();
    private final JList<OpenFile> fileList = new JList<>(files);
    private final FileInfoPanel editorArea = new FileInfoPanel();
    private final JPanel previewPanel = new JPanel(new GridBagLayout());
    private JSplitPane leftSplit;
    private JSplitPane rightSplit;
    private JLabel filePathLabel;
    private JToggleButton previewToggle;
    private JToggleButton darkModeToggle;
    private boolean previewVisible;
    private int lastPreviewWidth = -1;
    private boolean openInProgress;

    public OcelotWindow() {
        preferences = Preferences.load();
        previewVisible = preferences.isPreviewVisible();

        frame = new JFrame("OcelotEdit");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                // The window has a size now, so the dividers can be placed
                SwingUtilities.invokeLater(OcelotWindow.this::layoutPanes);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                closeWindow();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                openInstances.remove(OcelotWindow.this);
                if (openInstances.isEmpty()) {
                    lastWindowClosed.run();
                }
            }
        });
        frame.setSize(preferences.getWindowWidth(), preferences.getWindowHeight());
        frame.setMinimumSize(new Dimension(640, 400));

        java.net.URL iconUrl = getClass().getClassLoader().getResource("app_icon_256.png");
        if (iconUrl != null) frame.setIconImage(new ImageIcon(iconUrl).getImage());

        buildMenuBar();
        buildLayout();
        installFileDrop();
        applyPreferences();
        updateSelection();

        frame.setLocationRelativeTo(null);
        // Registered at once, not when the OS reports the window open, so code that opens
        // several files in a row finds the window it just made
        openInstances.add(this);
        frame.setVisible(true);
        frame.toFront();
    }

    // =========================================================================
    // Windows
    // =========================================================================

    JFrame frame() { return frame; }

    static OcelotWindow getActiveInstance() {
        for (OcelotWindow w : openInstances) {
            if (w.frame.isActive()) return w;
        }
        return openInstances.isEmpty() ? null : openInstances.get(openInstances.size() - 1);
    }

    /** Opens a file in the active window, or in a new window if there is none. */
    static void openFileInWindow(File file) {
        OcelotWindow target = getActiveInstance();
        if (target == null) target = new OcelotWindow();
        target.openFile(file);
        target.frame.toFront();
    }

    private void closeWindow() {
        if (confirmClose()) {
            saveWindowState();
            frame.dispose();
        }
    }

    /** Asks about unsaved files. Returns false if the user cancels. */
    boolean confirmClose() {
        for (int i = 0; i < files.size(); i++) {
            OpenFile f = files.get(i);
            if (f.isDirty()) {
                int result = JOptionPane.showConfirmDialog(frame,
                        f.name() + " has unsaved changes. Close it anyway?",
                        "Unsaved Changes", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
                if (result != JOptionPane.OK_OPTION) return false;
            }
        }
        return true;
    }

    private void exitApplication() {
        for (OcelotWindow w : new ArrayList<>(openInstances)) {
            if (!w.confirmClose()) return;
        }
        for (OcelotWindow w : new ArrayList<>(openInstances)) w.saveWindowState();
        System.exit(0);
    }

    private void saveWindowState() {
        preferences.setWindowWidth(frame.getWidth());
        preferences.setWindowHeight(frame.getHeight());
        preferences.setFileListDivider(leftSplit.getDividerLocation());
        preferences.setPreviewWidth(previewVisible ? previewWidth() : Math.max(lastPreviewWidth, 100));
        preferences.setPreviewVisible(previewVisible);
        preferences.save();
    }

    // =========================================================================
    // Open files
    // =========================================================================

    List<OpenFile> openFiles() {
        List<OpenFile> list = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) list.add(files.get(i));
        return list;
    }

    OpenFile selectedFile() {
        return fileList.getSelectedValue();
    }

    /**
     * Opens a file: selects it if it is already in this window, brings the other window forward
     * if it is open there, and otherwise adds it to the list. Returns false if it cannot be read.
     */
    boolean openFile(File file) {
        OpenFile entry = new OpenFile(file);
        if (!entry.canonical().isFile() || !entry.canonical().canRead()) {
            openErrorReporter.accept(frame, "Cannot open " + file.getName()
                    + (entry.canonical().isDirectory() ? ": it is a folder." : "."));
            return false;
        }
        for (OcelotWindow w : openInstances) {
            int index = w.indexOf(entry.canonical());
            if (index >= 0) {
                w.fileList.setSelectedIndex(index);
                w.fileList.ensureIndexIsVisible(index);
                if (w != this) {
                    w.frame.toFront();
                    w.frame.requestFocus();
                }
                return true;
            }
        }
        files.addElement(entry);
        fileList.setSelectedIndex(files.size() - 1);
        fileList.ensureIndexIsVisible(files.size() - 1);
        Preferences.addRecentFile(entry.file());
        return true;
    }

    private int indexOf(File canonical) {
        for (int i = 0; i < files.size(); i++) {
            if (files.get(i).canonical().equals(canonical)) return i;
        }
        return -1;
    }

    /** Removes a file from the list, asking first if it has unsaved changes. */
    void closeFile(OpenFile f) {
        if (f == null) return;
        if (f.isDirty()) {
            int result = JOptionPane.showConfirmDialog(frame, f.name() + " has unsaved changes. Close it anyway?",
                    "Unsaved Changes", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (result != JOptionPane.OK_OPTION) return;
        }
        int index = files.indexOf(f);
        files.removeElement(f);
        if (!files.isEmpty()) fileList.setSelectedIndex(Math.min(index, files.size() - 1));
        updateSelection();
    }

    private void closeOthers(OpenFile keep) {
        for (OpenFile f : openFiles()) {
            if (f != keep) closeFile(f);
        }
    }

    private void updateSelection() {
        OpenFile f = fileList.getSelectedValue();
        editorArea.show(f == null ? null : f.file());
        filePathLabel.setText(f == null ? " " : f.file().getAbsolutePath());
        frame.setTitle(f == null ? "OcelotEdit" : "OcelotEdit - " + f.name());
    }

    private void openFileDialog() {
        if (openInProgress) return;
        openInProgress = true;
        try {
            FileDialog fd = new FileDialog(frame, "Open File", FileDialog.LOAD);
            fd.setMultipleMode(true);
            fd.setVisible(true);
            for (File f : fd.getFiles()) openFile(f);
        } finally {
            // Release after any already-queued duplicate events have been dispatched and ignored
            javax.swing.Timer release = new javax.swing.Timer(500, ev -> openInProgress = false);
            release.setRepeats(false);
            release.start();
        }
    }

    private void installFileDrop() {
        TransferHandler handler = new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                try {
                    Transferable t = support.getTransferable();
                    for (File f : (List<File>) t.getTransferData(DataFlavor.javaFileListFlavor)) openFile(f);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        };
        frame.getRootPane().setTransferHandler(handler);
        fileList.setTransferHandler(handler);
    }

    // =========================================================================
    // Menus
    // =========================================================================

    private void buildMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

        // Outside macOS the application menu has to be built by hand
        if (!IS_MAC) {
            JMenu appMenu = new JMenu("OcelotEdit");
            appMenu.add(item("About OcelotEdit", null, e -> showAboutDialog()));
            appMenu.addSeparator();
            appMenu.add(item("Settings...", null, e -> showPreferencesDialog()));
            appMenu.addSeparator();
            appMenu.add(item("Quit OcelotEdit", KeyStroke.getKeyStroke(KeyEvent.VK_Q, mask), e -> exitApplication()));
            menuBar.add(appMenu);
        }

        JMenu file = new JMenu("File");
        file.add(item("New Window", KeyStroke.getKeyStroke(KeyEvent.VK_N, mask), e -> new OcelotWindow()));
        file.add(item("Open...", KeyStroke.getKeyStroke(KeyEvent.VK_O, mask), e -> openFileDialog()));
        JMenu recent = new JMenu("Open Recent");
        recent.addMenuListener(menuListener(() -> populateRecentMenu(recent)));
        populateRecentMenu(recent);
        file.add(recent);
        file.addSeparator();
        file.add(item("Close File", KeyStroke.getKeyStroke(KeyEvent.VK_W, mask), e -> closeFile(selectedFile())));
        file.add(item("Close Window", KeyStroke.getKeyStroke(KeyEvent.VK_W, mask | InputEvent.SHIFT_DOWN_MASK), e -> closeWindow()));
        menuBar.add(file);

        JMenu view = new JMenu("View");
        view.add(item("Show/Hide Preview", KeyStroke.getKeyStroke(KeyEvent.VK_P, mask | InputEvent.SHIFT_DOWN_MASK),
                e -> setPreviewVisible(!previewVisible)));
        view.add(item("Toggle Dark Mode", null, e -> toggleDarkMode()));
        menuBar.add(view);

        JMenu window = new JMenu("Window");
        window.addMenuListener(menuListener(() -> populateWindowMenu(window, mask)));
        menuBar.add(window);

        JMenu help = new JMenu("Help");
        help.add(urlItem("Online Documentation", "https://glowingcat.com/OcelotEdit.html"));
        help.addSeparator();
        help.add(urlItem("Contact Support...", "https://form.jotform.com/261267663007053"));
        help.add(urlItem("Submit a Bug Report...", "https://github.com/richlesh/OcelotEdit/issues"));
        help.add(urlItem("Submit Feature Request...", "https://github.com/richlesh/OcelotEdit/issues"));
        help.addSeparator();
        help.add(urlItem("Purchase License Key...", "https://glowingcatsoftware.onfastspring.com/"));
        help.add(item("License Key...", null, e -> showLicenseDialog()));
        help.add(item("Check for Updates...", null, e -> checkForUpdates()));
        menuBar.add(help);

        frame.setJMenuBar(menuBar);
    }

    private static JMenuItem item(String label, KeyStroke accelerator, ActionListener action) {
        JMenuItem item = new JMenuItem(label);
        if (accelerator != null) item.setAccelerator(accelerator);
        item.addActionListener(action);
        return item;
    }

    private static JMenuItem urlItem(String label, String url) {
        return item(label, null, e -> browse(url));
    }

    static void browse(String url) {
        try {
            Desktop.getDesktop().browse(java.net.URI.create(url));
        } catch (Exception ex) {
            // Nothing useful to do if no browser is available
        }
    }

    private static javax.swing.event.MenuListener menuListener(Runnable onOpen) {
        return new javax.swing.event.MenuListener() {
            @Override public void menuSelected(javax.swing.event.MenuEvent e) { onOpen.run(); }
            @Override public void menuDeselected(javax.swing.event.MenuEvent e) { }
            @Override public void menuCanceled(javax.swing.event.MenuEvent e) { }
        };
    }

    private void populateRecentMenu(JMenu menu) {
        menu.removeAll();
        int shown = 0;
        for (String path : Preferences.getRecentFiles()) {
            File f = new File(path);
            if (!f.isFile()) {
                Preferences.removeRecentFile(path);
                continue;
            }
            JMenuItem item = new JMenuItem(f.getName());
            item.setToolTipText(path);
            item.addActionListener(e -> openFile(f));
            menu.add(item);
            shown++;
        }
        if (shown == 0) {
            JMenuItem none = new JMenuItem("(No Recent Files)");
            none.setEnabled(false);
            menu.add(none);
        } else {
            menu.addSeparator();
            menu.add(item("Clear Menu", null, e -> Preferences.clearRecentFiles()));
        }
    }

    private void populateWindowMenu(JMenu menu, int mask) {
        menu.removeAll();
        menu.add(item("Minimize", KeyStroke.getKeyStroke(KeyEvent.VK_M, mask), e -> frame.setState(Frame.ICONIFIED)));
        menu.add(item("Zoom", null, e -> frame.setExtendedState(
                (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 ? Frame.NORMAL : Frame.MAXIMIZED_BOTH)));
        menu.addSeparator();
        boolean several = openInstances.size() > 1;
        JMenuItem previous = item("Previous", KeyStroke.getKeyStroke(KeyEvent.VK_BACK_QUOTE, mask | InputEvent.SHIFT_DOWN_MASK),
                e -> switchWindow(-1));
        JMenuItem next = item("Next", KeyStroke.getKeyStroke(KeyEvent.VK_BACK_QUOTE, mask), e -> switchWindow(1));
        previous.setEnabled(several);
        next.setEnabled(several);
        menu.add(previous);
        menu.add(next);
        menu.addSeparator();
        for (OcelotWindow w : openInstances) {
            JCheckBoxMenuItem entry = new JCheckBoxMenuItem(w.frame.getTitle());
            entry.setSelected(w == this && frame.isFocused());
            entry.addActionListener(e -> {
                w.frame.toFront();
                w.frame.requestFocus();
            });
            menu.add(entry);
        }
    }

    private void switchWindow(int direction) {
        int idx = openInstances.indexOf(this);
        if (idx < 0 || openInstances.size() <= 1) return;
        OcelotWindow target = openInstances.get((idx + direction + openInstances.size()) % openInstances.size());
        target.frame.toFront();
        target.frame.requestFocus();
    }

    // =========================================================================
    // Layout
    // =========================================================================

    private void buildLayout() {
        // --- Toolbar ---
        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Separator.foreground")),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        filePathLabel = new JLabel(" ");
        filePathLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        toolbar.add(filePathLabel, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.setOpaque(false);

        java.net.URL eyeUrl = getClass().getClassLoader().getResource("eye.png");
        ImageIcon eye = eyeUrl == null ? null
                : new ImageIcon(new ImageIcon(eyeUrl).getImage().getScaledInstance(20, 20, Image.SCALE_SMOOTH));
        previewToggle = new JToggleButton(eye, previewVisible);
        if (eye == null) previewToggle.setText("Preview");
        previewToggle.setToolTipText("Show/Hide Preview");
        styleToolbarButton(previewToggle);
        previewToggle.addActionListener(e -> setPreviewVisible(previewToggle.isSelected()));
        buttons.add(previewToggle);

        darkModeToggle = new JToggleButton();
        darkModeToggle.setToolTipText("Toggle Dark Mode");
        darkModeToggle.setSelected(preferences.isDarkMode());
        darkModeToggle.setIcon(new ThemeIcon());
        styleToolbarButton(darkModeToggle);
        darkModeToggle.setOpaque(false);
        darkModeToggle.setContentAreaFilled(false);
        darkModeToggle.setBackground(null);
        darkModeToggle.addActionListener(e -> toggleDarkMode());
        buttons.add(darkModeToggle);
        toolbar.add(buttons, BorderLayout.EAST);

        // --- Open-file list ---
        fileList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        fileList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                label.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
                if (value instanceof OpenFile f) label.setToolTipText(f.file().getAbsolutePath());
                return label;
            }
        });
        fileList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updateSelection();
        });
        fileList.setComponentPopupMenu(fileListMenu());
        JScrollPane listScroll = new JScrollPane(fileList);
        listScroll.setBorder(BorderFactory.createEmptyBorder());

        // --- Preview placeholder ---
        JLabel previewLabel = new JLabel("Preview");
        previewLabel.setEnabled(false);
        previewPanel.add(previewLabel);

        rightSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorArea, previewPanel);
        rightSplit.setResizeWeight(1.0);
        rightSplit.setContinuousLayout(true);
        leftSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, rightSplit);
        leftSplit.setResizeWeight(0.0);
        leftSplit.setContinuousLayout(true);
        leftSplit.setDividerLocation(preferences.getFileListDivider());

        frame.setLayout(new BorderLayout());
        frame.add(toolbar, BorderLayout.NORTH);
        frame.add(leftSplit, BorderLayout.CENTER);
    }

    /** Places the dividers. They only mean something once the window has a size. */
    void layoutPanes() {
        leftSplit.setDividerLocation(preferences.getFileListDivider());
        if (previewVisible) {
            showPreviewPane(preferences.getPreviewWidth());
        } else {
            lastPreviewWidth = preferences.getPreviewWidth();
            rightSplit.setRightComponent(null);
        }
    }

    private void showPreviewPane(int width) {
        rightSplit.setRightComponent(previewPanel);
        rightSplit.setDividerLocation(Math.max(0, rightSplit.getWidth() - width - rightSplit.getDividerSize()));
    }

    /** Current width of the preview pane, or 0 while it is hidden. */
    int previewWidth() {
        return previewPanel.getParent() == null ? 0 : rightSplit.getWidth() - rightSplit.getDividerLocation() - rightSplit.getDividerSize();
    }

    private JPopupMenu fileListMenu() {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem close = item("Close", null, e -> closeFile(selectedFile()));
        JMenuItem closeOthers = item("Close Others", null, e -> closeOthers(selectedFile()));
        JMenuItem reveal = item("Reveal in File Manager", null, e -> reveal(selectedFile()));
        JMenuItem copyPath = item("Copy Path", null, e -> {
            OpenFile f = selectedFile();
            if (f != null) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new java.awt.datatransfer.StringSelection(f.file().getAbsolutePath()), null);
            }
        });
        menu.add(close);
        menu.add(closeOthers);
        menu.addSeparator();
        menu.add(reveal);
        menu.add(copyPath);
        menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                // Right-click selects the row under the pointer, so the menu acts on it
                Point p = fileList.getMousePosition();
                if (p != null) {
                    int index = fileList.locationToIndex(p);
                    if (index >= 0 && fileList.getCellBounds(index, index).contains(p)) fileList.setSelectedIndex(index);
                }
                boolean any = selectedFile() != null;
                close.setEnabled(any);
                closeOthers.setEnabled(any && files.size() > 1);
                reveal.setEnabled(any);
                copyPath.setEnabled(any);
            }

            @Override public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) { }
            @Override public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) { }
        });
        return menu;
    }

    private static void reveal(OpenFile f) {
        if (f == null) return;
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
                Desktop.getDesktop().browseFileDirectory(f.file());
            } else {
                Desktop.getDesktop().open(f.file().getParentFile());
            }
        } catch (Exception ex) {
            // Nothing useful to do if the file manager cannot be started
        }
    }

    private void styleToolbarButton(JToggleButton b) {
        b.setUI(new javax.swing.plaf.basic.BasicToggleButtonUI());
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setPreferredSize(new Dimension(28, 28));
        b.setContentAreaFilled(true);
        b.setOpaque(true);
        b.setBackground(b.isSelected() ? preferences.getButtonHighlightColorObj() : null);
    }

    /** Sun when the theme is dark (click for light), crescent moon when it is light (click for dark). */
    private final class ThemeIcon implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (darkModeToggle.isSelected()) {
                g2.setColor(new Color(255, 200, 0));
                int cx = x + 10, cy = y + 10;
                g2.fillOval(cx - 4, cy - 4, 8, 8);
                g2.setStroke(new BasicStroke(1.5f));
                for (int i = 0; i < 8; i++) {
                    double a = Math.toRadians(i * 45);
                    g2.drawLine(cx + (int) (6 * Math.cos(a)), cy + (int) (6 * Math.sin(a)),
                            cx + (int) (8 * Math.cos(a)), cy + (int) (8 * Math.sin(a)));
                }
            } else {
                g2.setColor(c.getForeground());
                g2.fillOval(x + 5, y + 3, 12, 12);
                Color bg = c.getParent() != null ? c.getParent().getBackground() : c.getBackground();
                g2.setColor(bg);
                g2.fillOval(x + 9, y + 2, 10, 10);
            }
            g2.dispose();
        }

        @Override public int getIconWidth() { return 20; }
        @Override public int getIconHeight() { return 20; }
    }

    // =========================================================================
    // Preview and theme
    // =========================================================================

    boolean isPreviewVisible() { return previewVisible; }

    /** True while the preview pane is in the window. */
    boolean isPreviewShowing() { return previewPanel.getParent() != null; }

    JMenuBar menuBar() { return frame.getJMenuBar(); }

    void setPreviewVisible(boolean visible) {
        if (visible == previewVisible) return;
        previewVisible = visible;
        previewToggle.setSelected(visible);
        previewToggle.setBackground(visible ? preferences.getButtonHighlightColorObj() : null);
        if (visible) {
            showPreviewPane(lastPreviewWidth > 0 ? lastPreviewWidth : preferences.getPreviewWidth());
        } else {
            lastPreviewWidth = previewWidth();
            rightSplit.setRightComponent(null);
        }
        rightSplit.revalidate();
    }

    private void toggleDarkMode() {
        boolean dark = !preferences.isDarkMode();
        preferences.setTheme(dark ? "dark" : "light");
        preferences.save();
        applyPreferences();
    }

    /** Applies the theme and fonts to every window, since a theme change reaches all of them. */
    void applyPreferences() {
        boolean dark = preferences.isDarkMode();
        boolean isDarkNow = UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatDarkLaf;
        boolean isLightNow = UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatLightLaf;
        if (dark != isDarkNow || (!dark && !isLightNow)) {
            Main.installLookAndFeel(dark);
            for (OcelotWindow w : openInstances) SwingUtilities.updateComponentTreeUI(w.frame);
            SwingUtilities.updateComponentTreeUI(frame);
        }
        darkModeToggle.setSelected(dark);
        darkModeToggle.repaint();
        previewToggle.setBackground(previewVisible ? preferences.getButtonHighlightColorObj() : null);
    }

    // =========================================================================
    // Dialogs
    // =========================================================================

    void showAboutDialog() {
        AboutDialog.show(frame, preferences);
    }

    void showPreferencesDialog() {
        PreferencesDialog dialog = new PreferencesDialog(frame, preferences);
        dialog.setVisible(true);
        if (dialog.isConfirmed()) {
            dialog.applyTo(preferences);
            preferences.save();
            applyPreferences();
        }
    }

    void showLicenseDialog() {
        LicenseDialog.show(frame, preferences);
    }

    // =========================================================================
    // Updates
    // =========================================================================

    private void checkForUpdates() {
        Thread t = new Thread(() -> {
            try {
                java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                        .followRedirects(java.net.http.HttpClient.Redirect.NORMAL).build();
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create("https://api.github.com/repos/richlesh/OcelotEdit/releases/latest"))
                        .header("Accept", "application/vnd.github+json").GET().build();
                java.net.http.HttpResponse<String> response = client.send(request,
                        java.net.http.HttpResponse.BodyHandlers.ofString());
                String tag = response.statusCode() == 200 ? UpdateCheck.tagName(response.body()) : null;
                if (tag == null) {
                    showUpdateError();
                } else if (UpdateCheck.isNewer(UpdateCheck.stripV(tag), AppVersion.get())) {
                    SwingUtilities.invokeLater(() -> browse("https://github.com/richlesh/OcelotEdit/releases"));
                } else {
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame,
                            "You have the latest release.", "Check for Updates", JOptionPane.INFORMATION_MESSAGE));
                }
            } catch (Exception ex) {
                showUpdateError();
            }
        }, "OcelotEdit-update-check");
        t.setDaemon(true);
        t.start();
    }

    private void showUpdateError() {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame,
                "Unable to check for updates. Please try again later.", "Check for Updates", JOptionPane.WARNING_MESSAGE));
    }
}
