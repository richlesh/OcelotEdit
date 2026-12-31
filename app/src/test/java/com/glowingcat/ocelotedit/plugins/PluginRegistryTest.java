/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;

public class PluginRegistryTest {

    private File dir;
    private File elsewhere;
    private PluginRegistry registry;

    private static final String CMD = "{\"label\":\"Run\",\"function\":\"f\"}";

    @Before
    public void setUp() throws Exception {
        dir = new File(PluginFiles.tempDir(), "plugins");
        elsewhere = PluginFiles.tempDir();
        registry = new PluginRegistry(dir);
    }

    private static Map<String, String> plugin(String id, String name, String menu) {
        return PluginFiles.files("plugin.json", PluginFiles.manifest(id, name, menu), "main.js", "function f(t) { return t; }");
    }

    @Test
    public void aMissingFolderHasNoPlugins() {
        assertTrue(registry.refresh().isEmpty());
        assertTrue(PluginRegistry.defaultDir().getPath().endsWith(String.join(File.separator, ".config", "glowingcat", "ocelotedit", "plugins")));
    }

    @Test
    public void zipsAndFoldersAreFoundByName() throws Exception {
        dir.mkdirs();
        PluginFiles.zip(dir, "b.zip", null, plugin("b", "Bravo", CMD));
        PluginFiles.folder(dir, "alpha-dir", plugin("a", "Alpha", CMD));
        PluginFiles.zip(dir, "c.zip", "wrapped", plugin("c", "Charlie", CMD));
        List<PluginRegistry.Plugin> list = registry.refresh();
        assertEquals(3, list.size());
        assertEquals("Alpha", list.get(0).displayName());
        assertTrue(list.get(0).isFolder());
        assertEquals("Bravo", list.get(1).displayName());
        assertEquals("Charlie", list.get(2).displayName());
        assertTrue("a ZIP of a whole folder works too", list.get(2).isUsable());
        for (PluginRegistry.Plugin p : list) assertTrue(p.error(), p.isUsable());
    }

    @Test
    public void thingsThatAreNotPluginsAreIgnored() throws Exception {
        dir.mkdirs();
        Files.writeString(new File(dir, "notes.txt").toPath(), "x");
        Files.writeString(new File(dir, ".hidden.zip").toPath(), "x");
        new File(dir, "emptydir").mkdirs();
        new File(dir, "__MACOSX").mkdirs();
        assertTrue(registry.refresh().isEmpty());
    }

    @Test
    public void aBrokenPluginStaysInTheListWithItsReason() throws Exception {
        dir.mkdirs();
        PluginFiles.zip(dir, "broken.zip", null, PluginFiles.files("plugin.json", "{not json"));
        Files.writeString(new File(dir, "notzip.zip").toPath(), "this is not a zip");
        PluginFiles.folder(dir, "nomenu", PluginFiles.files("plugin.json", "{\"id\":\"n\",\"name\":\"N\",\"script\":\"main.js\"}"));
        PluginFiles.folder(dir, "noscript", PluginFiles.files("plugin.json", PluginFiles.manifest("s", "S", CMD)));
        PluginFiles.folder(dir, "nodialog", PluginFiles.files("plugin.json", PluginFiles.manifest("d", "D",
                "{\"label\":\"X\",\"function\":\"f\",\"dialog\":\"d.json\"}"), "main.js", ""));
        PluginFiles.folder(dir, "baddialog", PluginFiles.files("plugin.json", PluginFiles.manifest("e", "E",
                "{\"label\":\"X\",\"function\":\"f\",\"dialog\":\"d.json\"}"), "main.js", "", "d.json", "{\"fields\":[{\"type\":\"nope\",\"id\":\"a\"}]}"));
        List<PluginRegistry.Plugin> list = registry.refresh();
        assertEquals(6, list.size());
        for (PluginRegistry.Plugin p : list) {
            assertFalse(p.location().getName(), p.isUsable());
            assertNotNull(p.error());
        }
        String all = list.toString();
        assertTrue(all.contains("not valid JSON") && all.contains("not a valid ZIP") && all.contains("\"menu\"") && all.contains("main.js is missing")
                && all.contains("dialog file d.json is missing") && all.contains("unknown type"));
    }

    @Test
    public void aRepeatedIdIsAnErrorForTheSecondPlugin() throws Exception {
        dir.mkdirs();
        PluginFiles.zip(dir, "a.zip", null, plugin("same", "First", CMD));
        PluginFiles.zip(dir, "b.zip", null, plugin("same", "Second", CMD));
        List<PluginRegistry.Plugin> list = registry.refresh();
        assertEquals(2, list.size());
        assertEquals(1, list.stream().filter(PluginRegistry.Plugin::isUsable).count());
        assertTrue(list.stream().filter(p -> !p.isUsable()).findFirst().get().error().contains("same"));
    }

