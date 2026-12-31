/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.hex.HexFormat;
import com.glowingcat.ocelotedit.hex.HexOffsets;
import com.glowingcat.ocelotedit.hex.HexSaver;
import com.glowingcat.ocelotedit.hex.HexTextEncoding;
import com.glowingcat.ocelotedit.hex.HexView;
import com.glowingcat.ocelotedit.plugins.FormSpec;
import com.glowingcat.ocelotedit.plugins.PluginException;
import com.glowingcat.ocelotedit.plugins.PluginJob;
import com.glowingcat.ocelotedit.plugins.PluginEdit;
import com.glowingcat.ocelotedit.plugins.PluginManifest;
import com.glowingcat.ocelotedit.plugins.PluginRegistry;
import com.glowingcat.ocelotedit.plugins.ScriptRunner;
import com.glowingcat.ocelotedit.preview.PreviewPanel;
import com.glowingcat.ocelotedit.preview.Sizes;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An OcelotEdit window: a list of open files on the left, the editor in the middle with a status
 * bar under it, and a preview that can be shown or hidden on the right.
 */
public class OcelotWindow {

    static final List<OcelotWindow> openInstances = new ArrayList<>();

    /** What happens when the last window closes. Tests replace it so the test JVM stays alive. */
    static Runnable lastWindowClosed = () -> System.exit(0);

    /** The questions put to the user. Tests replace it so no dialog blocks them. */
    static Prompts prompts = new Prompts.Swing();

    private static final boolean IS_MAC = System.getProperty("os.name", "").toLowerCase().contains("mac");
    private static final String INFO_CARD = "info";

    private final JFrame frame;
    private Preferences preferences;
    private final LspSupport lsp = new LspSupport(lspHooks());

    private final DefaultListModel<OpenFile> files = new DefaultListModel<>();
    private final JList<OpenFile> fileList = new JList<>(files);
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel editorHost = new JPanel(cardLayout);
    private final FileInfoPanel infoPanel = new FileInfoPanel();
    private final Map<OpenFile, String> cards = new HashMap<>();
    private final EditorStatusBar statusBar;
    private final PreviewPanel previewPanel;
    /** Files whose preview the user closed: it is not opened again for them. */
    private final Set<OpenFile> previewHiddenBy = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<OpenFile, Long> previewVersions = new IdentityHashMap<>();
    private final javax.swing.Timer previewTimer;
    private final javax.swing.Timer countsTimer;
    private JSplitPane leftSplit;
    private JSplitPane rightSplit;
    private JLabel filePathLabel;
    private JToggleButton wordWrapToggle;
    private JToggleButton invisiblesToggle;
    private JToggleButton hexToggle;
    private JToggleButton previewToggle;
    private JToggleButton darkModeToggle;
    private boolean previewVisible;
    private boolean wordWrap;
    private boolean invisibles;
    private int lastPreviewWidth = -1;
    private int untitledCount;
    private boolean openInProgress;
    private boolean checkingExternalChanges;
    private FindDialog findDialog;
    private ReplaceDialog replaceDialog;
    private HexFindDialog hexFindDialog;
    private ByteInspector inspector;
    private final PluginRegistry pluginRegistry = new PluginRegistry(PluginRegistry.defaultDir());
    private ManagePluginsDialog pluginsDialog;
    private boolean pluginRunning;
    private PluginJob pluginJob;
    private javax.swing.Timer pluginTimer;
    private JDialog pluginRunningDialog;

    /** The paper, orientation and margins chosen in Page Setup, shared by all windows. */
    private static java.awt.print.PageFormat pageFormat;

    public OcelotWindow() {
        preferences = Preferences.load();
        previewVisible = preferences.isPreviewVisible();

        statusBar = new EditorStatusBar(new EditorStatusBar.Listener() {
            @Override public void syntaxChosen(String style) { setSyntaxOfSelected(style); }
            @Override public void encodingChosen(TextEncoding encoding) { setEncodingOfSelected(encoding); }
            @Override public void lineEndingChosen(String lineEnding) { setLineEndingOfSelected(lineEnding); }
            @Override public void hexEncodingChosen(HexTextEncoding encoding) { setHexEncodingOfSelected(encoding); }
            @Override public void insertModeToggled() { toggleInsertModeOfSelected(); }
        });
        previewPanel = new PreviewPanel((name, wrong) -> askPassword(name, wrong));
        previewTimer = new javax.swing.Timer(400, e -> updatePreview());
        previewTimer.setRepeats(false);
        countsTimer = new javax.swing.Timer(150, e -> updateCounts());
        countsTimer.setRepeats(false);

        frame = new JFrame("OcelotEdit");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                // The window has a size now, so the dividers can be placed
                SwingUtilities.invokeLater(OcelotWindow.this::layoutPanes);
            }

