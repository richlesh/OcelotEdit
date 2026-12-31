/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.lsp.LspManager;
import com.glowingcat.lsp.Protocol.Position;
import com.glowingcat.lsp.Protocol.TextEdit;
import com.glowingcat.lsp.ServerCatalog;
import com.glowingcat.lsp.ServerCatalog.ServerSpec;
import com.glowingcat.lsp.TextEdits;
import com.glowingcat.lsp.swing.LspSettingsDialog;
import com.glowingcat.lsp.swing.RstaLspBinding;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import javax.swing.JMenu;
import javax.swing.SwingUtilities;
import java.io.File;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Language servers for one OcelotEdit window: one {@link RstaLspBinding} per open text document,
 * chosen by the document's syntax (so a syntax picked in the status bar picks its server) or, for
 * syntaxes without a mapping, by the file's extension. Hex views, untitled documents and files with
 * no enabled, installed server get none. All methods run on the EDT.
 */
final class LspSupport {

    /** Callbacks into the window. */
    interface WindowHooks {
        /** Opens the file (or brings it to the front) and puts the caret at a 0-based line and UTF-16 column. */
        void openLocation(File file, int line, int character);
        /** The open text editor of a file in any window, or null. */
        RSyntaxTextArea openEditor(File file);
        /** Shows a language-server line in the status bar for this entry when it is selected. */
        void lspStatusChanged(OpenFile entry);
        Preferences preferences();
        java.awt.Window frame();
    }

    /** Syntax style to the catalog extension that stands for it. */
    static final Map<String, String> SYNTAX_EXTENSIONS = Map.ofEntries(
            Map.entry(SyntaxConstants.SYNTAX_STYLE_PYTHON, ".py"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_RUST, ".rs"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_C, ".c"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_CPLUSPLUS, ".cpp"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_GO, ".go"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_LUA, ".lua"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_JAVA, ".java"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT, ".js"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_TYPESCRIPT, ".ts"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_HTML, ".html"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_CSS, ".css"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_LESS, ".less"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_JSON, ".json"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_JSON_WITH_COMMENTS, ".jsonc"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_YAML, ".yaml"),
            Map.entry(SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL, ".sh"));

    private static LspManager shared;

    private final WindowHooks window;
    private final Map<OpenFile, RstaLspBinding> bindings = new IdentityHashMap<>();
    private final Map<OpenFile, String> status = new IdentityHashMap<>();

    private final Map<OpenFile, String> shown = new IdentityHashMap<>();
    /** Diagnostics arrive on their own schedule, so the status text is checked once a second. */
    private final javax.swing.Timer refresh;

    LspSupport(WindowHooks window) {
        this.window = window;
        refresh = new javax.swing.Timer(1000, e -> {
            for (OpenFile f : List.copyOf(bindings.keySet())) {
                String t = statusText(f);
                if (!t.equals(shown.put(f, t))) window.lspStatusChanged(f);
            }
        });
        refresh.setRepeats(true);
    }

    /** The manager shared by every window; its servers stop when the JVM exits. */
    static synchronized LspManager manager() {
        if (shared == null) {
            shared = LspManager.createDefault();
            LspManager m = shared;
            Runtime.getRuntime().addShutdownHook(new Thread(m::shutdownAll, "lsp-shutdown"));
        }
        return shared;
    }

    /** Stops the shared manager's servers and forgets it, so the next use reads the install root again. Tests only. */
    static synchronized void resetManagerForTests() {
        if (shared != null) shared.shutdownAll();
        shared = null;
    }

    /**
     * The path used to choose the server: the file itself when its extension and its syntax lead to
     * the same server (keeps languageIds such as typescriptreact for .tsx), otherwise a stand-in
     * path with the syntax's extension.
     */
    static Path lookupPath(LspManager manager, File file, String syntax) {
        Path real = file.toPath();
        String ext = syntax == null ? null : SYNTAX_EXTENSIONS.get(syntax);
        if (ext == null) return real;
        Path bySyntax = real.resolveSibling(file.getName() + ext);
        ServerSpec forSyntax = manager.serverFor(bySyntax);
        ServerSpec forFile = manager.serverFor(real);
        if (forFile != null && (forSyntax == null || forFile.id.equals(forSyntax.id))) return real;
        return forSyntax != null ? bySyntax : real;
    }

    /** A hint for an entry whose language has a catalog server that is not installed, else null. */
    static String missingHint(LspManager manager, Path lookup) {
        if (manager.serverFor(lookup) != null) return null;
        List<ServerSpec> missing = manager.missingFor(lookup);
        if (missing.isEmpty()) return null;
        return missing.get(0).name + " is not installed (Language Server > Language Servers...)";
    }

    /** Attaches a server to the entry's text document, after the caller has set its syntax and text. */
    void attach(OpenFile entry) {
        SwingUtilities.invokeLater(() -> attachNow(entry));
    }