    @Test
    public void aChangedZipIsReadAgain() throws Exception {
        dir.mkdirs();
        File zip = PluginFiles.zip(dir, "a.zip", null, plugin("a", "Old Name", CMD));
        assertEquals("Old Name", registry.refresh().get(0).displayName());
        Thread.sleep(20);
        PluginFiles.zip(dir, "a.zip", null, plugin("a", "A Much Newer Name", CMD));
        zip.setLastModified(System.currentTimeMillis() + 5000);
        assertEquals("A Much Newer Name", registry.refresh().get(0).displayName());
    }

    @Test
    public void installingCopiesTheZipAsItsId() throws Exception {
        File zip = PluginFiles.zip(elsewhere, "my download (1).zip", null, plugin("com.x.thing", "Thing", CMD));
        PluginRegistry.Plugin p = registry.install(zip, existing -> unexpected("nothing to replace"));
        assertNotNull(p);
        assertTrue(p.isUsable());
        assertEquals(new File(dir, "com.x.thing.zip"), p.location());
        assertTrue(zip.isFile());
        assertEquals(1, registry.refresh().size());
        assertEquals(zip.length(), p.location().length());
    }

    private static boolean unexpected(String message) {
        fail(message);
        return false;
    }

    @Test
    public void installingAgainAsksBeforeReplacingAndDecliningChangesNothing() throws Exception {
        registry.install(PluginFiles.zip(elsewhere, "one.zip", null, plugin("x", "Version One", CMD)), p -> unexpected("first install"));
        File newer = PluginFiles.zip(elsewhere, "two.zip", null, plugin("x", "Version Two", CMD));
        AtomicInteger asked = new AtomicInteger();
        assertNull(registry.install(newer, p -> {
            asked.incrementAndGet();
            assertEquals("Version One", p.displayName());
            return false;
        }));
        assertEquals(1, asked.get());
        assertEquals("Version One", registry.refresh().get(0).displayName());

        assertNotNull(registry.install(newer, p -> true));
        List<PluginRegistry.Plugin> list = registry.refresh();
        assertEquals(1, list.size());
        assertEquals("Version Two", list.get(0).displayName());
    }

    @Test
    public void replacingRemovesAnOlderCopyUnderAnotherFileName() throws Exception {
        dir.mkdirs();
        File old = PluginFiles.zip(dir, "hand-copied.zip", null, plugin("x", "Old", CMD));
        registry.install(PluginFiles.zip(elsewhere, "n.zip", null, plugin("x", "New", CMD)), p -> true);
        assertFalse(old.exists());
        assertEquals(1, registry.refresh().size());
    }

    @Test
    public void aBrokenOrWrongFileIsNotInstalled() throws Exception {
        File broken = PluginFiles.zip(elsewhere, "b.zip", null, PluginFiles.files("plugin.json", "{}"));
        try {
            registry.install(broken, p -> true);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("b.zip"));
        }
        File text = new File(elsewhere, "x.txt");
        Files.writeString(text.toPath(), "x");
        try {
            registry.install(text, p -> true);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("ZIP"));
        }
        assertFalse(dir.exists() && dir.list().length > 0);
    }

    @Test
    public void aDevelopmentFolderWithTheSameIdBlocksAnInstall() throws Exception {
        dir.mkdirs();
        PluginFiles.folder(dir, "dev", plugin("x", "Dev", CMD));
        try {
            registry.install(PluginFiles.zip(elsewhere, "n.zip", null, plugin("x", "New", CMD)), p -> true);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("dev"));
        }
    }

    @Test
    public void uninstallingDeletesAZipButNeverAFolder() throws Exception {
        dir.mkdirs();
        PluginFiles.zip(dir, "z.zip", null, plugin("z", "Zed", CMD));
        PluginFiles.folder(dir, "dev", plugin("d", "Dev", CMD));
        List<PluginRegistry.Plugin> list = registry.refresh();
        PluginRegistry.Plugin folder = list.stream().filter(PluginRegistry.Plugin::isFolder).findFirst().get();
        PluginRegistry.Plugin zip = list.stream().filter(p -> !p.isFolder()).findFirst().get();
        try {
            registry.uninstall(folder);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("file manager"));
        }
        assertTrue(folder.location().isDirectory());
        registry.uninstall(zip);
        assertFalse(zip.location().exists());
        assertEquals(1, registry.refresh().size());
    }
}
