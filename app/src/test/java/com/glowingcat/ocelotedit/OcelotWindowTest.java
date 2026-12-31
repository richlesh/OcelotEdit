/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** Drives real windows. Skipped when there is no display. */
public class OcelotWindowTest {

    private String oldHome;
    private Path home;
    private final List<String> errors = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        Assume.assumeFalse("needs a display", GraphicsEnvironment.isHeadless());
        oldHome = System.getProperty("user.home");
        home = Files.createTempDirectory("ocelot-home");
        System.setProperty("user.home", home.toString());
        Preferences.resetSharedState();
        OcelotWindow.lastWindowClosed = () -> { };
        OcelotWindow.openErrorReporter = (parent, message) -> errors.add(message);
        onEdt(() -> { Main.installLookAndFeel(false); return null; });
    }

    @After
    public void tearDown() throws Exception {
        if (oldHome == null) return;
        onEdt(() -> {
            for (OcelotWindow w : new ArrayList<>(OcelotWindow.openInstances)) w.frame().dispose();
            return null;
        });
        System.setProperty("user.home", oldHome);
        Preferences.resetSharedState();
    }

    private static <T> T onEdt(Callable<T> c) throws Exception {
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

    private OcelotWindow newWindow() throws Exception {
        return onEdt(OcelotWindow::new);
    }

    private File file(String name, String content) throws Exception {
        File f = new File(Files.createTempDirectory("ocelot-files").toFile(), name);
        Files.writeString(f.toPath(), content);
        return f;
    }

    private static List<String> menuNames(OcelotWindow w) {
        JMenuBar bar = w.menuBar();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < bar.getMenuCount(); i++) names.add(bar.getMenu(i).getText());
        return names;
    }

    private static JMenuItem find(OcelotWindow w, String menu, String item) {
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

    @Test
    public void aNewWindowIsEmptyAndHasTheExpectedMenus() throws Exception {
        OcelotWindow w = newWindow();
        List<String> names = menuNames(w);
        if (names.get(0).equals("OcelotEdit")) names = names.subList(1, names.size());
        assertEquals(List.of("File", "View", "Window", "Help"), names);
        assertTrue(w.openFiles().isEmpty());
        assertNull(w.selectedFile());
        assertEquals("OcelotEdit", w.frame().getTitle());
        assertTrue(w.isPreviewShowing());
    }

    @Test
    public void openingFilesAddsThemToTheListSelectsTheLastAndNamesTheWindow() throws Exception {
        OcelotWindow w = newWindow();
        File a = file("a.txt", "hello");
        File b = file("b.json", "{}");
        assertTrue(onEdt(() -> w.openFile(a)));
        assertTrue(onEdt(() -> w.openFile(b)));
        assertEquals(2, w.openFiles().size());
        assertEquals("b.json", w.selectedFile().name());
        assertEquals("OcelotEdit - b.json", w.frame().getTitle());
        assertEquals(b.getAbsolutePath(), Preferences.getRecentFiles().get(0));
        assertEquals(a.getAbsolutePath(), Preferences.getRecentFiles().get(1));
    }

    @Test
    public void aLinkAndItsTargetAreTheSameFileButTheListShowsTheLinkAsOpened() throws Exception {
        OcelotWindow w = newWindow();
        File target = file("real.txt", "x");
        File link = new File(target.getParentFile(), "link.txt");
        try {
            Files.createSymbolicLink(link.toPath(), target.toPath());
        } catch (UnsupportedOperationException | java.io.IOException e) {
            org.junit.Assume.assumeNoException("no symbolic links here", e);
        }
        onEdt(() -> w.openFile(link));
        onEdt(() -> w.openFile(target));
        assertEquals(1, w.openFiles().size());
        assertEquals(link.getAbsolutePath(), w.selectedFile().file().getPath());
    }

    @Test
    public void openingTheSameFileAgainJustSelectsIt() throws Exception {
        OcelotWindow w = newWindow();
        File a = file("a.txt", "x");
        File b = file("b.txt", "y");
        onEdt(() -> w.openFile(a));
        onEdt(() -> w.openFile(b));
        onEdt(() -> w.openFile(a));
        assertEquals(2, w.openFiles().size());
        assertEquals("a.txt", w.selectedFile().name());
    }

    @Test
    public void aFileOpenInAnotherWindowIsNotOpenedTwice() throws Exception {
        OcelotWindow first = newWindow();
        OcelotWindow second = newWindow();
        File a = file("a.txt", "x");
        File b = file("b.txt", "y");
        onEdt(() -> first.openFile(a));
        onEdt(() -> first.openFile(b));
        assertTrue(onEdt(() -> second.openFile(a)));
        assertTrue(second.openFiles().isEmpty());
        assertEquals("a.txt", first.selectedFile().name());
    }

    @Test
    public void filesThatCannotBeOpenedAreReportedNotAdded() throws Exception {
        OcelotWindow w = newWindow();
        File dir = Files.createTempDirectory("ocelot-dir").toFile();
        assertFalse(onEdt(() -> w.openFile(dir)));
        assertFalse(onEdt(() -> w.openFile(new File(dir, "missing.txt"))));
        assertTrue(w.openFiles().isEmpty());
        assertEquals(2, errors.size());
        assertTrue(errors.get(0), errors.get(0).contains("folder"));
    }

    @Test
    public void closingAFileSelectsANeighbourAndClosingTheLastClearsTheWindow() throws Exception {
        OcelotWindow w = newWindow();
        for (String n : List.of("a.txt", "b.txt", "c.txt")) {
            File f = file(n, n);
            onEdt(() -> w.openFile(f));
        }
        OpenFile c = w.selectedFile();
        onEdt(() -> { w.closeFile(c); return null; });
        assertEquals("b.txt", w.selectedFile().name());
        onEdt(() -> { find(w, "File", "Close File").doClick(0); return null; });
        assertEquals("a.txt", w.selectedFile().name());
        onEdt(() -> { w.closeFile(w.selectedFile()); return null; });
        assertTrue(w.openFiles().isEmpty());
        assertNull(w.selectedFile());
        assertEquals("OcelotEdit", w.frame().getTitle());
    }

    @Test
    public void theBulletMarksUnsavedFilesInTheList() throws Exception {
        OpenFile f = new OpenFile(new File("/tmp/x.txt"));
        assertEquals("x.txt", f.toString());
        f.setDirty(true);
        assertEquals("\u2022 x.txt", f.toString());
    }

    @Test
    public void theMenuAndTheButtonShowAndHideThePreview() throws Exception {
        OcelotWindow w = newWindow();
        onEdt(() -> { find(w, "View", "Show/Hide Preview").doClick(0); return null; });
        assertFalse(w.isPreviewVisible());
        assertFalse(w.isPreviewShowing());
        onEdt(() -> { w.setPreviewVisible(true); return null; });
        assertTrue(w.isPreviewShowing());
    }

    @Test
    public void thePreviewKeepsItsWidthWhenHiddenAndShownAgain() throws Exception {
        OcelotWindow w = newWindow();
        onEdt(() -> {
            w.frame().setSize(1200, 700);
            w.frame().validate();
            w.layoutPanes();
            return null;
        });
        assertEquals(360, w.previewWidth(), 4);
        onEdt(() -> { w.setPreviewVisible(false); return null; });
        assertEquals(0, w.previewWidth());
        onEdt(() -> { w.setPreviewVisible(true); return null; });
        assertEquals(360, w.previewWidth(), 4);
    }

    @Test
    public void severalFilesOpenedInARowShareOneWindow() throws Exception {
        File a = file("a.txt", "x");
        File b = file("b.txt", "y");
        File c = file("c.txt", "z");
        onEdt(() -> {
            // Like the command line: nothing has been shown to the user between the calls
            OcelotWindow.openFileInWindow(a);
            OcelotWindow.openFileInWindow(b);
            OcelotWindow.openFileInWindow(c);
            return null;
        });
        assertEquals(1, OcelotWindow.openInstances.size());
        assertEquals(3, OcelotWindow.openInstances.get(0).openFiles().size());
    }

    @Test
    public void droppingFilesOnTheWindowOpensThem() throws Exception {
        OcelotWindow w = newWindow();
        File a = file("dropped.txt", "x");
        Transferable t = new Transferable() {
            @Override public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.javaFileListFlavor}; }
            @Override public boolean isDataFlavorSupported(DataFlavor f) { return DataFlavor.javaFileListFlavor.equals(f); }
            @Override public Object getTransferData(DataFlavor f) { return List.of(a); }
        };
        boolean ok = onEdt(() -> {
            TransferHandler h = w.frame().getRootPane().getTransferHandler();
            return h.importData(new TransferHandler.TransferSupport(w.frame().getRootPane(), t));
        });
        assertTrue(ok);
        assertEquals("dropped.txt", w.selectedFile().name());
    }

    @Test
    public void theDarkModeItemSwitchesTheThemeAndRemembersIt() throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(javax.swing.UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatLightLaf);
        onEdt(() -> { find(w, "View", "Toggle Dark Mode").doClick(0); return null; });
        assertTrue(javax.swing.UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatDarkLaf);
        assertTrue(Preferences.load().isDarkMode());
        onEdt(() -> { find(w, "View", "Toggle Dark Mode").doClick(0); return null; });
        assertTrue(javax.swing.UIManager.getLookAndFeel() instanceof com.formdev.flatlaf.FlatLightLaf);
        assertFalse(Preferences.load().isDarkMode());
    }

    @Test
    public void closingAWindowRemembersItsSizeAndPreviewState() throws Exception {
        OcelotWindow w = newWindow();
        onEdt(() -> {
            w.frame().setSize(1111, 777);
            w.setPreviewVisible(false);
            w.frame().dispatchEvent(new WindowEvent(w.frame(), WindowEvent.WINDOW_CLOSING));
            return null;
        });
        Preferences p = Preferences.load();
        assertEquals(1111, p.getWindowWidth());
        assertTrue(p.getPreviewWidth() >= 100);
        assertEquals(777, p.getWindowHeight());
        assertFalse(p.isPreviewVisible());
        assertFalse(OcelotWindow.openInstances.contains(w));
    }

    @Test
    public void theActiveWindowReceivesFilesFromTheSystem() throws Exception {
        OcelotWindow w = newWindow();
        File a = file("sys.txt", "x");
        onEdt(() -> { OcelotWindow.openFileInWindow(a); return null; });
        assertSame(w, OcelotWindow.getActiveInstance());
        assertEquals(1, w.openFiles().size());
        assertEquals(1, OcelotWindow.openInstances.size());
    }
}
