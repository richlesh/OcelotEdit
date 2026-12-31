/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import javax.swing.*;
import java.awt.*;
import java.io.File;

/** The questions and messages the window puts to the user. Tests supply their own answers. */
interface Prompts {

    enum SaveChoice { SAVE, DISCARD, CANCEL }

    /** Asks what to do with unsaved changes when a file is closed. */
    SaveChoice confirmSave(Component parent, String fileName);

    /** The file changed on disk. True to reload it. */
    boolean confirmReload(Component parent, String fileName, boolean hasUnsavedChanges);

    /** True to throw away unsaved changes and read the file again. */
    boolean confirmRevert(Component parent, String fileName);

    /** Some characters do not exist in the encoding. True to save them as '?' anyway. */
    boolean confirmLossy(Component parent, String encodingLabel);

    /** A save dialog. Returns the chosen file, or null if cancelled. */
    File chooseSaveFile(Component parent, String suggestedName, File directory);

    void error(Component parent, String title, String message);

    void info(Component parent, String title, String message);

    /** Asks for a line number. Returns null if cancelled. */
    String askLine(Component parent, int lineCount);

    /** Asks for a byte offset in a file of {@code length} bytes. Returns what was typed, or null if cancelled. */
    String askOffset(Component parent, long length);

    /** Switching from bytes to text would change some of them. True to switch anyway. */
    boolean confirmLossyDecode(Component parent, String encodingLabel);

    /** Asks for the password of a PDF. Returns null if the user gives up. {@code wrong} is true when the last one was not accepted. */
    String askPassword(Component parent, String fileName, boolean wrong);

    /** The real dialogs. */
    final class Swing implements Prompts {
        @Override
        public SaveChoice confirmSave(Component parent, String fileName) {
            Object[] options = {"Save", "Don't Save", "Cancel"};
            int r = JOptionPane.showOptionDialog(parent, "Do you want to save the changes to " + fileName + "?\n"
                            + "Your changes will be lost if you don't save them.",
                    "Unsaved Changes", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
            return r == 0 ? SaveChoice.SAVE : r == 1 ? SaveChoice.DISCARD : SaveChoice.CANCEL;
        }

        @Override
        public boolean confirmReload(Component parent, String fileName, boolean hasUnsavedChanges) {
            String msg = fileName + " has changed on disk.\n\n"
                    + (hasUnsavedChanges ? "You also have unsaved changes in the editor. Reloading will discard them.\n\n" : "")
                    + "Reload it from disk?";
            return JOptionPane.showConfirmDialog(parent, msg, "File Changed on Disk", JOptionPane.YES_NO_OPTION,
                    hasUnsavedChanges ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
        }

        @Override
        public boolean confirmRevert(Component parent, String fileName) {
            return JOptionPane.showConfirmDialog(parent, "Discard your changes to " + fileName + " and read it again from disk?",
                    "Revert", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
        }

        @Override
        public boolean confirmLossy(Component parent, String encodingLabel) {
            return JOptionPane.showConfirmDialog(parent,
                    "Some characters cannot be stored in " + encodingLabel + ".\nThey will be saved as '?'. Save anyway?\n\n"
                            + "Choose a different encoding (such as UTF-8) from the status bar to keep them.",
                    "Save", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
        }

        @Override
        public File chooseSaveFile(Component parent, String suggestedName, File directory) {
            Frame owner = parent instanceof Frame f ? f : null;
            FileDialog fd = new FileDialog(owner, "Save As", FileDialog.SAVE);
            fd.setFile(suggestedName);
            if (directory != null) fd.setDirectory(directory.getAbsolutePath());
            fd.setVisible(true);
            return fd.getFile() == null ? null : new File(fd.getDirectory(), fd.getFile());
        }

        @Override
        public void error(Component parent, String title, String message) {
            JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
        }

        @Override
        public void info(Component parent, String title, String message) {
            JOptionPane.showMessageDialog(parent, message, title, JOptionPane.INFORMATION_MESSAGE);
        }

        @Override
        public String askOffset(Component parent, long length) {
            Object r = JOptionPane.showInputDialog(parent, String.format("Go to offset (0 to %,d).%nDecimal, or hex with 0x. A + or - goes forward or back from here.", length),
                    "Go to Offset", JOptionPane.PLAIN_MESSAGE, null, null, null);
            return r == null ? null : r.toString();
        }

        @Override
        public boolean confirmLossyDecode(Component parent, String encodingLabel) {
            return JOptionPane.showConfirmDialog(parent,
                    "These bytes are not exactly what the text editor would write back as " + encodingLabel + ".\n"
                            + "Some are not valid " + encodingLabel + ", or the line endings are mixed.\n"
                            + "Saving from text mode would change them.\n\nSwitch to text anyway?",
                    "Show as Text", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
        }

        @Override
        public String askPassword(Component parent, String fileName, boolean wrong) {
            JPasswordField field = new JPasswordField(20);
            JPanel panel = new JPanel(new BorderLayout(0, 6));
            panel.add(new JLabel(wrong ? "That password did not work. Try again:" : fileName + " is protected. Enter its password:"), BorderLayout.NORTH);
            panel.add(field, BorderLayout.CENTER);
            JOptionPane pane = new JOptionPane(panel, JOptionPane.QUESTION_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
            JDialog dialog = pane.createDialog(parent, "Password");
            dialog.addWindowFocusListener(new java.awt.event.WindowAdapter() {
                @Override public void windowGainedFocus(java.awt.event.WindowEvent e) { field.requestFocusInWindow(); }
            });
            dialog.setVisible(true);
            Object v = pane.getValue();
            return v instanceof Integer i && i == JOptionPane.OK_OPTION ? new String(field.getPassword()) : null;
        }

        @Override
        public String askLine(Component parent, int lineCount) {
            Object r = JOptionPane.showInputDialog(parent, "Go to line (1 to " + lineCount + "):", "Go to Line",
                    JOptionPane.PLAIN_MESSAGE, null, null, null);
            return r == null ? null : r.toString();
        }
    }
}
