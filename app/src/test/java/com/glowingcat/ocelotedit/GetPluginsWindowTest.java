/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.glowingcat.ocelotedit.plugins.PluginCatalog;
import com.glowingcat.ocelotedit.plugins.PluginFiles;
import com.glowingcat.ocelotedit.plugins.PluginJob;
import com.glowingcat.ocelotedit.plugins.TestServer;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Plugins > Manage Plugins > Get Plugins, against a small web server standing in for GitHub. */
public class GetPluginsWindowTest extends WindowTestBase {

    /** Where the files of the "latest release" are, as GitHub lays them out. */
    private static final String RELEASE = "/richlesh/OcelotEdit/releases/download/1.2.0/";
    private static final String LATEST = "/richlesh/OcelotEdit/releases/latest";

    private TestServer server;
    private File pluginsDir;
    private final List<String> ids = new ArrayList<>();
    private final List<String> entries = new ArrayList<>();

    @Before
    public void setUpServer() throws Exception {
        PluginJob.synchronous = true;
        server = new TestServer();
        pluginsDir = new File(home.toFile(), ".config/glowingcat/ocelotedit/plugins");
        server.redirect(LATEST, "/richlesh/OcelotEdit/releases/tag/1.2.0");
        useRepo(server.url(LATEST));
        File zips = PluginFiles.tempDir();
        add(zips, "sort-lines", "Sort Lines", "1.0.0");
        add(zips, "text-case", "Text Case", "1.1.0");
        add(zips, "line-wrap", "Line Wrap", "1.0.0");
        publish();
    }

    @After
    public void tearDownServer() {
        server.close();
        PluginJob.synchronous = false;
    }

    /** Sets the Plugins repo URL in the settings, as the Settings dialog does. Windows opened afterwards use it. */
    private static void useRepo(String url) {
        Preferences p = Preferences.load();
        p.setPluginsRepoUrl(url);
        p.save();
    }

    /** Puts one of the example plugins on the server and in the list. */
    private void add(File zips, String folder, String name, String version) throws Exception {
        File zip = PluginFiles.zipOf(new File("../plugins/" + folder), new File(zips, folder + ".zip"));
        byte[] bytes = Files.readAllBytes(zip.toPath());
        String id = "com.glowingcat." + folder;
        ids.add(id);
        server.file(RELEASE + id + ".zip", bytes);
        entries.add("{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"version\":\"" + version + "\",\"author\":\"Glowing Cat Software\",\"description\":\"About " + name
                + "\",\"file\":\"" + id + ".zip\",\"size\":" + bytes.length + ",\"sha256\":\"" + sha(bytes) + "\"}");
    }

    private void publish() {
        server.file(RELEASE + "plugins-index.json", "{\"schema\":1,\"plugins\":[" + String.join(",", entries) + "]}");
    }

