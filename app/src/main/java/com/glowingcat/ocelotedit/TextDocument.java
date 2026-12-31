/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.glowingcat.ocelotedit.folding.FoldingTextArea;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;

/**
 * The editing state of one text file: the editor, how the file is stored (encoding and line ending)
 * and when it was last read or written.
 */
final class TextDocument {

    /** Text files larger than this are not opened in the text editor. */
    static final long MAX_BYTES = 64L * 1024 * 1024;

    private final FoldingTextArea textArea = new FoldingTextArea(25, 80);
    private final RTextScrollPane scrollPane;
    private final JPanel component = new JPanel(new BorderLayout());
    private final Runnable onEdited;

    private TextEncoding encoding = TextEncoding.UTF_8;
    private String lineEnding = FileText.systemLineEnding();
    private long lastModifiedOnDisk;
    private boolean loading;

    /** @param onEdited called whenever the text is changed by the user, not when it is loaded */
    TextDocument(Preferences prefs, boolean dark, Runnable onEdited) {
        this.onEdited = onEdited;
        textArea.setCodeFoldingEnabled(true);
        textArea.setAntiAliasingEnabled(true);
        textArea.setHighlightCurrentLine(false);
        textArea.setTokenPainterFactory(new CustomTokenPainterFactory());
        scrollPane = new RTextScrollPane(textArea);
        scrollPane.setFoldIndicatorEnabled(true);
        FoldingTextArea.useTriangles(scrollPane);
        MinimapPanel minimap = new MinimapPanel(textArea);
        minimap.setScrollPane(scrollPane);
        component.add(scrollPane, BorderLayout.CENTER);
        component.add(minimap, BorderLayout.EAST);
        textArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { edited(); }
            @Override public void removeUpdate(DocumentEvent e) { edited(); }
            @Override public void changedUpdate(DocumentEvent e) { /* attribute changes only */ }
        });
        applyPreferences(prefs, dark);
    }

    private void edited() {
        if (!loading) onEdited.run();
    }

    FoldingTextArea textArea() { return textArea; }
    JComponent component() { return component; }

    TextEncoding encoding() { return encoding; }
    void setEncoding(TextEncoding encoding) { this.encoding = encoding; }
    String lineEnding() { return lineEnding; }
    void setLineEnding(String lineEnding) { this.lineEnding = lineEnding; }
    long lastModifiedOnDisk() { return lastModifiedOnDisk; }
    void setLastModifiedOnDisk(long millis) { this.lastModifiedOnDisk = millis; }

    String text() { return textArea.getText(); }
    String syntax() { return textArea.getSyntaxEditingStyle(); }

    void setSyntax(String style) {
        textArea.setSyntaxEditingStyle(style);
        if (SyntaxConstants.SYNTAX_STYLE_HTML.equals(style)) {
            // No colored backgrounds for the CSS and JavaScript inside an HTML page
            textArea.setSecondaryLanguageBackground(1, null);
            textArea.setSecondaryLanguageBackground(2, null);
            textArea.setSecondaryLanguageBackground(3, null);
        }
    }

    /**
     * Replaces the text with the file's content and forgets the undo history. The caret stays at
     * the same offset if the new text is long enough, so a reload keeps the user's place.
     */
    void load(String text, TextEncoding enc, String eol, long modified) {
        loading = true;
        try {
            int caret = Math.min(textArea.getCaretPosition(), text.length());
            textArea.setText(text);
            textArea.setCaretPosition(caret);
            textArea.discardAllEdits();
        } finally {
            loading = false;
        }
        encoding = enc;
        lineEnding = eol;
        lastModifiedOnDisk = modified;
    }

    void setWordWrap(boolean wrap) {
        textArea.setLineWrap(wrap);
        textArea.setWrapStyleWord(wrap);
    }

    void setInvisiblesVisible(boolean visible) {
        textArea.setWhitespaceVisible(visible);
        textArea.setEOLMarkersVisible(visible);
    }

    /** Fonts, tab settings, colors and the light or dark theme. */
    void applyPreferences(Preferences prefs, boolean dark) {
        org.fife.ui.rsyntaxtextarea.Theme editorTheme = null;
        try (java.io.InputStream in = TextDocument.class.getResourceAsStream(
                "/org/fife/ui/rsyntaxtextarea/themes/" + (dark ? "dark" : "default") + ".xml")) {
            if (in != null) editorTheme = org.fife.ui.rsyntaxtextarea.Theme.load(in);
        } catch (java.io.IOException e) {
            // Fall back to the colors set below
        }
        if (editorTheme != null) {
            editorTheme.apply(textArea);
        } else {
            textArea.setForeground(dark ? new Color(187, 187, 187) : Color.BLACK);
            textArea.setCaretColor(dark ? Color.WHITE : Color.BLACK);
        }
        Theme appTheme = dark ? Theme.DARK : Theme.LIGHT;
        textArea.setBackground(appTheme.editorBackground);
        scrollPane.getGutter().setBackground(appTheme.lineNumberBackground);
        scrollPane.getGutter().setLineNumberColor(appTheme.lineNumberForeground);
        // The color theme may replace the font and selection color, so these come last
        textArea.setFont(new Font(prefs.getEditorFontFamily(), Font.PLAIN, prefs.getEditorFontSize()));
        textArea.setSelectionColor(prefs.getHighlightColorObj());
        textArea.setTabSize(prefs.getTabSize());
        textArea.setTabsEmulated(!prefs.isUseTabs());
        textArea.setHighlightCurrentLine(false);
    }

    /** Where the caret is, as 1-based line and column. */
    int[] lineAndColumn() {
        int offset = textArea.getSelectionStart() != textArea.getSelectionEnd()
                ? textArea.getSelectionEnd() : textArea.getCaretPosition();
        try {
            int line = textArea.getLineOfOffset(offset);
            return new int[]{line + 1, offset - textArea.getLineStartOffset(line) + 1};
        } catch (javax.swing.text.BadLocationException e) {
            return new int[]{1, 1};
        }
    }

    /** Moves the caret to the start of a 1-based line, clamped to the document. */
    void goToLine(int line) {
        int clamped = Math.max(1, Math.min(line, textArea.getLineCount()));
        try {
            textArea.setCaretPosition(textArea.getLineStartOffset(clamped - 1));
        } catch (javax.swing.text.BadLocationException e) {
            textArea.setCaretPosition(0);
        }
        textArea.requestFocusInWindow();
    }
}