            @Override
            public void windowActivated(WindowEvent e) {
                SwingUtilities.invokeLater(OcelotWindow.this::checkForExternalChanges);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                closeWindow();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                previewTimer.stop();
                previewPanel.dispose();
                if (pluginJob != null) pluginJob.cancel();
                if (pluginTimer != null) pluginTimer.stop();
                if (pluginRunningDialog != null) pluginRunningDialog.dispose();
                if (pluginsDialog != null) pluginsDialog.dispose();
                for (OpenFile f : openFiles()) disposeContent(f);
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
        showSelected();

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
            // Some platforms report the window closed a moment after dispose() returns; it is gone now
            openInstances.remove(this);
        }
    }

    /** Asks about unsaved files, one at a time. Returns false if the user cancels. */
    boolean confirmClose() {
        for (OpenFile f : openFiles()) {
            if (f.isDirty() && !askAboutUnsaved(f)) return false;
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

    /** Remembers the window's size and dividers without touching any other setting. */
    private void saveWindowState() {
        Preferences p = Preferences.load();
        p.setWindowWidth(frame.getWidth());
        p.setWindowHeight(frame.getHeight());
        p.setFileListDivider(leftSplit.getDividerLocation());
        p.setPreviewWidth(previewVisible ? previewWidth() : Math.max(lastPreviewWidth, 100));
        p.setPreviewVisible(previewVisible);
        p.save();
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

    /** The hex editor state of the selected file, or null. */
    HexDocument selectedHex() {
        OpenFile f = selectedFile();
        return f == null ? null : f.hex();
    }

    /** The text editor state of the selected file, or null. */
    TextDocument selectedDocument() {
        OpenFile f = selectedFile();
        return f == null ? null : f.document();
    }

    /**
     * Opens a file: selects it if it is already in this window, brings the other window forward
     * if it is open there, and otherwise adds it to the list. Returns false if it cannot be read.
     */
    boolean openFile(File file) {
        OpenFile entry = new OpenFile(file);
        if (!entry.canonical().isFile() || !entry.canonical().canRead()) {
            prompts.error(frame, "Open", "Cannot open " + file.getName()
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
        FileKind kind = FileKind.detect(entry.file());
        entry.setKind(kind);
        try {
            if (kind.isText() && entry.canonical().length() <= TextDocument.MAX_BYTES) {
                FileText.Decoded d = FileText.read(entry.canonical().toPath());
                TextDocument doc = newDocument(entry);
                doc.setSyntax(Syntaxes.styleFor(entry.name(), firstLine(d.text())));
                doc.load(d.text(), d.encoding(), d.lineEnding(), entry.file().lastModified());
            } else {
                // Binary files, images and text too large for the text editor are shown as bytes
                HexDocument hex = HexDocument.open(entry.file(), preferences, preferences.isDarkMode(), hexListener(entry));
                attachHex(entry, hex);
            }
        } catch (IOException | RuntimeException e) {
            prompts.error(frame, "Open", "Error reading " + file.getName() + ": " + e.getMessage());
            return false;
        }
        files.addElement(entry);
        fileList.setSelectedIndex(files.size() - 1);
        fileList.ensureIndexIsVisible(files.size() - 1);
        Preferences.addRecentFile(entry.file());
        return true;
    }

    /** Starts a new, empty document that has no file yet. */
    OpenFile newFile() {
        untitledCount++;
        OpenFile entry = OpenFile.untitled(untitledCount == 1 ? "Untitled" : "Untitled " + untitledCount);
        TextDocument doc = newDocument(entry);
        doc.load("", TextEncoding.UTF_8, FileText.systemLineEnding(), 0);
        files.addElement(entry);
        fileList.setSelectedIndex(files.size() - 1);
        return entry;
    }

    private static String firstLine(String text) {
        int end = text.indexOf('\n');
        return end < 0 ? text : text.substring(0, end);
    }

    /** Creates the editor for an entry and wires it to the window. */
    private TextDocument newDocument(OpenFile entry) {
        TextDocument doc = new TextDocument(preferences, preferences.isDarkMode(), () -> edited(entry));
        doc.setWordWrap(wordWrap);
        doc.setInvisiblesVisible(invisibles);
        doc.textArea().addCaretListener(e -> {
            if (entry == selectedFile()) {
                updatePosition();
                countsTimer.restart();
            }
        });
        acceptFileDrops(doc.textArea());
        lsp.attach(entry);
        String card = "doc" + System.identityHashCode(entry);
        editorHost.add(doc.component(), card);
        cards.put(entry, card);
        entry.setDocument(doc);
        return doc;
    }

    /** Wires a hex document's events to the window. */
    private HexView.Listener hexListener(OpenFile entry) {
        return new HexView.Listener() {
            @Override
            public void stateChanged() {
                if (entry == selectedFile()) updateStatusBar();
            }

            @Override
            public void edited() {
                hexEdited(entry);
            }
        };
    }

    private void attachHex(OpenFile entry, HexDocument hex) {
        String card = "hex" + System.identityHashCode(entry);
        editorHost.add(hex.component(), card);
        cards.put(entry, card);
        entry.setHex(hex);
    }

    private void hexEdited(OpenFile entry) {
        HexDocument hex = entry.hex();
        if (hex == null) return;
        // Undoing back to the saved bytes makes the file clean again
        if (hex.isDirty() != entry.isDirty()) {
            entry.setDirty(hex.isDirty());
            fileList.repaint();
        }
        if (entry == selectedFile()) updateStatusBar();
        previewInvalidated(entry);
    }

    /** Takes the editor of a file out of the window and lets go of its file. */
    private void disposeContent(OpenFile f) {
        cards.remove(f);
        previewVersions.remove(f);
        lsp.detach(f);
        if (f.document() != null) {
            editorHost.remove(f.document().component());
            f.setDocument(null);
        }
        if (f.hex() != null) {
            editorHost.remove(f.hex().component());
            f.hex().close();
            f.setHex(null);
        }
    }

    private void edited(OpenFile entry) {
        if (!entry.isDirty()) {
            entry.setDirty(true);
            fileList.repaint();
        }
        if (entry == selectedFile()) countsTimer.restart();
        previewInvalidated(entry);
    }

    private int indexOf(File canonical) {
        for (int i = 0; i < files.size(); i++) {
            File c = files.get(i).canonical();
            if (c != null && c.equals(canonical)) return i;
        }
        return -1;
    }

    /**
     * Closes a file, asking first what to do with unsaved changes. Returns false if the user
     * cancelled or the changes could not be saved.
     */
    boolean closeFile(OpenFile f) {
        if (f == null) return false;
        if (f.isDirty() && !askAboutUnsaved(f)) return false;
        int index = files.indexOf(f);
        files.removeElement(f);
        disposeContent(f);
        if (!files.isEmpty()) fileList.setSelectedIndex(Math.min(index, files.size() - 1));
        showSelected();
        return true;
    }

    private boolean askAboutUnsaved(OpenFile f) {
        fileList.setSelectedValue(f, true);
        switch (prompts.confirmSave(frame, f.name())) {
            case SAVE:
                return saveFile(f);
            case DISCARD:
                return true;
            default:
                return false;
        }
    }

    private void closeOthers(OpenFile keep) {
        for (OpenFile f : openFiles()) {
            if (f != keep && !closeFile(f)) return;
        }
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

    /**
     * Lets files be dropped on a text area, which would otherwise refuse them (its own handler only takes text).
     * Dragged text still goes to the text area's original drop target.
     */
    private void acceptFileDrops(JComponent component) {
        java.awt.dnd.DropTarget original = component.getDropTarget();
        java.awt.dnd.DropTargetListener listener = new java.awt.dnd.DropTargetListener() {
            private boolean files(java.awt.datatransfer.DataFlavor[] flavors) {
                for (DataFlavor f : flavors) if (DataFlavor.javaFileListFlavor.equals(f)) return true;
                return false;
            }

            @Override public void dragEnter(java.awt.dnd.DropTargetDragEvent e) {
                if (files(e.getCurrentDataFlavors())) e.acceptDrag(java.awt.dnd.DnDConstants.ACTION_COPY);
                else if (original != null) original.dragEnter(e);
            }

            @Override public void dragOver(java.awt.dnd.DropTargetDragEvent e) {
                if (files(e.getCurrentDataFlavors())) e.acceptDrag(java.awt.dnd.DnDConstants.ACTION_COPY);
                else if (original != null) original.dragOver(e);
            }

            @Override public void dropActionChanged(java.awt.dnd.DropTargetDragEvent e) {
                if (files(e.getCurrentDataFlavors())) e.acceptDrag(java.awt.dnd.DnDConstants.ACTION_COPY);
                else if (original != null) original.dropActionChanged(e);
            }

            @Override public void dragExit(java.awt.dnd.DropTargetEvent e) {
                if (original != null) original.dragExit(e);
            }

            @Override
            @SuppressWarnings("unchecked")
            public void drop(java.awt.dnd.DropTargetDropEvent e) {
                if (!files(e.getCurrentDataFlavors())) {
                    if (original != null) original.drop(e);
                    else e.rejectDrop();
                    return;
                }
                e.acceptDrop(java.awt.dnd.DnDConstants.ACTION_COPY);
                try {
                    List<File> dropped = (List<File>) e.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    for (File f : dropped) openFile(f);
                    e.dropComplete(true);
                } catch (Exception ex) {
                    e.dropComplete(false);
                }
            }
        };
        component.setDropTarget(new java.awt.dnd.DropTarget(component, java.awt.dnd.DnDConstants.ACTION_COPY_OR_MOVE, listener));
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
    // Saving and reloading
    // =========================================================================

    /** Saves the file, asking for a name if it has none. Returns false if nothing was saved. */
    boolean saveFile(OpenFile f) {
        if (f == null || (f.document() == null && f.hex() == null)) return false;
        if (f.isUntitled()) return saveFileAs(f);
        return f.hex() != null ? writeHex(f, f.file()) : write(f, f.file());
    }

    /** Asks for a name and saves the file there. Returns false if cancelled or not saved. */
    boolean saveFileAs(OpenFile f) {
        if (f == null || (f.document() == null && f.hex() == null)) return false;
        File dir = f.isUntitled() ? null : f.file().getParentFile();
        File target = prompts.chooseSaveFile(frame, f.name(), dir);
        if (target == null) return false;
        return saveTo(f, target);
    }

    /** Saves the file at {@code target}, which becomes the file's name. */
    boolean saveTo(OpenFile f, File target) {
        OpenFile probe = new OpenFile(target);
        for (OcelotWindow w : openInstances) {
            int index = w.indexOf(probe.canonical());
            if (index >= 0 && w.files.get(index) != f) {
                prompts.error(frame, "Save As", target.getName() + " is already open in another document. Close it first.");
                return false;
            }
        }
        return f.hex() != null ? writeHex(f, target) : write(f, target);
    }

    /** Saves a file from the hex editor: the bytes go to a temporary file that then replaces the target. */
    private boolean writeHex(OpenFile f, File target) {
        HexDocument hex = f.hex();
        File written;
        try {
            written = HexSaver.save(hex.table(), target);
        } catch (IOException | RuntimeException ex) {
            prompts.error(frame, "Save", "Error saving file: " + ex.getMessage());
            return false;
        }
        if (f.isUntitled() || !target.getAbsoluteFile().equals(f.file())) {
            f.setFile(target);
            Preferences.addRecentFile(f.file());
        }
        hex.saved(written.lastModified());
        f.setDirty(false);
        fileList.repaint();
        showSelectedChrome();
        return true;
    }

    private boolean write(OpenFile f, File target) {
        TextDocument doc = f.document();
        lsp.beforeSave(f);
        String text = doc.text();
        if (!FileText.canEncode(text, doc.encoding().charset()) && !prompts.confirmLossy(frame, doc.encoding().label())) {
            return false;
        }
        try {
            Files.write(target.toPath(), FileText.encode(text, doc.encoding(), doc.lineEnding()));
        } catch (IOException | RuntimeException ex) {
            // Report any failure: an uncaught exception here would leave the file silently unsaved
            prompts.error(frame, "Save", "Error saving file: " + ex.getMessage());
            return false;
        }
        boolean newName = f.isUntitled() || !target.getAbsoluteFile().equals(f.file());
        if (newName) {
            f.setFile(target);
            // A new name can mean a new kind of file, so a document still in plain text gets its mode now
            if (org.fife.ui.rsyntaxtextarea.SyntaxConstants.SYNTAX_STYLE_NONE.equals(doc.syntax())) {
                doc.setSyntax(Syntaxes.styleFor(f.name(), firstLine(text)));
            }
            Preferences.addRecentFile(f.file());
        }
        doc.setLastModifiedOnDisk(target.lastModified());
        f.setDirty(false);
        lsp.afterSave(f, newName);
        fileList.repaint();
        showSelectedChrome();
        return true;
    }

    /** File > Revert to Saved: reads the file again, after asking if there are unsaved changes. */
    void revertFile(OpenFile f) {
        if (f == null || (f.document() == null && f.hex() == null) || f.isUntitled()) return;
        if (f.isDirty() && !prompts.confirmRevert(frame, f.name())) return;
        if (f.hex() != null) readHexFromDisk(f);
        else readFromDisk(f, null);
    }

    private boolean readHexFromDisk(OpenFile f) {
        try {
            f.hex().reload(f.file());
            f.setDirty(false);
            previewInvalidated(f);
            fileList.repaint();
            showSelectedChrome();
            return true;
        } catch (IOException ex) {
            prompts.error(frame, "Reload", "Error reading file: " + ex.getMessage());
            return false;
        }
    }

    /** Re-reads the file interpreting its bytes in the given encoding, for a file that was detected wrongly. */
    void reopenWithEncoding(OpenFile f, TextEncoding encoding) {
        if (f != null && f.hex() != null) {
            prompts.info(frame, "Reopen with Encoding", "Show the file as text first. The text column of the hex editor has its own character set in the status bar.");
            return;
        }
        if (f == null || f.document() == null || f.isUntitled()) return;
        if (f.isDirty() && !prompts.confirmRevert(frame, f.name())) return;
        readFromDisk(f, encoding);
    }

    private boolean readFromDisk(OpenFile f, TextEncoding forced) {
        try {
            FileText.Decoded d = FileText.decode(Files.readAllBytes(f.file().toPath()), forced);
            f.document().load(d.text(), d.encoding(), d.lineEnding(), f.file().lastModified());
            f.setDirty(false);
            previewInvalidated(f);
            fileList.repaint();
            showSelectedChrome();
            return true;
        } catch (IOException ex) {
            prompts.error(frame, "Reload", "Error reading file: " + ex.getMessage());
            return false;
        }
    }

    /**
     * Looks for open files whose modification time on disk differs from the last time this window
     * read or wrote them, and asks whether to reload each one. Called when the window is activated.
     */
    void checkForExternalChanges() {
        if (checkingExternalChanges) return; // the dialogs re-activate the window
        checkingExternalChanges = true;
        try {
            for (OpenFile f : openFiles()) {
                TextDocument doc = f.document();
                HexDocument hex = f.hex();
                if ((doc == null && hex == null) || f.isUntitled() || !f.file().isFile()) continue;
                long onDisk = f.file().lastModified();
                if (onDisk == (doc != null ? doc.lastModifiedOnDisk() : hex.lastModifiedOnDisk())) continue;
                // Ask once per change, even if the user declines
                if (doc != null) doc.setLastModifiedOnDisk(onDisk);
                else hex.setLastModifiedOnDisk(onDisk);
                if (prompts.confirmReload(frame, f.name(), f.isDirty())) {
                    if (hex != null) readHexFromDisk(f);
                    else readFromDisk(f, null);
                }
            }
        } finally {
            checkingExternalChanges = false;
        }
    }

    // =========================================================================
    // Selection, status bar
    // =========================================================================

    private void showSelected() {
        OpenFile f = selectedFile();
        if (f == null) {
            cardLayout.show(editorHost, INFO_CARD);
            infoPanel.showNothing();
        } else if (f.document() != null) {
            cardLayout.show(editorHost, cards.get(f));
            RSyntaxTextArea area = f.document().textArea();
            SwingUtilities.invokeLater(area::requestFocusInWindow);
            if (findDialog != null) findDialog.setTextArea(area);
            if (replaceDialog != null) replaceDialog.setTextArea(area);
        } else if (f.hex() != null) {
            cardLayout.show(editorHost, cards.get(f));
            HexView view = f.hex().view();
            SwingUtilities.invokeLater(() -> view.focusTarget().requestFocusInWindow());
            if (hexFindDialog != null) hexFindDialog.setView(view);
        } else {
            cardLayout.show(editorHost, INFO_CARD);
            infoPanel.showNothing();
        }
        showSelectedChrome();
        if (f != null && f.kind().hasPreview() && !previewVisible && !previewHiddenBy.contains(f)) {
            setPreviewVisible(true); // shows the preview itself
        } else {
            updatePreview();
        }
    }

    /** Title, path and status bar for the selected file. */
    private void showSelectedChrome() {
        OpenFile f = selectedFile();
        filePathLabel.setText(f == null ? " " : f.isUntitled() ? "(not saved yet)" : f.file().getAbsolutePath());
        frame.setTitle(f == null ? "OcelotEdit" : "OcelotEdit - " + f.name());
        hexToggle.setSelected(f != null && f.hex() != null);
        hexToggle.setEnabled(f != null && f.kind().isText());
        lookOfToggle(hexToggle);
        updateStatusBar();
    }

    private void updateStatusBar() {
        HexDocument hex = selectedHex();
        if (hex != null) {
            OpenFile f = selectedFile();
            HexView v = hex.view();
            statusBar.setHexMode(true);
            statusBar.enableChoices();
            statusBar.setHexOffset(v.caret());
            statusBar.setHexEncoding(v.textEncoding());
            statusBar.setInsertMode(v.isInsertMode());
            statusBar.setHexCounts(v.selectionEnd() - v.selectionStart(), hex.table().length());
            statusBar.setSaved(f.isUntitled() || !f.file().exists() ? null : hex.lastModifiedOnDisk());
            updateInspector();
            return;
        }
        statusBar.setHexMode(false);
        updateInspector();
        TextDocument doc = selectedDocument();
        if (doc == null) {
            statusBar.clear();
            statusBar.setLsp("");
            return;
        }
        OpenFile f = selectedFile();
        statusBar.enableChoices();
        statusBar.setSyntax(doc.syntax());
        statusBar.setEncoding(doc.encoding());
        statusBar.setLineEnding(doc.lineEnding());
        statusBar.setSaved(f.isUntitled() || !f.file().exists() ? null : doc.lastModifiedOnDisk());
        statusBar.setLsp(lsp.statusText(f));
        updatePosition();
        updateCounts();
    }

    private void updatePosition() {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        int[] lc = doc.lineAndColumn();
        statusBar.setPosition(lc[0], lc[1]);
    }

    /** Counts the selection if there is one, otherwise the whole document. */
    private void updateCounts() {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        String selected = doc.textArea().getSelectedText();
        boolean selection = selected != null && !selected.isEmpty();
        String text = selection ? selected : doc.text();
        statusBar.setCounts(selection, text.length(), TextTools.words(text),
                selection ? TextTools.lines(text) : doc.textArea().getLineCount());
    }

    void setSyntaxOfSelected(String style) {
        TextDocument doc = selectedDocument();
        if (doc == null || style.equals(doc.syntax())) return;
        doc.setSyntax(style);
        lsp.reattach(selectedFile());
        updateStatusBar();
    }

    /** The encoding is used when the file is saved, so changing it counts as an unsaved change. */
    void setEncodingOfSelected(TextEncoding encoding) {
        TextDocument doc = selectedDocument();
        if (doc == null || encoding.equals(doc.encoding())) return;
        doc.setEncoding(encoding);
        markEdited();
    }

    void setLineEndingOfSelected(String lineEnding) {
        TextDocument doc = selectedDocument();
        if (doc == null || lineEnding.equals(doc.lineEnding())) return;
        doc.setLineEnding(lineEnding);
        markEdited();
    }

    void setHexEncodingOfSelected(HexTextEncoding encoding) {
        HexDocument hex = selectedHex();
        if (hex == null) return;
        hex.view().setTextEncoding(encoding);
        updateStatusBar();
    }

    void toggleInsertModeOfSelected() {
        HexDocument hex = selectedHex();
        if (hex == null) return;
        hex.view().setInsertMode(!hex.view().isInsertMode());
        updateStatusBar();
    }

    private void markEdited() {
        OpenFile f = selectedFile();
        if (f != null) {
            f.setDirty(true);
            fileList.repaint();
        }
        updateStatusBar();
    }

    // =========================================================================
    // Text and hex
    // =========================================================================

    /** Switches a text file to the hex editor. The file's undo history is lost; unsaved text is kept as unsaved bytes. */
    void showAsHex(OpenFile f) {
        if (f == null || f.hex() != null || f.document() == null) return;
        TextDocument text = f.document();
        String content = text.text();
        TextEncoding enc = text.encoding();
        String eol = text.lineEnding();
        int caretChars = text.textArea().getCaretPosition();
        HexTextEncoding column = HexTextEncoding.forCharset(enc.charset());
        HexDocument hex;
        try {
            if (!f.isDirty() && !f.isUntitled() && f.file().isFile()) {
                // Unchanged: show the file itself, byte for byte
                hex = HexDocument.open(f.file(), preferences, preferences.isDarkMode(), hexListener(f));
                hex.setLastModifiedOnDisk(text.lastModifiedOnDisk());
            } else {
                hex = HexDocument.fromBytes(FileText.encode(content, enc, eol), column, preferences, preferences.isDarkMode(), hexListener(f));
                hex.setForcedDirty(f.isDirty());
                hex.setLastModifiedOnDisk(text.lastModifiedOnDisk());
            }
        } catch (IOException | RuntimeException e) {
            prompts.error(frame, "Show as Hex", "Cannot show the file as bytes: " + e.getMessage());
            return;
        }
        hex.view().setTextEncoding(column);
        hex.rememberTextOrigin(enc, eol, text.syntax());
        disposeContent(f);
        attachHex(f, hex);
        // Put the caret on the byte of the character it was on
        long byteOffset = FileText.encode(content.substring(0, Math.min(caretChars, content.length())), enc, eol).length;
        hex.view().goTo(Math.min(byteOffset, hex.table().length()));
        showSelected();
    }

    /** Switches a text file back from the hex editor, asking first if its bytes would change in the text editor. */
    void showAsText(OpenFile f) {
        if (f == null || f.hex() == null || !f.kind().isText()) return;
        HexDocument hex = f.hex();
        if (hex.table().length() > TextDocument.MAX_BYTES) {
            prompts.info(frame, "Show as Text", "This file is larger than " + Sizes.format(TextDocument.MAX_BYTES)
                    + ", the most the text editor opens.");
            return;
        }
        byte[] bytes = hex.bytes();
        FileText.Decoded d = FileText.decode(bytes, hex.textEncoding());
        boolean exact = java.util.Arrays.equals(FileText.encode(d.text(), d.encoding(), d.lineEnding()), bytes);
        if (!exact && !prompts.confirmLossyDecode(frame, d.encoding().label())) return;
        long caretByte = hex.view().caret();
        String syntax = hex.textSyntax() != null ? hex.textSyntax() : Syntaxes.styleFor(f.name(), firstLine(d.text()));
        long modified = hex.lastModifiedOnDisk();
        boolean dirty = f.isDirty();
        disposeContent(f);
        TextDocument doc = newDocument(f);
        doc.setSyntax(syntax);
        doc.load(d.text(), d.encoding(), d.lineEnding(), modified);
        f.setDirty(dirty);
        // Put the caret on the character of the byte it was on
        int markLength = d.encoding().bomBytes().length;
        int prefix = (int) Math.max(0, Math.min(caretByte, bytes.length) - markLength);
        doc.textArea().setCaretPosition(Math.min(new String(bytes, markLength, prefix, d.encoding().charset())
                .replace("\r\n", "\n").replace('\r', '\n').length(), d.text().length()));
        fileList.repaint();
        showSelected();
    }

    // =========================================================================
    // Editing commands
    // =========================================================================

    /** Moves the caret to a line of the selected document. Returns false if there is none. */
    boolean goToLine(int line) {
        TextDocument doc = selectedDocument();
        if (doc == null) return false;
        doc.goToLine(line);
        return true;
    }

    private void promptGoToLine() {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        String answer = prompts.askLine(frame, doc.textArea().getLineCount());
        if (answer == null) return;
        try {
            doc.goToLine(Integer.parseInt(answer.strip()));
        } catch (NumberFormatException e) {
            Toolkit.getDefaultToolkit().beep();
        }
    }

    private void editUndo() {
        if (selectedHex() != null) selectedHex().view().undo();
        else if (selectedDocument() != null) selectedDocument().textArea().undoLastAction();
    }

    private void editRedo() {
        if (selectedHex() != null) selectedHex().view().redo();
        else if (selectedDocument() != null) selectedDocument().textArea().redoLastAction();
    }

    private void editCut() {
        if (selectedHex() != null) selectedHex().view().cut();
        else if (selectedDocument() != null) selectedDocument().textArea().cut();
    }

    private void editCopy() {
        if (selectedHex() != null) selectedHex().view().copy();
        else if (selectedDocument() != null) selectedDocument().textArea().copy();
    }

    private void editPaste() {
        if (selectedHex() != null) selectedHex().view().paste();
        else if (selectedDocument() != null) selectedDocument().textArea().paste();
    }

    private void editSelectAll() {
        if (selectedHex() != null) selectedHex().view().selectAll();
        else if (selectedDocument() != null) selectedDocument().textArea().selectAll();
    }

    /** Moves the caret to a byte offset of the selected file in the hex editor. Returns false if it is not in hex mode. */
    boolean goToOffset(long offset) {
        HexDocument hex = selectedHex();
        if (hex == null) return false;
        hex.view().goTo(offset);
        return true;
    }

    private void promptGoToOffset() {
        HexDocument hex = selectedHex();
        if (hex == null) return;
        String answer = prompts.askOffset(frame, hex.table().length());
        if (answer == null) return;
        Long target = HexOffsets.parse(answer, hex.view().caret(), hex.table().length());
        if (target == null) Toolkit.getDefaultToolkit().beep();
        else hex.view().goTo(target);
    }

    private void convertTabs(boolean toSpaces) {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        String text = doc.text();
        String converted = toSpaces ? TextTools.tabsToSpaces(text, preferences.getTabSize())
                : TextTools.leadingSpacesToTabs(text, preferences.getTabSize());
        if (converted.equals(text)) return;
        RSyntaxTextArea area = doc.textArea();
        int caret = area.getCaretPosition();
        area.beginAtomicEdit();
        try {
            area.replaceRange(converted, 0, text.length());
        } finally {
            area.endAtomicEdit();
        }
        area.setCaretPosition(Math.min(caret, converted.length()));
    }

    /** Edit > Check JSON or XML: says whether the document is well formed, and goes to the first error if not. */
    void validateDocument() {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        DocumentTools.Kind kind = DocumentTools.kindOf(doc.syntax());
        if (kind == null) return;
        try {
            DocumentTools.validate(kind, doc.text(), DocumentTools.allowsComments(doc.syntax()));
            prompts.info(frame, "Check " + kind.label, "This is well-formed " + kind.label + ".");
        } catch (DocumentTools.Problem p) {
            showProblem(doc, kind, p);
        }
    }

    /** Edit > Format JSON or XML: lays the document out with one indent per level, as one undoable change. */
    void formatDocument() {
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        DocumentTools.Kind kind = DocumentTools.kindOf(doc.syntax());
        if (kind == null) return;
        if (DocumentTools.allowsComments(doc.syntax())) {
            prompts.info(frame, "Format " + kind.label, "Formatting would remove the comments in this file, so it is not done. Check it instead.");
            return;
        }
        String text = doc.text();
        String indent = preferences.isUseTabs() ? "\t" : " ".repeat(preferences.getTabSize());
        String formatted;
        try {
            formatted = DocumentTools.format(kind, text, indent);
        } catch (DocumentTools.Problem p) {
            showProblem(doc, kind, p);
            return;
        }
        if (formatted.equals(text)) return;
        RSyntaxTextArea area = doc.textArea();
        int line = 0;
        try {
            line = area.getLineOfOffset(area.getCaretPosition());
        } catch (javax.swing.text.BadLocationException e) {
            // keep the top
        }
        area.beginAtomicEdit();
        try {
            area.replaceRange(formatted, 0, text.length());
        } finally {
            area.endAtomicEdit();
        }
        try {
            area.setCaretPosition(area.getLineStartOffset(Math.min(line, area.getLineCount() - 1)));
        } catch (javax.swing.text.BadLocationException e) {
            area.setCaretPosition(0);
        }
    }

    private void showProblem(TextDocument doc, DocumentTools.Kind kind, DocumentTools.Problem p) {
        if (p.line > 0) {
            RSyntaxTextArea area = doc.textArea();
            try {
                int line = Math.min(p.line, area.getLineCount()) - 1;
                int start = area.getLineStartOffset(line);
                int end = area.getLineEndOffset(line);
                area.setCaretPosition(Math.min(start + Math.max(0, p.column - 1), Math.max(start, end - 1)));
            } catch (javax.swing.text.BadLocationException e) {
                // the message still says where
            }
        }
        prompts.error(frame, "Check " + kind.label, (p.line > 0 ? "Line " + p.line + (p.column > 0 ? ", column " + p.column : "") + ": " : "")
                + p.getMessage());
    }

    // =========================================================================
    // Plugins
    // =========================================================================

    /** Fills the Plugins menu: Manage Plugins at the top, then each plugin's own menu. Done each time the menu opens. */
    private void populatePluginsMenu(JMenu menu) {
        menu.removeAll();
        menu.add(item("Manage Plugins...", null, e -> showManagePlugins()));
        menu.addSeparator();
        boolean any = false;
        boolean canRun = selectedDocument() != null && !pluginRunning;
        for (PluginRegistry.Plugin p : pluginRegistry.refresh()) {
            if (!p.isUsable()) continue;
            addPluginEntry(menu, p, p.manifest().menu(), canRun);
            any = true;
        }
        if (!any) {
            JMenuItem none = new JMenuItem("No plugins installed");
            none.setEnabled(false);
            menu.add(none);
        }
    }

    private void addPluginEntry(JMenu menu, PluginRegistry.Plugin plugin, PluginManifest.Entry entry, boolean canRun) {
        if (entry.separator()) {
            menu.addSeparator();
        } else if (entry.isSubmenu()) {
            JMenu sub = new JMenu(entry.label());
            for (PluginManifest.Entry child : entry.items()) addPluginEntry(sub, plugin, child, canRun);
            menu.add(sub);
        } else {
            JMenuItem item = item(entry.label(), null, e -> runPlugin(plugin, entry));
            item.setEnabled(canRun);
            menu.add(item);
        }
    }

    void showManagePlugins() {
        if (pluginsDialog == null || !pluginsDialog.isDisplayable()) {
            pluginsDialog = new ManagePluginsDialog(frame, pluginRegistry, () -> { }, () -> preferences.getPluginsRepoUrl());
        } else {
            pluginsDialog.reload();
        }
        pluginsDialog.setVisible(true);
        pluginsDialog.toFront();
    }

    ManagePluginsDialog pluginsDialog() { return pluginsDialog; }

    PluginRegistry pluginRegistry() { return pluginRegistry; }

    private static String lineEndingName(String lineEnding) {
        return "\r\n".equals(lineEnding) ? "CRLF" : "\r".equals(lineEnding) ? "CR" : "LF";
    }

    /**
     * Runs a plugin command on the selected text, or on the whole document if nothing is selected, and puts
     * the text it returns in the place of what it was given, as one change that Undo takes back.
     */
    void runPlugin(PluginRegistry.Plugin plugin, PluginManifest.Entry entry) {
        TextDocument doc = selectedDocument();
        if (doc == null || pluginRunning || !entry.isCommand()) return;
        RSyntaxTextArea area = doc.textArea();
        String full;
        PluginEdit edit;
        try {
            full = area.getText();
            // What the command is given depends on its mode: the selection or the whole document, the selection or
            // nothing, whole lines, or the selection or the caret's line. Its result replaces that same part.
            edit = PluginEdit.plan(entry.mode(), full, area.getSelectionStart(), area.getSelectionEnd(), area.getCaretPosition());
        } catch (OutOfMemoryError e) {
            prompts.error(frame, plugin.manifest().name(), ScriptRunner.OUT_OF_MEMORY);
            return;
        }
        String input = edit.input();
        PluginManifest manifest = plugin.manifest();

        Map<String, Object> options = new java.util.LinkedHashMap<>();
        if (entry.dialog() != null) {
            FormSpec form;
            try {
                form = FormSpec.parse(plugin.pkg().readText(entry.dialog()));
            } catch (PluginException e) {
                prompts.error(frame, manifest.name(), entry.dialog() + ": " + e.getMessage());
                return;
            }
            Map<String, Object> answers = prompts.askForm(frame, manifest.name(), form);
            restoreFocusAfterDialog(area);
            if (answers == null) return; // cancelled
            options.putAll(answers);
        }
        OpenFile file = selectedFile();
        Map<String, Object> context = new java.util.LinkedHashMap<>();
        context.put("selection", edit.selected());
        context.put("fileName", file == null ? "" : file.name());
        context.put("syntax", doc.syntax());
        context.put("lineEnding", lineEndingName(doc.lineEnding()));
        context.put("mode", entry.mode());
        context.put("now", (double) System.currentTimeMillis());

        pluginRunning = true;
        String function = entry.function();
        long timeoutMs = preferences.getPluginTimeoutSeconds() * 1000L;
        pluginJob = PluginJob.start(
                cancelled -> ScriptRunner.run(plugin.pkg(), manifest, function, input, options, context, cancelled, timeoutMs),
                outcome -> finishPlugin(manifest.name(), doc, area, full, edit, outcome));
        if (pluginRunning) {
            // A quick plugin finishes before anyone notices. A slow one gets a small window with Cancel.
            pluginTimer = new javax.swing.Timer(500, e -> showPluginRunning(manifest.name()));
            pluginTimer.setRepeats(false);
            pluginTimer.start();
        }
    }

    private void showPluginRunning(String name) {
        if (!pluginRunning) return;
        pluginRunningDialog = new JDialog(frame, name, false);
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> {
            if (pluginJob != null) pluginJob.cancel();
            cancel.setEnabled(false);
        });
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        panel.add(new JLabel("Running " + name + "..."), BorderLayout.CENTER);
        panel.add(cancel, BorderLayout.EAST);
        pluginRunningDialog.add(panel);
        pluginRunningDialog.pack();
        pluginRunningDialog.setLocationRelativeTo(frame);
        pluginRunningDialog.setVisible(true);
    }

    /**
     * After a dialog closes, the window system sometimes leaves the editor window unfocused (no selection,
     * menus grayed out until the user switches apps). Bring the window back to the front and refocus the editor.
     */
    private void restoreFocusAfterDialog(RSyntaxTextArea area) {
        SwingUtilities.invokeLater(() -> {
            if (!frame.isDisplayable()) return;
            frame.toFront();
            frame.requestFocus();
            area.requestFocusInWindow();
        });
    }

    private void finishPlugin(String name, TextDocument doc, RSyntaxTextArea area, String full, PluginEdit edit,
                              PluginJob.Outcome outcome) {
        pluginRunning = false;
        pluginJob = null;
        if (pluginTimer != null) pluginTimer.stop();
        if (pluginRunningDialog != null) {
            pluginRunningDialog.dispose();
            pluginRunningDialog = null;
        }
        restoreFocusAfterDialog(area);
        if (outcome.cancelled() || !frame.isDisplayable()) return;
        if (outcome.error() != null) {
            prompts.error(frame, name, outcome.error());
            return;
        }
        try {
            applyPluginResult(name, doc, area, full, edit, outcome.result());
        } catch (OutOfMemoryError e) {
            // Nothing was put in the document, or a part of the change was, and one Undo takes that back
            prompts.error(frame, name, ScriptRunner.OUT_OF_MEMORY.replace(" Your text was not changed.", "")
                    + " If the document looks wrong, use Undo.");
        }
    }

    /** Memory a change of this size needs: the result in the editor, the text it replaces and the result for Undo, and room to grow. */
    static boolean enoughMemoryFor(long resultChars, long replacedChars) {
        Runtime rt = Runtime.getRuntime();
        long free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory());
        long needed = 2 * (3 * resultChars + replacedChars);
        return needed < free;
    }

    private void applyPluginResult(String name, TextDocument doc, RSyntaxTextArea area, String full, PluginEdit edit, String result) {
        if (result == null) return;
        // The editor keeps line breaks as \n and writes the file's own line ending when it saves
        result = result.replace("\r\n", "\n").replace('\r', '\n');
        if (result.equals(edit.input())) return;
        if (doc.textArea() != area || !area.getText().equals(full)) {
            prompts.error(frame, name, "The document changed while the plugin was running, so its result was not used.");
            return;
        }
        if (!enoughMemoryFor(result.length(), edit.to() - edit.from())) {
            System.gc();
            if (!enoughMemoryFor(result.length(), edit.to() - edit.from())) {
                prompts.error(frame, name, ScriptRunner.OUT_OF_MEMORY);
                return;
            }
        }
        int line = 0;
        try {
            line = area.getLineOfOffset(area.getCaretPosition());
        } catch (javax.swing.text.BadLocationException e) {
            // keep the top
        }
        int from = edit.from();
        area.beginAtomicEdit();
        try {
            area.replaceRange(result, from, edit.to());
        } finally {
            area.endAtomicEdit();
        }
        boolean wholeDocument = PluginManifest.REPLACE.equals(edit.mode()) && !edit.selected();
        if (edit.selectsResult()) {
            area.select(from, from + result.length());
        } else if (!wholeDocument) {
            area.setCaretPosition(edit.caretAfter(result)); // after an insert, or in the same place of the line
        } else {
            try {
                area.setCaretPosition(area.getLineStartOffset(Math.min(line, area.getLineCount() - 1)));
            } catch (javax.swing.text.BadLocationException e) {
                area.setCaretPosition(0);
            }
        }
        area.requestFocusInWindow();
    }

    void showByteInspector() {
        if (selectedHex() == null) return;
        if (inspector == null) inspector = new ByteInspector(frame);
        inspector.setVisible(true);
        updateInspector();
    }

    ByteInspector byteInspector() { return inspector; }

    private void updateInspector() {
        if (inspector == null || !inspector.isVisible()) return;
        HexDocument hex = selectedHex();
        if (hex == null) {
            inspector.show(null, 0, 0);
            return;
        }
        long caret = hex.view().caret();
        long length = hex.table().length();
        byte[] bytes = new byte[(int) Math.max(0, Math.min(com.glowingcat.ocelotedit.hex.ByteValues.MAX_BYTES, length - caret))];
        int got = bytes.length == 0 ? 0 : hex.table().read(caret, bytes, 0, bytes.length);
        inspector.show(got == bytes.length ? bytes : java.util.Arrays.copyOf(bytes, Math.max(0, got)), caret, length);
    }

    private void showFindDialog() {
        HexDocument hex = selectedHex();
        if (hex != null) {
            if (hexFindDialog == null) hexFindDialog = new HexFindDialog(frame, hex.view());
            else hexFindDialog.setView(hex.view());
            hexFindDialog.setVisible(true);
            return;
        }
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        if (findDialog == null) findDialog = new FindDialog(frame, doc.textArea());
        else findDialog.setTextArea(doc.textArea());
        findDialog.setVisible(true);
    }

    private void showReplaceDialog() {
        if (selectedHex() != null) {
            prompts.info(frame, "Replace", "Replace works on text. Show the file as text, or type over the bytes in the hex editor.");
            return;
        }
        TextDocument doc = selectedDocument();
        if (doc == null) return;
        if (replaceDialog == null) replaceDialog = new ReplaceDialog(frame, doc.textArea());
        else replaceDialog.setTextArea(doc.textArea());
        replaceDialog.setVisible(true);
    }

    private void setWordWrap(boolean on) {
        wordWrap = on;
        for (OpenFile f : openFiles()) if (f.document() != null) f.document().setWordWrap(on);
        wordWrapToggle.setSelected(on);
        lookOfToggle(wordWrapToggle);
    }

    private void setInvisibles(boolean on) {
        invisibles = on;
        for (OpenFile f : openFiles()) if (f.document() != null) f.document().setInvisiblesVisible(on);
        invisiblesToggle.setSelected(on);
        lookOfToggle(invisiblesToggle);
    }

    boolean isWordWrap() { return wordWrap; }
    boolean isInvisiblesVisible() { return invisibles; }

    // =========================================================================
    // Printing
    // =========================================================================

    private void showPageSetup() {
        java.awt.print.PrinterJob job = java.awt.print.PrinterJob.getPrinterJob();
        java.awt.print.PageFormat current = pageFormat != null ? pageFormat : job.defaultPage();
        java.awt.print.PageFormat chosen = job.pageDialog(current);
        if (chosen != current) pageFormat = chosen; // the dialog returns the same object when cancelled
    }

    /** The system print dialog; each page has the file name at the top and the page number at the bottom. */
    private void printDocument() {
        OpenFile f = selectedFile();
        TextDocument doc = selectedDocument();
        if (f != null && f.hex() != null) {
            prompts.info(frame, "Print", "Printing works on text. Show the file as text first.");
            return;
        }
        if (f == null || doc == null) return;
        java.awt.print.PrinterJob job = java.awt.print.PrinterJob.getPrinterJob();
        job.setJobName(f.name());
        java.awt.print.Printable printable = doc.textArea().getPrintable(
                new java.text.MessageFormat(f.name().replace("'", "''").replace("{", "'{'")),
                new java.text.MessageFormat("Page {0}"));
        java.awt.print.PageFormat format = job.validatePage(pageFormat != null ? pageFormat : job.defaultPage());
        job.setPrintable(printable, format);
        if (!job.printDialog()) return;
        Thread printing = new Thread(() -> {
            try {
                job.print();
            } catch (java.awt.print.PrinterException ex) {
                SwingUtilities.invokeLater(() -> prompts.error(frame, "Print Error", "Print error: " + ex.getMessage()));
            }
        }, "OcelotEdit-print");
        printing.setDaemon(true);
        printing.start();
    }

    // =========================================================================
    // Menus
    // =========================================================================

    private void buildMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        int shift = InputEvent.SHIFT_DOWN_MASK;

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
        file.add(item("New", KeyStroke.getKeyStroke(KeyEvent.VK_N, mask), e -> newFile()));
        file.add(item("New Window", KeyStroke.getKeyStroke(KeyEvent.VK_N, mask | shift), e -> new OcelotWindow()));
        file.add(item("Open...", KeyStroke.getKeyStroke(KeyEvent.VK_O, mask), e -> openFileDialog()));
        JMenu recent = new JMenu("Open Recent");
        recent.addMenuListener(menuListener(() -> populateRecentMenu(recent)));
        populateRecentMenu(recent);
        file.add(recent);
        JMenu reopen = new JMenu("Reopen with Encoding");
        for (TextEncoding enc : TextEncoding.choices()) {
            reopen.add(item(enc.label(), null, e -> reopenWithEncoding(selectedFile(), enc)));
        }
        file.add(reopen);
        file.addSeparator();
        file.add(item("Close File", KeyStroke.getKeyStroke(KeyEvent.VK_W, mask), e -> closeFile(selectedFile())));
        file.add(item("Close Window", KeyStroke.getKeyStroke(KeyEvent.VK_W, mask | shift), e -> closeWindow()));
        file.addSeparator();
        file.add(item("Save", KeyStroke.getKeyStroke(KeyEvent.VK_S, mask), e -> saveFile(selectedFile())));
        file.add(item("Save As...", KeyStroke.getKeyStroke(KeyEvent.VK_S, mask | shift), e -> saveFileAs(selectedFile())));
        file.add(item("Revert to Saved", null, e -> revertFile(selectedFile())));
        file.addSeparator();
        file.add(item("Page Setup...", null, e -> showPageSetup()));
        file.add(item("Print...", KeyStroke.getKeyStroke(KeyEvent.VK_P, mask), e -> printDocument()));
        menuBar.add(file);

        JMenu edit = new JMenu("Edit");
        edit.add(item("Undo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, mask), e -> editUndo()));
        edit.add(item("Redo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, mask | shift), e -> editRedo()));
        edit.addSeparator();
        edit.add(item("Cut", KeyStroke.getKeyStroke(KeyEvent.VK_X, mask), e -> editCut()));
        edit.add(item("Copy", KeyStroke.getKeyStroke(KeyEvent.VK_C, mask), e -> editCopy()));
        edit.add(item("Paste", KeyStroke.getKeyStroke(KeyEvent.VK_V, mask), e -> editPaste()));
        edit.addSeparator();
        edit.add(item("Select All", KeyStroke.getKeyStroke(KeyEvent.VK_A, mask), e -> editSelectAll()));
        edit.addSeparator();
        edit.add(item("Convert Tabs to Spaces", null, e -> convertTabs(true)));
        edit.add(item("Convert Spaces to Tabs", null, e -> convertTabs(false)));
        edit.addSeparator();
        JMenuItem validate = item("Check JSON or XML", null, e -> validateDocument());
        JMenuItem format = item("Format JSON or XML", KeyStroke.getKeyStroke(KeyEvent.VK_F, mask | shift | InputEvent.ALT_DOWN_MASK),
                e -> formatDocument());
        edit.add(validate);
        edit.add(format);
        edit.addMenuListener(menuListener(() -> {
            TextDocument d = selectedDocument();
            boolean tools = d != null && DocumentTools.kindOf(d.syntax()) != null;
            validate.setEnabled(tools);
            format.setEnabled(tools);
        }));
        menuBar.add(edit);

        JMenu search = new JMenu("Search");
        search.add(item("Find...", KeyStroke.getKeyStroke(KeyEvent.VK_F, mask), e -> showFindDialog()));
        search.add(item("Replace...", KeyStroke.getKeyStroke(KeyEvent.VK_R, mask), e -> showReplaceDialog()));
        search.addSeparator();
        JMenuItem goToLine = item("Go to Line...", null, e -> promptGoToLine());
        JMenuItem goToOffset = item("Go to Offset...", null, e -> promptGoToOffset());
        search.add(goToLine);
        search.add(goToOffset);
        // One shortcut for both: it asks for a line in text and an offset in bytes
        KeyStroke goTo = KeyStroke.getKeyStroke(KeyEvent.VK_L, mask);
        search.addMenuListener(menuListener(() -> {
            boolean hex = selectedHex() != null;
            goToLine.setAccelerator(hex ? null : goTo);
            goToOffset.setAccelerator(hex ? goTo : null);
        }));
        goToLine.setAccelerator(goTo);
        menuBar.add(search);

        JMenu plugins = new JMenu("Plugins");
        plugins.addMenuListener(menuListener(() -> populatePluginsMenu(plugins)));
        populatePluginsMenu(plugins);
        menuBar.add(plugins);

        JMenu view = new JMenu("View");
        JMenuItem showHex = item("Show as Hex", KeyStroke.getKeyStroke(KeyEvent.VK_H, mask | shift), e -> showAsHex(selectedFile()));
        JMenuItem showText = item("Show as Text", null, e -> showAsText(selectedFile()));
        view.add(showHex);
        view.add(showText);
        JMenuItem inspect = item("Byte Inspector", KeyStroke.getKeyStroke(KeyEvent.VK_I, mask | shift), e -> showByteInspector());
        view.add(inspect);
        view.addMenuListener(menuListener(() -> {
            inspect.setEnabled(selectedHex() != null);
            OpenFile f = selectedFile();
            boolean textFile = f != null && f.kind().isText();
            showHex.setEnabled(textFile && f.hex() == null);
            showText.setEnabled(textFile && f.hex() != null);
        }));
        view.addSeparator();
        view.add(item("Word Wrap", null, e -> setWordWrap(!wordWrap)));
        view.add(item("Show Invisible Characters", null, e -> setInvisibles(!invisibles)));
        view.addSeparator();
        view.add(item("Show/Hide Preview", KeyStroke.getKeyStroke(KeyEvent.VK_P, mask | shift),
                e -> setPreviewVisible(!previewVisible)));
        view.add(item("Toggle Dark Mode", null, e -> toggleDarkMode()));
        menuBar.add(view);

        menuBar.add(com.glowingcat.ocelotedit.folding.FoldMenu.create(() -> {
            TextDocument d = selectedDocument();
            return d != null && selectedHex() == null ? d.textArea() : null;
        }));
        menuBar.add(lsp.createMenu(this::selectedFile));

        JMenu window = new JMenu("Window");
        window.addMenuListener(menuListener(() -> populateWindowMenu(window, mask)));
        menuBar.add(window);

        JMenu help = new JMenu("Help");
        help.add(urlItem("Online Documentation", "https://glowingcat.com/UserGuides/OcelotEdit/"));
        help.addSeparator();
        help.add(urlItem("Contact Support...", "https://form.jotform.com/261267663007053"));
        help.add(urlItem("Submit a Bug Report...", "https://github.com/richlesh/OcelotEdit/issues"));
        help.add(urlItem("Submit Feature Request...", "https://github.com/richlesh/OcelotEdit/issues"));
        help.addSeparator();
        help.add(urlItem("Purchase License Key...", "https://glowingcatsoftware.onfastspring.com/ocelotedit"));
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

        wordWrapToggle = new JToggleButton(new WrapIcon());
        wordWrapToggle.setToolTipText("Word Wrap");
        styleToolbarButton(wordWrapToggle);
        wordWrapToggle.addActionListener(e -> setWordWrap(wordWrapToggle.isSelected()));
        buttons.add(wordWrapToggle);

        java.net.URL hiddenUrl = getClass().getClassLoader().getResource("hidden_chars.png");
        ImageIcon hidden = hiddenUrl == null ? null
                : new ImageIcon(new ImageIcon(hiddenUrl).getImage().getScaledInstance(20, 20, Image.SCALE_SMOOTH));
        invisiblesToggle = new JToggleButton(hidden);
        if (hidden == null) invisiblesToggle.setText("\u00b6");
        invisiblesToggle.setToolTipText("Show/Hide Invisible Characters");
        styleToolbarButton(invisiblesToggle);
        invisiblesToggle.addActionListener(e -> setInvisibles(invisiblesToggle.isSelected()));
        buttons.add(invisiblesToggle);

        hexToggle = new JToggleButton(new HexIcon());
        hexToggle.setToolTipText("Show as Hex / Show as Text");
        styleToolbarButton(hexToggle);
        hexToggle.addActionListener(e -> {
            OpenFile f = selectedFile();
            // The button shows the mode the click switches to
            if (f != null && f.hex() == null) showAsHex(f);
            else showAsText(f);
        });
        buttons.add(hexToggle);

        java.net.URL eyeUrl = getClass().getClassLoader().getResource("eye.png");
        ImageIcon eye = eyeUrl == null ? null
                : new ImageIcon(new ImageIcon(eyeUrl).getImage().getScaledInstance(20, 20, Image.SCALE_SMOOTH));
        previewToggle = new JToggleButton(eye, previewVisible);
        if (eye == null) previewToggle.setText("Preview");
        previewToggle.setToolTipText("Show/Hide Preview");
        styleToolbarButton(previewToggle);
        previewToggle.addActionListener(e -> setPreviewVisible(previewToggle.isSelected()));
        buttons.add(previewToggle);

        JButton reload = new JButton(new ReloadIcon());
        reload.setToolTipText("Reload from Disk");
        reload.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        reload.setFocusPainted(false);
        reload.setBorderPainted(false);
        reload.setContentAreaFilled(false);
        reload.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        reload.setPreferredSize(new Dimension(28, 28));
        reload.addActionListener(e -> revertFile(selectedFile()));
        buttons.add(reload);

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
                if (value instanceof OpenFile f) label.setToolTipText(f.isUntitled() ? "Not saved yet" : f.file().getAbsolutePath());
                return label;
            }
        });
        fileList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showSelected();
        });
        fileList.setComponentPopupMenu(fileListMenu());
        JScrollPane listScroll = new JScrollPane(fileList);
        listScroll.setBorder(BorderFactory.createEmptyBorder());

        // --- Editor with status bar ---
        editorHost.add(infoPanel, INFO_CARD);
        JPanel editorColumn = new JPanel(new BorderLayout());
        editorColumn.add(editorHost, BorderLayout.CENTER);
        editorColumn.add(statusBar, BorderLayout.SOUTH);

        rightSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorColumn, previewPanel);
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

    /** Largest file the preview will read. */
    static final long MAX_PREVIEW_BYTES = 100L * 1024 * 1024;

    private long previewVersion(OpenFile f) {
        return previewVersions.getOrDefault(f, 0L);
    }

    /** The bytes of a file have changed: show them again after a short pause in the typing. */
    private void previewInvalidated(OpenFile f) {
        previewVersions.merge(f, 1L, Long::sum);
        if (f == selectedFile() && previewVisible) previewTimer.restart();
    }

    /** Shows what the selected file looks like, or says why nothing is shown. */
    void updatePreview() {
        previewTimer.stop();
        OpenFile f = selectedFile();
        if (f == null) {
            previewPanel.showMessage("");
            return;
        }
        if (!previewVisible) return;
        if (!f.kind().hasPreview()) {
            previewPanel.showMessage("No preview for this kind of file.");
            return;
        }
        PreviewPanel.Source source = previewSource(f);
        if (source == null) return;
        com.glowingcat.ocelotedit.preview.ExternalImageDecoder.setConfiguredTool(preferences.getImageConverterPath());
        previewPanel.show(new PreviewPanel.Key(f, previewVersion(f)), f.kind(), f.name(), source, preferences.getGhostscriptPath());
    }

    /** Captures what is needed on this thread, so the background thread never touches an editor. */
    private PreviewPanel.Source previewSource(OpenFile f) {
        TextDocument doc = f.document();
        HexDocument hex = f.hex();
        if (doc != null) {
            String text = doc.text();
            TextEncoding encoding = doc.encoding();
            String lineEnding = doc.lineEnding();
            return () -> FileText.encode(text, encoding, lineEnding);
        }
        if (hex != null) {
            long length = hex.table().length();
            if (length > MAX_PREVIEW_BYTES) {
                return () -> { throw new IOException("This file is too large to preview (" + Sizes.format(length) + ")."); };
            }
            if (!hex.isDirty() && !f.isUntitled() && f.file().isFile()) {
                java.nio.file.Path path = f.file().toPath();
                return () -> Files.readAllBytes(path);
            }
            byte[] bytes = hex.bytes();
            return () -> bytes;
        }
        return null;
    }

    PreviewPanel previewPanel() { return previewPanel; }

    private String askPassword(String name, boolean wrong) {
        return prompts.askPassword(frame, name, wrong);
    }

    private void showPreviewPane(int width) {
        // Setting the same component again would take it out and put it back
        if (rightSplit.getRightComponent() != previewPanel) rightSplit.setRightComponent(previewPanel);
        // Adding a component queues a layout that would move the divider again, so do it first
        rightSplit.validate();
        rightSplit.setDividerLocation(Math.max(0, rightSplit.getWidth() - width - rightSplit.getDividerSize()));
    }

    /** Current width of the preview pane, or 0 while it is hidden. */
    int previewWidth() {
        return previewPanel.getParent() == null ? 0 : rightSplit.getWidth() - rightSplit.getDividerLocation() - rightSplit.getDividerSize();
    }

    private JPopupMenu fileListMenu() {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem save = item("Save", null, e -> saveFile(selectedFile()));
        JMenuItem close = item("Close", null, e -> closeFile(selectedFile()));
        JMenuItem closeOthers = item("Close Others", null, e -> closeOthers(selectedFile()));
        JMenuItem reveal = item("Reveal in File Manager", null, e -> reveal(selectedFile()));
        JMenuItem copyPath = item("Copy Path", null, e -> {
            OpenFile f = selectedFile();
            if (f != null && !f.isUntitled()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new java.awt.datatransfer.StringSelection(f.file().getAbsolutePath()), null);
            }
        });
        menu.add(save);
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
                OpenFile f = selectedFile();
                boolean any = f != null;
                boolean onDisk = any && !f.isUntitled();
                save.setEnabled(any && f.document() != null);
                close.setEnabled(any);
                closeOthers.setEnabled(any && files.size() > 1);
                reveal.setEnabled(onDisk);
                copyPath.setEnabled(onDisk);
            }

            @Override public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) { }
            @Override public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) { }
        });
        return menu;
    }

    private static void reveal(OpenFile f) {
        if (f == null || f.isUntitled()) return;
        revealFile(f.file());
    }

    /** Shows a file or folder in the file manager. */
    static void revealFile(File file) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
                Desktop.getDesktop().browseFileDirectory(file);
            } else {
                Desktop.getDesktop().open(file.getParentFile());
            }
        } catch (Exception ex) {
            // Nothing useful to do if the file manager cannot be started
        }
    }

    /** Opens a folder in the file manager. */
    static void openFolder(File dir) {
        try {
            Desktop.getDesktop().open(dir);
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
        lookOfToggle(b);
    }

    /** A selected toggle button is filled with the highlight color; an unselected one shows no background. */
    private void lookOfToggle(JToggleButton b) {
        boolean on = b.isSelected();
        b.setContentAreaFilled(on);
        b.setOpaque(on);
        b.setBackground(on ? preferences.getButtonHighlightColorObj() : null);
    }

    /** The color to draw a toolbar icon in: dark on the highlight color of a button that is on, the text color otherwise. */
    private static Color ink(Component c) {
        return c instanceof AbstractButton b && b.isSelected() && b.isOpaque() ? new Color(0x222222) : c.getForeground();
    }

    /** Three lines of text with an arrow that wraps the last one. */
    private static final class WrapIcon implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(ink(c));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawLine(x + 3, y + 5, x + 17, y + 5);
            g2.drawLine(x + 3, y + 10, x + 17, y + 10);
            g2.drawLine(x + 3, y + 15, x + 17, y + 15);
            g2.drawArc(x + 13, y + 10, 8, 10, 270, 180);
            g2.drawLine(x + 13, y + 20, x + 15, y + 18);
            g2.drawLine(x + 13, y + 20, x + 15, y + 22);
            g2.dispose();
        }

        @Override public int getIconWidth() { return 20; }
        @Override public int getIconHeight() { return 20; }
    }

    /** The letters 0x, for the Hex button. */
    private static final class HexIcon implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(c.isEnabled() ? ink(c) : UIManager.getColor("Button.disabledText"));
            g2.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString("0x", x + (20 - fm.stringWidth("0x")) / 2, y + (20 + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }

        @Override public int getIconWidth() { return 20; }
        @Override public int getIconHeight() { return 20; }
    }

    /** A circular arrow. */
    private static final class ReloadIcon implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(c.getForeground());
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int cx = x + 10, cy = y + 10, r = 6;
            g2.drawArc(cx - r, cy - r, r * 2, r * 2, 60, 270);
            int ax = cx + (int) (r * Math.cos(Math.toRadians(60)));
            int ay = cy - (int) (r * Math.sin(Math.toRadians(60)));
            g2.drawLine(ax + 2, ay + 1, ax - 3, ay + 2);
            g2.drawLine(ax + 2, ay + 1, ax, ay - 3);
            g2.dispose();
        }

        @Override public int getIconWidth() { return 20; }
        @Override public int getIconHeight() { return 20; }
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

    EditorStatusBar statusBar() { return statusBar; }

    HexFindDialog hexFindDialog() { return hexFindDialog; }

    /** The text above the editor: the path of the selected file. */
    String pathText() { return filePathLabel.getText(); }

    void setPreviewVisible(boolean visible) {
        if (visible == previewVisible) return;
        previewVisible = visible;
        OpenFile selected = selectedFile();
        if (selected != null) {
            if (visible) previewHiddenBy.remove(selected);
            else previewHiddenBy.add(selected);
        }
        previewToggle.setSelected(visible);
        lookOfToggle(previewToggle);
        if (visible) {
            showPreviewPane(lastPreviewWidth > 0 ? lastPreviewWidth : preferences.getPreviewWidth());
        } else {
            lastPreviewWidth = previewWidth();
            rightSplit.setRightComponent(null);
        }
        rightSplit.revalidate();
        if (visible) updatePreview();
    }

    private void toggleDarkMode() {
        Preferences p = Preferences.load();
        p.setTheme(p.isDarkMode() ? "light" : "dark");
        p.save();
        preferencesChanged();
    }

    /** After the settings changed on disk, every window reads them and restyles itself. */
    private static void preferencesChanged() {
        for (OcelotWindow w : new ArrayList<>(openInstances)) {
            w.preferences = Preferences.load();
        }
        for (OcelotWindow w : new ArrayList<>(openInstances)) w.applyPreferences();
        for (OcelotWindow w : new ArrayList<>(openInstances)) w.lspSettingsChanged();
    }

    // =========================================================================
    // Language servers
    // =========================================================================

    /** Starts or stops language servers for every open text document after a settings change. */
    void lspSettingsChanged() {
        lsp.reattachAll(openFiles());
        updateStatusBar();
    }

    /** The binding of a file's text editor, or null. For tests. */
    com.glowingcat.lsp.swing.RstaLspBinding lspBinding(OpenFile f) { return lsp.binding(f); }

    void showLanguageServers() { lsp.openSettings(); }

    private LspSupport.WindowHooks lspHooks() {
        return new LspSupport.WindowHooks() {
            @Override public void openLocation(File file, int line, int character) {
                if (!openFile(file)) return;
                File canonical = OpenFile.resolve(file);
                for (OcelotWindow w : openInstances) {
                    int i = w.indexOf(canonical);
                    if (i < 0) continue;
                    OpenFile f = w.files.get(i);
                    w.fileList.setSelectedValue(f, true);
                    if (f.document() != null) {
                        RSyntaxTextArea area = f.document().textArea();
                        area.setCaretPosition(LspSupport.offsetOf(area.getText(), line, character));
                        area.requestFocusInWindow();
                    }
                    w.frame.toFront();
                    return;
                }
            }
            @Override public RSyntaxTextArea openEditor(File file) {
                File canonical = OpenFile.resolve(file);
                for (OcelotWindow w : openInstances) {
                    int i = w.indexOf(canonical);
                    if (i >= 0 && w.files.get(i).document() != null) return w.files.get(i).document().textArea();
                }
                return null;
            }
            @Override public void lspStatusChanged(OpenFile entry) {
                if (entry == selectedFile() && entry.document() != null) statusBar.setLsp(lsp.statusText(entry));
            }
            @Override public Preferences preferences() { return preferences; }
            @Override public java.awt.Window frame() { return frame; }
        };
    }

    /** Applies the theme, fonts and tab settings to this window and all its documents. */
    void applyPreferences() {
        boolean dark = preferences.isDarkMode();
        boolean isDarkNow = UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatDarkLaf;
        boolean isLightNow = UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatLightLaf;
        if (dark != isDarkNow || (!dark && !isLightNow)) {
            Main.installLookAndFeel(dark);
            for (OcelotWindow w : openInstances) SwingUtilities.updateComponentTreeUI(w.frame);
            SwingUtilities.updateComponentTreeUI(frame);
        }
        Theme theme = dark ? Theme.DARK : Theme.LIGHT;
        for (OpenFile f : openFiles()) {
            if (f.document() != null) {
                f.document().applyPreferences(preferences, dark);
                f.document().setWordWrap(wordWrap);
                f.document().setInvisiblesVisible(invisibles);
            }
            if (f.hex() != null) f.hex().applyPreferences(preferences, dark);
        }
        statusBar.applyTheme(theme.panelBackground, theme.panelForeground, theme.borderColor);
        darkModeToggle.setSelected(dark);
        darkModeToggle.repaint();
        for (JToggleButton b : new JToggleButton[]{wordWrapToggle, invisiblesToggle, hexToggle, previewToggle}) lookOfToggle(b);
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
            Preferences p = Preferences.load();
            dialog.applyTo(p);
            p.save();
            preferencesChanged();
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
                    SwingUtilities.invokeLater(() -> prompts.info(frame, "Check for Updates", "You have the latest release."));
                }
            } catch (Exception ex) {
                showUpdateError();
            }
        }, "OcelotEdit-update-check");
        t.setDaemon(true);
        t.start();
    }

    private void showUpdateError() {
        SwingUtilities.invokeLater(() -> prompts.error(frame, "Check for Updates",
                "Unable to check for updates. Please try again later."));
    }
}