    private static String sha(byte[] data) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
    }

    private GetPluginsDialog open(OcelotWindow w) throws Exception {
        click(w, "Plugins", "Manage Plugins...");
        ManagePluginsDialog manage = w.pluginsDialog();
        onEdt(() -> { manage.openGetPlugins(); return null; });
        GetPluginsDialog get = manage.getPluginsDialog();
        assertNotNull(get);
        return get;
    }

    @Test
    public void theButtonOpensTheListWithWhatIsAvailable() throws Exception {
        OcelotWindow w = newWindow();
        GetPluginsDialog get = open(w);
        assertEquals(3, (int) onEdt(get::rowCount));
        assertEquals("Sort Lines", onEdt(() -> get.cell(0, 0)));
        assertEquals("1.0.0", onEdt(() -> get.cell(0, 1)));
        assertEquals("Glowing Cat Software", onEdt(() -> get.cell(0, 2)));
        assertEquals("", onEdt(() -> get.cell(0, 3)));
        assertTrue(onEdt(get::statusText), onEdt(get::statusText).contains("3 plugins available"));
        assertFalse("nothing is selected yet", onEdt(get::isInstallEnabled));
        assertEquals("OcelotEdit/" + AppVersion.get(), server.userAgents.get(0));
    }

    @Test
    public void selectingShowsTheDescriptionAndEnablesInstall() throws Exception {
        GetPluginsDialog get = open(newWindow());
        onEdt(() -> { get.select(1); return null; });
        assertTrue(onEdt(get::detailText).contains("About Text Case"));
        assertTrue(onEdt(get::detailText).contains("by Glowing Cat Software"));
        assertTrue(onEdt(get::isInstallEnabled));
    }

    @Test
    public void selectedPluginsAreDownloadedInstalledAndMarked() throws Exception {
        OcelotWindow w = newWindow();
        GetPluginsDialog get = open(w);
        onEdt(() -> { get.select(0, 2); get.installSelected(); return null; });
        // Rows are in the order of the list: Sort Lines, Text Case, Line Wrap
        assertTrue(new File(pluginsDir, "com.glowingcat.sort-lines.zip").isFile());
        assertTrue(new File(pluginsDir, "com.glowingcat.line-wrap.zip").isFile());
        assertFalse(new File(pluginsDir, "com.glowingcat.text-case.zip").exists());
        assertEquals("Installed", onEdt(() -> get.cell(0, 3)));
        assertEquals("", onEdt(() -> get.cell(1, 3)));
        assertEquals("Installed", onEdt(() -> get.cell(2, 3)));
        assertTrue(onEdt(get::statusText), onEdt(get::statusText).startsWith("Installed"));
        assertEquals("the Manage Plugins list is up to date", 2, (int) onEdt(() -> w.pluginsDialog().pluginCount()));
        assertFalse("already installed ones cannot be chosen again", onEdt(() -> { get.select(0); return get.isInstallEnabled(); }));
        assertEquals("downloads leave nothing behind", List.of(), java.util.Arrays.asList(pluginsDir.list((d, n) -> !n.endsWith(".zip"))));
    }

    @Test
    public void anOlderInstalledCopyIsOfferedAnUpdate() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.zip(pluginsDir, "old.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"com.glowingcat.text-case\",\"name\":\"Text Case\",\"version\":\"0.9\",\"script\":\"main.js\",\"menu\":{\"label\":\"Old\",\"function\":\"f\"}}",
                "main.js", "function f(t){return t;}"));
        OcelotWindow w = newWindow();
        GetPluginsDialog get = open(w);
        assertEquals("Update from 0.9", onEdt(() -> get.cell(1, 3)));
        onEdt(() -> { get.select(1); return null; });
        assertTrue(onEdt(get::isInstallEnabled));
        onEdt(() -> { get.installSelected(); return null; });
        assertEquals("Installed", onEdt(() -> get.cell(1, 3)));
        assertEquals("one copy, the new one", 1, pluginsDir.list((d, n) -> n.endsWith(".zip")).length);
        assertTrue(onEdt(() -> w.pluginsDialog().detailText()).contains("1.1.0"));
    }

    @Test
    public void aNewerInstalledCopyIsLeftAlone() throws Exception {
        pluginsDir.mkdirs();
        PluginFiles.zip(pluginsDir, "new.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"com.glowingcat.text-case\",\"name\":\"Text Case\",\"version\":\"7.0\",\"script\":\"main.js\",\"menu\":{\"label\":\"New\",\"function\":\"f\"}}",
                "main.js", "function f(t){return t;}"));
        GetPluginsDialog get = open(newWindow());
        assertEquals("Installed (7.0)", onEdt(() -> get.cell(1, 3)));
        assertFalse(onEdt(() -> { get.select(1); return get.isInstallEnabled(); }));
    }

    @Test
    public void oneBadDownloadDoesNotStopTheOthers() throws Exception {
        byte[] tampered = Files.readAllBytes(PluginFiles.zipOf(new File("../plugins/text-case"), new File(PluginFiles.tempDir(), "t.zip")).toPath());
        tampered[tampered.length / 2] ^= 0x55;
        server.file(RELEASE + "com.glowingcat.text-case.zip", tampered);
        GetPluginsDialog get = open(newWindow());
        onEdt(() -> { get.select(0, 1, 2); get.installSelected(); return null; });
        assertTrue(new File(pluginsDir, "com.glowingcat.sort-lines.zip").isFile());
        assertTrue(new File(pluginsDir, "com.glowingcat.line-wrap.zip").isFile());
        assertFalse(new File(pluginsDir, "com.glowingcat.text-case.zip").exists());
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("Text Case") && prompts.errors.get(0).contains("checksum"));
        assertEquals("", onEdt(() -> get.cell(1, 3)));
    }

    @Test
    public void aMissingListIsExplainedAndRefreshTriesAgain() throws Exception {
        server.close();
        server = new TestServer();
        server.redirect(LATEST, "/richlesh/OcelotEdit/releases/tag/1.2.0");
        useRepo(server.url(LATEST));
        GetPluginsDialog get = open(newWindow());
        assertEquals(0, (int) onEdt(get::rowCount));
        assertTrue(onEdt(get::statusText), onEdt(get::statusText).contains("online yet"));
        assertFalse(onEdt(get::isInstallEnabled));

        // The list appears on the server; Refresh finds it
        File zips = PluginFiles.tempDir();
        entries.clear();
        add(zips, "line-wrap", "Line Wrap", "1.0.0");
        publish();
        onEdt(() -> { get.load(); return null; });
        assertEquals(1, (int) onEdt(get::rowCount));
    }

    @Test
    public void theSettingsAddressIsFollowedLikeGitHubsLatestRelease() throws Exception {
        GetPluginsDialog get = open(newWindow());
        assertEquals(3, (int) onEdt(get::rowCount));
        assertTrue("the redirect was followed", server.requests.contains(LATEST));
        assertTrue(server.requests.contains(RELEASE + "plugins-index.json"));
        assertTrue("a plugins folder was tried first", server.requests.contains(RELEASE + "plugins/plugins-index.json"));
    }

    @Test
    public void aDifferentAddressInTheSettingsIsUsedTheNextTimeTheButtonIsPressed() throws Exception {
        TestServer other = new TestServer();
        try {
            other.file("/mine/plugins/plugins-index.json", "{\"schema\":1,\"plugins\":[]}");
            OcelotWindow w = newWindow();
            assertEquals(3, (int) onEdt(open(w)::rowCount));

            // Settings are saved and every window reads them, as the Settings dialog does
            useRepo(other.url("/mine/"));
            OcelotWindow second = newWindow();
            GetPluginsDialog get = open(second);
            assertEquals("No plugins are available yet.", onEdt(get::statusText));
            assertTrue(other.requests.contains("/mine/plugins/plugins-index.json"));
        } finally {
            other.close();
        }
    }

    @Test
    public void anAddressThatIsNotHttpsIsReportedAndNothingOpens() throws Exception {
        useRepo("http://example.com/releases/latest");
        OcelotWindow w = newWindow();
        click(w, "Plugins", "Manage Plugins...");
        onEdt(() -> { w.pluginsDialog().openGetPlugins(); return null; });
        assertEquals(1, prompts.errors.size());
        assertTrue(prompts.errors.get(0), prompts.errors.get(0).contains("https://") && prompts.errors.get(0).contains("Settings"));
        assertEquals(null, w.pluginsDialog().getPluginsDialog());
        assertTrue("nothing was requested", server.requests.isEmpty());
    }

    @Test
    public void anEmptyAddressMeansTheDefault() throws Exception {
        useRepo("");
        assertEquals(Preferences.DEFAULT_PLUGINS_REPO_URL, Preferences.load().getPluginsRepoUrl());
        assertEquals("https://github.com/richlesh/OcelotEdit/releases/latest", Preferences.DEFAULT_PLUGINS_REPO_URL);
    }

    @Test
    public void anEmptyListSaysSo() throws Exception {
        server.file(RELEASE + "plugins-index.json", "{\"schema\":1,\"plugins\":[]}");
        GetPluginsDialog get = open(newWindow());
        assertEquals(0, (int) onEdt(get::rowCount));
        assertEquals("No plugins are available yet.", onEdt(get::statusText));
    }
}
