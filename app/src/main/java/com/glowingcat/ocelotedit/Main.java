/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Entry point for OcelotEdit: sets up the platform, registers macOS handlers, opens the first window. */
public class Main {

    /** Set when the OS delivers an open-file event (for example, a file dropped on the Dock icon). */
    private static final AtomicBoolean fileOpenRequested = new AtomicBoolean(false);

    public static void main(String[] args) {
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        System.setProperty("apple.awt.application.name", "OcelotEdit");

        Preferences prefs = Preferences.load();
        installLookAndFeel(prefs.isDarkMode());

        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.APP_ABOUT)) {
                desktop.setAboutHandler(e -> {
                    OcelotWindow active = OcelotWindow.getActiveInstance();
                    if (active != null) active.showAboutDialog();
                });
            }
            if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
                desktop.setPreferencesHandler(e -> {
                    OcelotWindow active = OcelotWindow.getActiveInstance();
                    if (active != null) active.showPreferencesDialog();
                });
            }
            if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                desktop.setQuitHandler((e, response) -> {
                    for (OcelotWindow w : new ArrayList<>(OcelotWindow.openInstances)) {
                        if (!w.confirmClose()) {
                            response.cancelQuit();
                            return;
                        }
                    }
                    response.performQuit();
                });
            }
            if (desktop.isSupported(Desktop.Action.APP_OPEN_FILE)) {
                desktop.setOpenFileHandler(e -> {
                    fileOpenRequested.set(true);
                    for (File file : e.getFiles()) {
                        SwingUtilities.invokeLater(() -> OcelotWindow.openFileInWindow(file));
                    }
                });
            }
        }

        SwingUtilities.invokeLater(() -> {
            if (!LicenseDialog.isLicensed(Preferences.load())) {
                SplashScreen.show();
            }
            if (args.length > 0) {
                for (String arg : args) {
                    File file = new File(arg);
                    if (file.isFile()) OcelotWindow.openFileInWindow(file);
                }
                if (OcelotWindow.openInstances.isEmpty()) new OcelotWindow();
            } else if (!fileOpenRequested.get()) {
                // Only create an empty window if the app was not launched by opening a document
                new OcelotWindow();
            }
        });
    }

    /** Installs FlatLaf in the light or dark variant, with the scroll bar look used across Glowing Cat apps. */
    static void installLookAndFeel(boolean dark) {
        try {
            UIManager.setLookAndFeel(dark ? new com.formdev.flatlaf.FlatDarkLaf() : new com.formdev.flatlaf.FlatLightLaf());
        } catch (Exception e) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ex) {
                // Keep the default look and feel
            }
        }
        UIManager.put("ScrollBar.width", 16);
        UIManager.put("ScrollBar.thumbArc", 10);
        UIManager.put("ScrollBar.trackArc", 10);
        if (dark) {
            UIManager.put("ScrollBar.track", new Color(0x1E, 0x1E, 0x1E));
            UIManager.put("ScrollBar.thumb", new Color(0x55, 0x55, 0x55));
        } else {
            UIManager.put("ScrollBar.track", null);
            UIManager.put("ScrollBar.thumb", null);
        }
    }
}
