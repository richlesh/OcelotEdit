/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;

/** Shared set-up for tests that drive real windows: a private home folder, scripted dialogs and an EDT helper. */
public abstract class WindowTestBase {

    /** Answers to the questions the window asks, and a record of what it said. */
    static final class RecordingPrompts implements Prompts {
        final List<String> errors = new ArrayList<>();
        final List<String> infos = new ArrayList<>();
        final Deque<SaveChoice> saveChoices = new ArrayDeque<>();
        final List<String> saveAsked = new ArrayList<>();
        final List<String> reloadAsked = new ArrayList<>();
        boolean reload = true;
        boolean revert = true;
        boolean lossy = true;
        int lossyAsked;
        int revertAsked;
        File saveTarget;
        String line;
        String offset;
        final Deque<String> passwords = new ArrayDeque<>();
        /** What the next plugin dialogs return; a null entry means the user cancelled. */
        final Deque<java.util.Map<String, Object>> forms = new ArrayDeque<>();
        final List<String> formsAsked = new ArrayList<>();
        File pluginZip;
        boolean uninstallPlugin = true;
        boolean replacePlugin = true;
        final List<String> uninstallAsked = new ArrayList<>();
        final List<String> replaceAsked = new ArrayList<>();
        final List<String> passwordAsked = new ArrayList<>();
        boolean lossyDecode = true;
        int lossyDecodeAsked;

        @Override
        public SaveChoice confirmSave(Component parent, String fileName) {
            saveAsked.add(fileName);
            return saveChoices.isEmpty() ? SaveChoice.CANCEL : saveChoices.poll();
        }

        @Override
        public boolean confirmReload(Component parent, String fileName, boolean hasUnsavedChanges) {
            reloadAsked.add(fileName + (hasUnsavedChanges ? " (unsaved)" : ""));
            return reload;
        }

        @Override
        public boolean confirmRevert(Component parent, String fileName) {
            revertAsked++;
            return revert;
        }

        @Override
        public boolean confirmLossy(Component parent, String encodingLabel) {
            lossyAsked++;
            return lossy;
        }

        @Override
        public File chooseSaveFile(Component parent, String suggestedName, File directory) {
            return saveTarget;
        }

        @Override public void error(Component parent, String title, String message) { errors.add(message); }
        @Override public void info(Component parent, String title, String message) { infos.add(message); }
        @Override public String askLine(Component parent, int lineCount) { return line; }
        @Override public String askPassword(Component parent, String fileName, boolean wrong) {
            passwordAsked.add(fileName + (wrong ? " (wrong)" : ""));
            return passwords.poll();
        }
        @Override
        public java.util.Map<String, Object> askForm(Component parent, String pluginName, com.glowingcat.ocelotedit.plugins.FormSpec spec) {
            formsAsked.add(pluginName + ": " + spec.title());
            return forms.poll();
        }
        @Override public File choosePluginZip(Component parent) { return pluginZip; }
        @Override public boolean confirmUninstallPlugin(Component parent, String pluginName) {
            uninstallAsked.add(pluginName);
            return uninstallPlugin;
        }
        @Override public boolean confirmReplacePlugin(Component parent, String pluginName, String installedVersion, String newVersion) {
            replaceAsked.add(pluginName + " " + installedVersion + " -> " + newVersion);
            return replacePlugin;
        }
        @Override public String askOffset(Component parent, long length) { return offset; }

        @Override
        public boolean confirmLossyDecode(Component parent, String encodingLabel) {
            lossyDecodeAsked++;
            return lossyDecode;
        }
    }

    private String oldHome;
    protected Path home;
    protected RecordingPrompts prompts;

    @Before
    public void setUpWindows() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        oldHome = System.getProperty("user.home");
        home = Files.createTempDirectory("ocelot-home");
        System.setProperty("user.home", home.toString());
        Preferences.resetSharedState();
        OcelotWindow.lastWindowClosed = () -> { };
        prompts = new RecordingPrompts();
        OcelotWindow.prompts = prompts;
        onEdt(() -> { Main.installLookAndFeel(false); return null; });
    }

    @After
    public void tearDownWindows() throws Exception {
        if (oldHome == null) return;
        onEdt(() -> {
            for (OcelotWindow w : new ArrayList<>(OcelotWindow.openInstances)) {
                // Windows are closed without asking about unsaved files
                for (OpenFile f : w.openFiles()) f.setDirty(false);
                w.frame().dispose();
            }
            return null;
        });
        OcelotWindow.prompts = new Prompts.Swing();
        System.setProperty("user.home", oldHome);
        Preferences.resetSharedState();
    }

    protected static <T> T onEdt(Callable<T> c) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(c.call());
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        if (failure.get() != null) throw new AssertionError(failure.get());
        return result.get();
    }

    protected OcelotWindow newWindow() throws Exception {
        return onEdt(OcelotWindow::new);
    }

    protected File file(String name, String content) throws Exception {
        File f = new File(Files.createTempDirectory("ocelot-files").toFile(), name);
        Files.writeString(f.toPath(), content);
        return f;
    }

    protected File file(String name, byte[] content) throws Exception {
        File f = new File(Files.createTempDirectory("ocelot-files").toFile(), name);
        Files.write(f.toPath(), content);
        return f;
    }

    protected static JMenuItem find(OcelotWindow w, String menu, String item) {
        JMenuBar bar = w.menuBar();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            if (!m.getText().equals(menu)) continue;
            for (int k = 0; k < m.getItemCount(); k++) {
                if (m.getItem(k) != null && m.getItem(k).getText().equals(item)) return m.getItem(k);
            }
        }
        throw new AssertionError("No menu item " + menu + " > " + item);
    }

    /** Does what opening a menu does: runs the menu's listeners, which set the state of its items. */
    protected static void openMenu(OcelotWindow w, String menu) throws Exception {
        onEdt(() -> {
            JMenuBar bar = w.menuBar();
            for (int i = 0; i < bar.getMenuCount(); i++) {
                JMenu m = bar.getMenu(i);
                if (m.getText().equals(menu)) {
                    for (javax.swing.event.MenuListener l : m.getMenuListeners()) l.menuSelected(new javax.swing.event.MenuEvent(m));
                }
            }
            return null;
        });
    }

    protected static void click(OcelotWindow w, String menu, String item) throws Exception {
        onEdt(() -> { find(w, menu, item).doClick(0); return null; });
    }
}
