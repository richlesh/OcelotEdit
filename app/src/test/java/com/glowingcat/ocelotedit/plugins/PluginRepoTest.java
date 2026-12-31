/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The plugins repo address: following the redirect GitHub's "latest release" address gives, and finding the files. */
public class PluginRepoTest {

    private TestServer server;
    private byte[] zip;
    private PluginCatalog.Entry entry;
    private String index;

    @Before
    public void setUp() throws Exception {
        server = new TestServer();
        File z = PluginFiles.zip(PluginFiles.tempDir(), "p.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"a.b\",\"name\":\"Alpha\",\"version\":\"1.0\",\"script\":\"main.js\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}",
                "main.js", "function f(t) { return t; }"));
        zip = Files.readAllBytes(z.toPath());
        index = "{\"schema\":1,\"plugins\":[{\"id\":\"a.b\",\"name\":\"Alpha\",\"version\":\"1.0\",\"file\":\"a.b.zip\",\"size\":" + zip.length
                + ",\"sha256\":\"" + PluginCatalog.sha256(zip) + "\"}]}";
    }

    @After
    public void tearDown() {
        server.close();
    }

    private PluginCatalog repo(String path) {
        return PluginCatalog.forRepo(server.url(path), "OcelotEdit/test");
    }

    private void publish(String folder) {
        server.file(folder + "plugins-index.json", index);
        server.file(folder + "a.b.zip", zip);
    }

    private static String failure(PluginCatalog c) {
        try {
            c.fetch();
        } catch (PluginException e) {
            return e.getMessage();
        }
        fail("expected a failure");
        return null;
    }

    @Test
    public void githubsLatestAddressIsFollowedToTheReleasesDownloadFolder() throws Exception {
        server.redirect("/richlesh/OcelotEdit/releases/latest", "/richlesh/OcelotEdit/releases/tag/1.2.0");
        publish("/richlesh/OcelotEdit/releases/download/1.2.0/");
        PluginCatalog catalog = repo("/richlesh/OcelotEdit/releases/latest");
        List<PluginCatalog.Entry> list = catalog.fetch();
        assertEquals(1, list.size());
        assertTrue(catalog.folder().toString(), catalog.folder().getPath().equals("/richlesh/OcelotEdit/releases/download/1.2.0/"));

        File dir = PluginFiles.tempDir();
        File file = catalog.download(list.get(0), dir);
        assertEquals(new File(dir, "a.b.zip"), file);
        assertTrue("the redirect and the files were asked for", server.requests.contains("/richlesh/OcelotEdit/releases/latest"));
        assertTrue(server.requests.contains("/richlesh/OcelotEdit/releases/download/1.2.0/a.b.zip"));
    }

    @Test
    public void aRedirectCanBeRelativeAbsoluteOrSeveralInARow() throws Exception {
        server.redirect("/start", server.url("/hop1"));
        server.redirect("/hop1", "/hop2");
        server.redirect("/hop2", "/o/r/releases/tag/v3");
        publish("/o/r/releases/download/v3/");
        assertEquals(1, repo("/start").fetch().size());
    }

    @Test
    public void theAddressIsLookedUpOnceNotOnEveryFetch() throws Exception {
        server.redirect("/o/r/releases/latest", "/o/r/releases/tag/1");
        publish("/o/r/releases/download/1/");
        PluginCatalog catalog = repo("/o/r/releases/latest");
        catalog.fetch();
        catalog.fetch();
        assertEquals(1, server.requests.stream().filter("/o/r/releases/latest"::equals).count());
    }

    @Test
    public void anAddressThatDoesNotRedirectIsTheFolder() throws Exception {
        publish("/plain/");
        assertEquals(1, repo("/plain").fetch().size());
        publish("/slash/");
        assertEquals(1, repo("/slash/").fetch().size());
    }

    @Test
    public void aPluginsFolderIsTriedFirst() throws Exception {
        server.file("/base/plugins-index.json", index.replace("Alpha", "From the folder itself"));
        server.file("/base/plugins/plugins-index.json", index.replace("Alpha", "From the plugins folder"));
        server.file("/base/plugins/a.b.zip", zip);
        PluginCatalog catalog = repo("/base/");
        assertEquals("From the plugins folder", catalog.fetch().get(0).name());
        // and the download comes from the same place
        File file = catalog.download(catalog.fetch().get(0), PluginFiles.tempDir());
        assertTrue(file.isFile());
        assertTrue(server.requests.contains("/base/plugins/a.b.zip"));
        assertFalse(server.requests.contains("/base/a.b.zip"));
    }

    @Test
    public void thenTheFolderItselfIsTried() throws Exception {
        publish("/base/");
        PluginCatalog catalog = repo("/base/");
        assertEquals(1, catalog.fetch().size());
        assertTrue("it asked for plugins/ first", server.requests.indexOf("/base/plugins/plugins-index.json") < server.requests.indexOf("/base/plugins-index.json"));
    }

    @Test
    public void whenNeitherHasTheListTheUserIsToldItIsNotThereYet() {
        assertTrue(failure(repo("/nothing/")).contains("online yet"));
    }

    @Test
    public void aRedirectToAnInsecureAddressIsRefused() {
        server.redirect("/start", "http://example.com/evil/");
        assertTrue(failure(repo("/start")), failure(repo("/start")).contains("https://"));
        server.redirect("/ftp", "ftp://example.com/");
        assertTrue(failure(repo("/ftp")).contains("https://"));
    }

    @Test
    public void aRedirectLoopStops() {
        server.redirect("/a", "/b");
        server.redirect("/b", "/a");
        assertTrue(failure(repo("/a")).contains("too many times"));
    }

    @Test
    public void anUnreachableServerIsExplained() {
        PluginCatalog gone = PluginCatalog.forRepo("http://127.0.0.1:1/x", "OcelotEdit/test");
        assertTrue(failure(gone).contains("internet connection"));
    }

    @Test
    public void theRequestsSayWhoIsAsking() throws Exception {
        server.redirect("/o/r/releases/latest", "/o/r/releases/tag/1");
        publish("/o/r/releases/download/1/");
        repo("/o/r/releases/latest").fetch();
        assertTrue(server.userAgents.stream().allMatch("OcelotEdit/test"::equals));
        assertTrue(server.userAgents.size() >= 3);
    }

    @Test
    public void aBadAddressIsRefusedWhenTheCatalogIsMade() {
        for (String bad : new String[]{"http://example.com/releases/latest", "ftp://example.com/", "not an address", "", "file:///tmp/"}) {
            try {
                PluginCatalog.forRepo(bad, "x");
                fail("accepted " + bad);
            } catch (IllegalArgumentException expected) {
                // fine
            }
        }
        PluginCatalog.forRepo("https://github.com/richlesh/OcelotEdit/releases/latest", "x");
        PluginCatalog.forRepo("  https://example.com/plugins  ", "x");
        assertEquals("https://github.com/richlesh/OcelotEdit/releases/latest", PluginCatalog.DEFAULT_REPO_URL);
    }

    @Test
    public void aReleasePageBecomesItsDownloadFolder() {
        assertEquals("https://github.com/o/r/releases/download/1.2.0/", PluginCatalog.toFolder(URI.create("https://github.com/o/r/releases/tag/1.2.0")).toString());
        assertEquals("https://github.com/o/r/releases/download/v1/", PluginCatalog.toFolder(URI.create("https://github.com/o/r/releases/tag/v1/")).toString());
        assertEquals("https://example.com/a/b/releases/download/x/", PluginCatalog.toFolder(URI.create("https://example.com/a/b/releases/tag/x")).toString());
        assertEquals("https://example.com/plugins/", PluginCatalog.toFolder(URI.create("https://example.com/plugins")).toString());
        assertEquals("https://example.com/plugins/", PluginCatalog.toFolder(URI.create("https://example.com/plugins/")).toString());
        assertEquals("http://127.0.0.1:8000/", PluginCatalog.toFolder(URI.create("http://127.0.0.1:8000")).toString());
    }
}
