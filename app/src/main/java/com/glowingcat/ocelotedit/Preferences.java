/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Holds and persists user preferences for OcelotEdit.
 * <p>
 * Preferences are loaded from and saved to {@code ~/.config/glowingcat/ocelotedit-settings.json}
 * (owner-only, 600). If the file does not exist or cannot be read, defaults are used.
 */
public class Preferences {

    private static final String PREFS_FILENAME = "ocelotedit-settings.json";

    // --- Editor ---

    private String editorFontFamily = "Monospaced";
    private int editorFontSize = 14;
    private boolean useTabs = false;
    private int tabSize = 4;

    // --- Hex editor ---

    /** Show hex digits and offsets in capitals. */
    private boolean hexUppercase = true;

    /** Where Ghostscript is, for previewing PostScript and EPS. Blank means look for it. */
    private String ghostscriptPath = "";

    /** Where the program that converts HEIC, AVIF and JPEG 2000 for the preview is. Blank means look for one. */
    private String imageConverterPath = "";

    // --- Plugins ---

    /** Where Get Plugins looks for plugins when no other address is set: the newest release on GitHub. */
    public static final String DEFAULT_PLUGINS_REPO_URL = com.glowingcat.ocelotedit.plugins.PluginCatalog.DEFAULT_REPO_URL;

    /** The address Plugins > Manage Plugins > Get Plugins starts from. It may redirect, as GitHub's "latest" address does. */
    private String pluginsRepoUrl = DEFAULT_PLUGINS_REPO_URL;

    /** The allowed range of the plugin time limit, in seconds. */
    public static final int MIN_PLUGIN_TIMEOUT = 1, MAX_PLUGIN_TIMEOUT = 3600, DEFAULT_PLUGIN_TIMEOUT = 10;

    /** How long a plugin command may run before it is stopped, in seconds. */
    private int pluginTimeoutSeconds = DEFAULT_PLUGIN_TIMEOUT;

    // --- Language servers ---

    /** Start language servers for open text files. */
    private boolean lspEnabled = true;
    /** Format with the language server before saving. */
    private boolean lspFormatOnSave = false;
    /** Organize imports with the language server before saving. */
    private boolean lspOrganizeImportsOnSave = false;

    // --- Appearance ---

    /** UI theme: "light" or "dark". */
    private String theme = "light";
    private String buttonHighlightColor = "#6464FF";
    private String highlightColor = "#6464FF";

    // --- Window state ---

    private int windowWidth = 1400;
    private int windowHeight = 800;
    /** Width of the open-file list. */
    private int fileListDivider = 240;
    /** Width of the preview pane when it is shown. */
    private int previewWidth = 360;
    private boolean previewVisible = true;

    // --- License ---

    private String licenseEmail = null;
    private String licenseKey = null;

    // --- Getters and setters ---

    public String getEditorFontFamily() { return editorFontFamily; }
    public void setEditorFontFamily(String family) { this.editorFontFamily = family; }
    public int getEditorFontSize() { return editorFontSize; }
    public void setEditorFontSize(int size) { this.editorFontSize = Math.max(6, Math.min(72, size)); }
    public boolean isLspEnabled() { return lspEnabled; }
    public void setLspEnabled(boolean on) { this.lspEnabled = on; }
    public boolean isLspFormatOnSave() { return lspFormatOnSave; }
    public void setLspFormatOnSave(boolean on) { this.lspFormatOnSave = on; }
    public boolean isLspOrganizeImportsOnSave() { return lspOrganizeImportsOnSave; }
    public void setLspOrganizeImportsOnSave(boolean on) { this.lspOrganizeImportsOnSave = on; }

    public boolean isUseTabs() { return useTabs; }
    public void setUseTabs(boolean useTabs) { this.useTabs = useTabs; }
    public int getTabSize() { return tabSize; }
    public void setTabSize(int tabSize) { this.tabSize = Math.max(1, Math.min(8, tabSize)); }