    void attachNow(OpenFile entry) {
        detach(entry);
        TextDocument doc = entry.document();
        if (doc == null || entry.isUntitled() || !window.preferences().isLspEnabled()) return;
        LspManager m = manager();
        Path lookup = lookupPath(m, entry.file(), doc.syntax());
        RstaLspBinding b = new RstaLspBinding(doc.textArea(), m, host(entry, lookup));
        if (b.attach()) {
            bindings.put(entry, b);
            refresh.start();
        } else {
            setStatus(entry, missingHint(m, lookup));
        }
    }

    void detach(OpenFile entry) {
        RstaLspBinding b = bindings.remove(entry);
        if (b != null) b.detach();
        status.remove(entry);
        shown.remove(entry);
        if (bindings.isEmpty()) refresh.stop();
    }

    /** After Save As, a syntax change or a settings change. */
    void reattach(OpenFile entry) {
        detach(entry);
        attachNow(entry);
    }

    void reattachAll(Iterable<OpenFile> entries) {
        for (OpenFile f : entries) reattach(f);
    }

    void detachAll() {
        for (OpenFile f : List.copyOf(bindings.keySet())) detach(f);
    }

    RstaLspBinding binding(OpenFile entry) { return entry == null ? null : bindings.get(entry); }

    /** Format and organize on save, as the preferences ask. */
    void beforeSave(OpenFile entry) {
        RstaLspBinding b = bindings.get(entry);
        if (b != null) b.beforeSave();
    }

    /** didSave, or a re-attach when the file got a new name (its language may have changed). */
    void afterSave(OpenFile entry, boolean newName) {
        if (newName) {
            reattach(entry);
            return;
        }
        RstaLspBinding b = bindings.get(entry);
        if (b != null) b.afterSave();
    }

    /** Status-bar text for the entry: server name with error and warning counts, or a hint. */
    String statusText(OpenFile entry) {
        RstaLspBinding b = bindings.get(entry);
        String s = status.get(entry);
        if (b == null) return s == null ? "" : s;
        if (!b.isActive()) return s == null ? "" : s;
        int[] c = b.diagnosticCounts();
        String name = b.server().name.replaceAll(" \\(.*\\)$", "");
        return name + (c[0] + c[1] == 0 ? "" : "  " + c[0] + " errors, " + c[1] + " warnings");
    }

    private void setStatus(OpenFile entry, String message) {
        if (message == null) status.remove(entry); else status.put(entry, message);
        window.lspStatusChanged(entry);
    }

    JMenu createMenu(java.util.function.Supplier<OpenFile> selected) {
        return RstaLspBinding.createMenu("Language Server", () -> binding(selected.get()), this::openSettings);
    }

    void openSettings() {
        openSettingsDialog(window.frame());
    }

    /** The shared install/enable dialog; open documents re-attach after each change. */
    static void openSettingsDialog(java.awt.Window owner) {
        LspSettingsDialog.show(owner, manager(), () -> {
            for (OcelotWindow w : List.copyOf(OcelotWindow.openInstances)) w.lspSettingsChanged();
        });
    }

    private RstaLspBinding.Host host(OpenFile entry, Path lookup) {
        return new RstaLspBinding.Host() {
            @Override public Path file() { return entry.file() == null ? null : entry.file().toPath(); }
            @Override public Path lookupPath() { return lookup; }
            @Override public void openLocation(Path file, int line, int character) {
                window.openLocation(file.toFile(), line, character);
            }
            @Override public void status(String message) { setStatus(entry, message); }
            @Override public boolean formatOnSave() { return window.preferences().isLspFormatOnSave(); }
            @Override public boolean organizeImportsOnSave() { return window.preferences().isLspOrganizeImportsOnSave(); }
            @Override public int tabSize() { return window.preferences().getTabSize(); }
            @Override public boolean insertSpaces() { return !window.preferences().isUseTabs(); }
            @Override public boolean applyEdits(Path file, List<TextEdit> edits) {
                // A file open in OcelotEdit is changed in its editor (undoable, not overwritten by its next save)
                RSyntaxTextArea other = window.openEditor(file.toFile());
                if (other == null) return RstaLspBinding.applyToDisk(file, edits);
                applyToArea(other, edits);
                return true;
            }
        };
    }

    /** Applies edits to an editor as one replacement and one undo step. */
    static void applyToArea(RSyntaxTextArea area, List<TextEdit> edits) {
        String old = area.getText();
        String now = TextEdits.apply(old, edits);
        if (now.equals(old)) return;
        TextEdit d = TextEdits.diff(old, now);
        int s = TextEdits.offsetOf(old, d.range.start), e = TextEdits.offsetOf(old, d.range.end);
        area.beginAtomicEdit();
        try {
            area.replaceRange(d.newText, s, e);
        } finally {
            area.endAtomicEdit();
        }
    }

    /** Offset of a 0-based line and UTF-16 column. */
    static int offsetOf(String text, int line, int character) {
        return TextEdits.offsetOf(text, new Position(line, character));
    }

    /** Language id the server gets for a lookup path (for tests and the status tooltip). */
    static String languageId(LspManager m, Path lookup) {
        ServerSpec s = m.serverFor(lookup);
        return s == null ? null : ServerCatalog.languageIdFor(s, lookup);
    }
}
