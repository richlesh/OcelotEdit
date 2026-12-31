/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class PreferencesTest {

    private String oldHome;
    private Path home;

    @Before
    public void useTemporaryHome() throws Exception {
        oldHome = System.getProperty("user.home");
        home = Files.createTempDirectory("ocelot-home");
        System.setProperty("user.home", home.toString());
        Preferences.resetSharedState();
    }

    @After
    public void restoreHome() {
        System.setProperty("user.home", oldHome);
        Preferences.resetSharedState();
    }

    @Test
    public void defaultsWhenThereIsNoFile() {
        Preferences p = Preferences.load();
        assertFalse(p.isDarkMode());
        assertEquals("Monospaced", p.getEditorFontFamily());
        assertEquals(14, p.getEditorFontSize());
        assertEquals(4, p.getTabSize());
        assertTrue(p.isPreviewVisible());
        assertEquals(new Color(0x6464FF), p.getHighlightColorObj());
    }

    @Test
    public void settingsSurviveASaveAndLoad() {
        Preferences p = Preferences.load();
        p.setTheme("dark");
        p.setEditorFontFamily("Courier");
        p.setEditorFontSize(18);
        p.setUseTabs(true);
        p.setTabSize(2);
        p.setHighlightColor(new Color(1, 2, 3));
        p.setPreviewVisible(false);
        p.setFileListDivider(300);
        p.setPreviewWidth(420);
        p.setLicenseEmail("a@b.c");
        p.save();

        Preferences q = Preferences.load();
        assertTrue(q.isDarkMode());
        assertEquals("Courier", q.getEditorFontFamily());
        assertEquals(18, q.getEditorFontSize());
        assertTrue(q.isUseTabs());
        assertEquals(2, q.getTabSize());
        assertEquals(new Color(1, 2, 3), q.getHighlightColorObj());
        assertFalse(q.isPreviewVisible());
        assertEquals(300, q.getFileListDivider());
        assertEquals(420, q.getPreviewWidth());
        assertEquals("a@b.c", q.getLicenseEmail());
    }

    @Test
    public void settersKeepValuesInRange() {
        Preferences p = new Preferences();
        p.setTabSize(0);
        assertEquals(1, p.getTabSize());
        p.setTabSize(99);
        assertEquals(8, p.getTabSize());
        p.setEditorFontSize(1);
        assertEquals(6, p.getEditorFontSize());
        p.setEditorFontSize(500);
        assertEquals(72, p.getEditorFontSize());
        p.setTheme("purple");
        assertEquals("light", p.getTheme());
    }

    @Test
    public void aDamagedFileFallsBackToDefaults() throws Exception {
        Preferences.load().save();
        Path file = home.resolve(".config/glowingcat/ocelotedit-settings.json");
        Files.writeString(file, "{ this is not json");
        assertEquals(14, Preferences.load().getEditorFontSize());
    }

    @Test
    public void recentFilesAreNewestFirstWithoutDuplicatesAndCapped() {
        for (int i = 0; i < 12; i++) Preferences.addRecentFile(new File("/tmp/f" + i));
        Preferences.addRecentFile(new File("/tmp/f5"));
        List<String> recent = Preferences.getRecentFiles();
        assertEquals(10, recent.size());
        assertEquals(new File("/tmp/f5").getAbsolutePath(), recent.get(0));
        assertEquals(new File("/tmp/f11").getAbsolutePath(), recent.get(1));
        assertEquals(1, recent.stream().filter(s -> s.endsWith("f5")).count());

        // A window saving its own settings keeps the list written by another
        Preferences stale = Preferences.load();
        Preferences.addRecentFile(new File("/tmp/new"));
        stale.save();
        Preferences.resetSharedState();
        assertEquals(new File("/tmp/new").getAbsolutePath(), Preferences.getRecentFiles().get(0));

        Preferences.clearRecentFiles();
        Preferences.resetSharedState();
        assertTrue(Preferences.getRecentFiles().isEmpty());
    }

    @Test
    public void theSettingsFileIsPrivateToTheUser() throws Exception {
        Preferences.load().save();
        Path file = home.resolve(".config/glowingcat/ocelotedit-settings.json");
        try {
            assertEquals(java.util.Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                    Files.getPosixFilePermissions(file));
        } catch (UnsupportedOperationException windows) {
            // No POSIX permissions on this file system
        }
    }

    @Test
    public void licenseKeysMatchTheEmailAndTheSalt() {
        Preferences p = new Preferences();
        assertFalse(LicenseDialog.isLicensed(p));
        p.setLicenseEmail("Someone@Example.com ");
        p.setLicenseKey(LicenseDialog.expectedLicenseKey("someone@example.com"));
        assertTrue(LicenseDialog.isLicensed(p));
        p.setLicenseKey("0000000000000000");
        assertFalse(LicenseDialog.isLicensed(p));
        assertEquals(16, LicenseDialog.expectedLicenseKey("x@y.z").length());
    }

    @Test
    public void thePluginsRepoUrlDefaultsToTheNewestRelease() {
        assertEquals("https://github.com/richlesh/OcelotEdit/releases/latest", new Preferences().getPluginsRepoUrl());
        Preferences p = new Preferences();
        p.setPluginsRepoUrl("  https://example.com/my/plugins/  ");
        assertEquals("https://example.com/my/plugins/", p.getPluginsRepoUrl());
        p.setPluginsRepoUrl("   ");
        assertEquals("a blank address means the default", Preferences.DEFAULT_PLUGINS_REPO_URL, p.getPluginsRepoUrl());
        p.setPluginsRepoUrl(null);
        assertEquals(Preferences.DEFAULT_PLUGINS_REPO_URL, p.getPluginsRepoUrl());
    }

    @Test
    public void thePluginTimeLimitDefaultsToTenSecondsStaysInRangeAndIsSaved() throws Exception {
        assertEquals(10, new Preferences().getPluginTimeoutSeconds());
        Preferences p = new Preferences();
        p.setPluginTimeoutSeconds(0);
        assertEquals(1, p.getPluginTimeoutSeconds());
        p.setPluginTimeoutSeconds(100_000);
        assertEquals(3600, p.getPluginTimeoutSeconds());
        p = Preferences.load();
        p.setPluginTimeoutSeconds(90);
        p.save();
        assertEquals(90, Preferences.load().getPluginTimeoutSeconds());
        // A settings file from before the setting existed, or with a broken value, gets the default
        java.nio.file.Path file = ConfigPaths.file("ocelotedit-settings.json", null);
        java.nio.file.Files.writeString(file, "{\"pluginTimeoutSeconds\": -5}");
        assertEquals(10, Preferences.load().getPluginTimeoutSeconds());
        java.nio.file.Files.writeString(file, "{}");
        assertEquals(10, Preferences.load().getPluginTimeoutSeconds());
    }

    @Test
    public void thePluginsRepoUrlIsSavedAndLoaded() {
        Preferences p = Preferences.load();
        p.setPluginsRepoUrl("https://example.com/releases/latest");
        p.save();
        assertEquals("https://example.com/releases/latest", Preferences.load().getPluginsRepoUrl());
    }
}