    public String getPluginsRepoUrl() { return pluginsRepoUrl == null || pluginsRepoUrl.isBlank() ? DEFAULT_PLUGINS_REPO_URL : pluginsRepoUrl; }
    public int getPluginTimeoutSeconds() {
        // A missing or broken value in the file reads as 0
        return pluginTimeoutSeconds <= 0 ? DEFAULT_PLUGIN_TIMEOUT : Math.min(MAX_PLUGIN_TIMEOUT, pluginTimeoutSeconds);
    }
    public void setPluginTimeoutSeconds(int seconds) { this.pluginTimeoutSeconds = Math.max(MIN_PLUGIN_TIMEOUT, Math.min(MAX_PLUGIN_TIMEOUT, seconds)); }
    public void setPluginsRepoUrl(String url) { this.pluginsRepoUrl = url == null || url.isBlank() ? DEFAULT_PLUGINS_REPO_URL : url.trim(); }
    public String getGhostscriptPath() { return ghostscriptPath == null ? "" : ghostscriptPath; }
    public void setGhostscriptPath(String path) { this.ghostscriptPath = path == null ? "" : path.trim(); }
    public String getImageConverterPath() { return imageConverterPath == null ? "" : imageConverterPath; }
    public void setImageConverterPath(String path) { this.imageConverterPath = path == null ? "" : path.trim(); }
    public boolean isHexUppercase() { return hexUppercase; }
    public void setHexUppercase(boolean upper) { this.hexUppercase = upper; }

    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = "dark".equals(theme) ? "dark" : "light"; }
    public boolean isDarkMode() { return "dark".equals(theme); }

    public String getButtonHighlightColor() { return buttonHighlightColor; }
    public Color getButtonHighlightColorObj() { return Color.decode(buttonHighlightColor); }
    public void setButtonHighlightColor(Color c) { this.buttonHighlightColor = hex(c); }

    public String getHighlightColor() { return highlightColor; }
    public Color getHighlightColorObj() { return Color.decode(highlightColor); }
    public void setHighlightColor(Color c) { this.highlightColor = hex(c); }

    public int getWindowWidth() { return windowWidth; }
    public void setWindowWidth(int v) { this.windowWidth = v; }
    public int getWindowHeight() { return windowHeight; }
    public void setWindowHeight(int v) { this.windowHeight = v; }
    public int getFileListDivider() { return fileListDivider; }
    public void setFileListDivider(int v) { this.fileListDivider = v; }
    public int getPreviewWidth() { return previewWidth; }
    public void setPreviewWidth(int v) { this.previewWidth = Math.max(100, v); }
    public boolean isPreviewVisible() { return previewVisible; }
    public void setPreviewVisible(boolean v) { this.previewVisible = v; }

    public String getLicenseEmail() { return licenseEmail; }
    public void setLicenseEmail(String v) { this.licenseEmail = v; }
    public String getLicenseKey() { return licenseKey; }
    public void setLicenseKey(String v) { this.licenseKey = v; }

    private static String hex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    // --- Recent files ---

    private static final int MAX_RECENT_FILES = 10;

    /** Absolute paths of recently opened files, most recent first. */
    private List<String> recentFiles = new ArrayList<>();

    /**
     * Recent-files list shared by every window in this process. Each window holds its own
     * Preferences instance, so without this a window saving its settings would overwrite
     * files opened from another window.
     */
    private static List<String> sharedRecentFiles;

    public static synchronized List<String> getRecentFiles() {
        return new ArrayList<>(sharedRecentFiles());
    }

    public static synchronized void addRecentFile(File file) {
        List<String> list = sharedRecentFiles();
        String path = file.getAbsolutePath();
        list.remove(path);
        list.add(0, path);
        while (list.size() > MAX_RECENT_FILES) list.remove(list.size() - 1);
        load().save();
    }

    public static synchronized void removeRecentFile(String path) {
        if (sharedRecentFiles().remove(path)) load().save();
    }

    public static synchronized void clearRecentFiles() {
        sharedRecentFiles().clear();
        load().save();
    }

    /** Forgets the in-memory recent list so the next call reads the file again. Used by tests. */
    static synchronized void resetSharedState() {
        sharedRecentFiles = null;
    }

    private static List<String> sharedRecentFiles() {
        if (sharedRecentFiles == null) {
            sharedRecentFiles = new ArrayList<>(readFromDisk().recentFiles);
        }
        return sharedRecentFiles;
    }

    // --- Persistence ---

    private static Path getPrefsPath() {
        return ConfigPaths.file(PREFS_FILENAME, null);
    }

    public static Preferences load() {
        return readFromDisk();
    }

    private static Preferences readFromDisk() {
        Path path = getPrefsPath();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                Preferences prefs = new Gson().fromJson(reader, Preferences.class);
                if (prefs != null) {
                    if (prefs.recentFiles == null) prefs.recentFiles = new ArrayList<>();
                    return prefs;
                }
            } catch (IOException | com.google.gson.JsonParseException e) {
                // Fall through to defaults
            }
        }
        return new Preferences();
    }

    public void save() {
        synchronized (Preferences.class) {
            if (sharedRecentFiles != null) recentFiles = new ArrayList<>(sharedRecentFiles);
        }
        Path path = getPrefsPath();
        try (Writer writer = ConfigPaths.newWriter(path)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(this, writer);
        } catch (IOException e) {
            // Preferences are non-critical
        }
    }
}
