/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class PluginCatalogTest {

    private TestServer server;
    private File dir;

    @Before
    public void setUp() throws Exception {
        server = new TestServer();
        dir = PluginFiles.tempDir();
    }

    @After
    public void tearDown() {
        server.close();
    }

    private PluginCatalog catalog(String path) {
        return new PluginCatalog(server.url(path), "OcelotEdit/test");
    }

    private static byte[] zipBytes(String id, String name) throws Exception {
        File zip = PluginFiles.zip(PluginFiles.tempDir(), "p.zip", null, PluginFiles.files(
                "plugin.json", "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"version\":\"2.0\",\"script\":\"main.js\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}",
                "main.js", "function f(t) { return t; }"));
        return Files.readAllBytes(zip.toPath());
    }

    private static String entry(String id, String name, String file, byte[] zip) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"version\":\"2.0\",\"author\":\"Me\",\"description\":\"Does things\","
                + "\"file\":\"" + file + "\",\"size\":" + zip.length + ",\"sha256\":\"" + PluginCatalog.sha256(zip) + "\"}";
    }

    private static String index(String... entries) {
        return "{\"schema\":1,\"plugins\":[" + String.join(",", entries) + "]}";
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

    // ------------------------------------------------------------ the list

    @Test
    public void theListIsDownloadedAndRead() throws Exception {
        byte[] zip = zipBytes("a.b", "Alpha");
        server.file("/p/plugins-index.json", index(entry("a.b", "Alpha", "a.b.zip", zip)));
        List<PluginCatalog.Entry> list = catalog("/p").fetch();
        assertEquals(1, list.size());
        PluginCatalog.Entry e = list.get(0);
        assertEquals("a.b", e.id());
        assertEquals("Alpha", e.name());
        assertEquals("2.0", e.version());
        assertEquals("Me", e.author());
        assertEquals("Does things", e.description());
        assertEquals("a.b.zip", e.file());
        assertEquals(zip.length, e.size());
        assertEquals(List.of("OcelotEdit/test"), server.userAgents.subList(0, 1));
    }

    @Test
    public void theListFollowsRedirectsLikeGitHubsLatestDownloadAddress() throws Exception {
        byte[] zip = zipBytes("a.b", "Alpha");
        server.redirect("/latest/download/plugins-index.json", "/storage/abc/plugins-index.json");
        server.file("/storage/abc/plugins-index.json", index(entry("a.b", "Alpha", "a.b.zip", zip)));
        assertEquals(1, catalog("/latest/download/").fetch().size());
    }

    @Test
    public void entriesThatAreWrongAreLeftOutAndTheRestStay() throws Exception {
        byte[] zip = zipBytes("good.one", "Good");
        String good = entry("good.one", "Good", "good.one.zip", zip);
        String slashInFile = entry("x.y", "Slash", "../evil.zip", zip).replace("../evil.zip", "../evil.zip");
        String notZip = entry("x.y", "Not zip", "x.exe", zip);
        String badId = entry("bad id", "Bad id", "b.zip", zip);
        String noName = entry("n.n", "", "n.zip", zip);
        String badSha = good.replace(PluginCatalog.sha256(zip), "1234").replace("good.one", "other.one");
        String hugeSize = "{\"id\":\"h.h\",\"name\":\"Huge\",\"file\":\"h.zip\",\"size\":99999999999,\"sha256\":\"" + PluginCatalog.sha256(zip) + "\"}";
        String missingSize = "{\"id\":\"m.m\",\"name\":\"M\",\"file\":\"m.zip\",\"sha256\":\"" + PluginCatalog.sha256(zip) + "\"}";
        server.file("/plugins-index.json", index(slashInFile, notZip, badId, noName, badSha, hugeSize, missingSize, "42", "{}", good));
        List<PluginCatalog.Entry> list = catalog("/").fetch();
        assertEquals(List.of("good.one"), list.stream().map(PluginCatalog.Entry::id).toList());
    }

    @Test
    public void optionalFieldsMayBeMissing() throws Exception {
        byte[] zip = zipBytes("a.b", "Alpha");
        server.file("/plugins-index.json", index("{\"id\":\"a.b\",\"name\":\"Alpha\",\"file\":\"a.b.zip\",\"size\":" + zip.length + ",\"sha256\":\"" + PluginCatalog.sha256(zip) + "\"}"));
        PluginCatalog.Entry e = catalog("/").fetch().get(0);
        assertEquals("", e.version());
        assertEquals("", e.author());
        assertEquals("", e.description());
    }

    @Test
    public void aListFromTheFutureAndAMissingOrDamagedListAreExplained() throws Exception {
        server.file("/f/plugins-index.json", "{\"schema\":2,\"plugins\":[]}");
        assertTrue(failure(catalog("/f")).contains("newer version"));
        server.file("/n/plugins-index.json", "{\"plugins\":[]}");
        assertTrue(failure(catalog("/n")).contains("not in the form"));
        server.file("/d/plugins-index.json", "<html>not json");
        assertTrue(failure(catalog("/d")).contains("damaged"));
        server.file("/a/plugins-index.json", "[]");
        assertTrue(failure(catalog("/a")).contains("not in the form"));
        assertTrue(failure(catalog("/missing")).contains("online yet"));
        server.status("/e/plugins-index.json", 500);
        assertTrue(failure(catalog("/e")).contains("500"));
    }

    @Test
    public void anUnreachableServerIsExplained() {
        PluginCatalog gone = new PluginCatalog("http://127.0.0.1:1/", "OcelotEdit/test");
        assertTrue(failure(gone).contains("internet connection"));
    }

    @Test
    public void aHugeListIsRefused() throws Exception {
        server.file("/plugins-index.json", "x".repeat(PluginCatalog.MAX_INDEX_BYTES + 10));
        assertTrue(failure(catalog("/")).contains("larger than expected"));
    }

    @Test
    public void onlyHttpsOrTheLoopbackAddressIsAccepted() {
        new PluginCatalog("https://example.com/plugins", "x");
        new PluginCatalog("http://127.0.0.1:8080/", "x");
        new PluginCatalog("http://localhost:8080/", "x");
        for (String bad : new String[]{"http://example.com/", "ftp://example.com/", "file:///tmp/", "example.com"}) {
            try {
                new PluginCatalog(bad, "x");
                fail("accepted " + bad);
            } catch (IllegalArgumentException expected) {
                // fine
            }
        }
        assertEquals("https://example.com/plugins/", new PluginCatalog("https://example.com/plugins", "x").base().toString());
    }

    // ------------------------------------------------------------ downloading

    private PluginCatalog.Entry listed(byte[] zip, String id, String name) throws Exception {
        server.file("/plugins-index.json", index(entry(id, name, id + ".zip", zip)));
        return catalog("/").fetch().get(0);
    }

    @Test
    public void aPluginIsDownloadedAndChecked() throws Exception {
        byte[] zip = zipBytes("a.b", "Alpha");
        PluginCatalog.Entry e = listed(zip, "a.b", "Alpha");
        server.file("/a.b.zip", zip);
        File file = catalog("/").download(e, dir);
        assertEquals(new File(dir, "a.b.zip"), file);
        assertEquals(PluginCatalog.sha256(zip), PluginCatalog.sha256(Files.readAllBytes(file.toPath())));
    }

    @Test
    public void aDownloadThatDoesNotMatchTheListIsDeleted() throws Exception {
        byte[] zip = zipBytes("a.b", "Alpha");
        PluginCatalog.Entry e = listed(zip, "a.b", "Alpha");

        byte[] tampered = zip.clone();
        tampered[tampered.length / 2] ^= 0x55;
        server.file("/a.b.zip", tampered);
        assertTrue(downloadFailure(e).contains("checksum"));

        server.file("/a.b.zip", java.util.Arrays.copyOf(zip, zip.length - 10));
        assertTrue(downloadFailure(e).contains("completely"));

        server.file("/a.b.zip", new byte[(int) PluginCatalog.MAX_ZIP_BYTES]);
        assertTrue(downloadFailure(e), downloadFailure(e).contains("larger than expected") || downloadFailure(e).contains("completely"));

        server.status("/a.b.zip", 404);
        assertTrue(downloadFailure(e).contains("online yet"));
        assertFalse(new File(dir, "a.b.zip").exists());
    }

    @Test
    public void aZipThatIsNotTheListedPluginIsRefused() throws Exception {
        byte[] other = zipBytes("someone.else", "Other");
        PluginCatalog.Entry e = listed(other, "a.b", "Alpha"); // the list says a.b, the file is someone.else
        server.file("/a.b.zip", other);
        assertTrue(downloadFailure(e).contains("not the plugin the list says"));
        assertFalse(new File(dir, "a.b.zip").exists());

        byte[] notAPlugin = Files.readAllBytes(PluginFiles.zip(PluginFiles.tempDir(), "n.zip", null, PluginFiles.files("readme.txt", "hi")).toPath());
        PluginCatalog.Entry e2 = listed(notAPlugin, "n.n", "Nope");
        server.file("/n.n.zip", notAPlugin);
        assertTrue(downloadFailure(e2).contains("cannot be used"));
    }

    private String downloadFailure(PluginCatalog.Entry e) {
        try {
            catalog("/").download(e, dir);
        } catch (PluginException ex) {
            return ex.getMessage();
        }
        fail("expected a failure");
        return null;
    }
}
