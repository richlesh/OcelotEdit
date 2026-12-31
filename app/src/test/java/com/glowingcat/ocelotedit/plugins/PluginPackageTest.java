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
import java.nio.file.Path;
import org.junit.Test;

public class PluginPackageTest {

    private static final String JSON = PluginFiles.manifest("p", "P", "{\"label\":\"X\",\"function\":\"f\"}");

    private static PluginPackage[] bothKinds(java.util.Map<String, String> files) throws Exception {
        File parent = PluginFiles.tempDir();
        return new PluginPackage[]{
                PluginPackage.open(PluginFiles.folder(parent, "dir", files)),
                PluginPackage.open(PluginFiles.zip(parent, "p.zip", null, files)),
                PluginPackage.open(PluginFiles.zip(parent, "w.zip", "wrapper", files))};
    }

    @Test
    public void filesAreReadFromAFolderAZipAndAZipWithAWrapperFolder() throws Exception {
        for (PluginPackage p : bothKinds(PluginFiles.files("plugin.json", JSON, "main.js", "caf\u00e9", "dialogs/a.json", "{}"))) {
            assertEquals(p.location().getName(), "caf\u00e9", p.readText("main.js"));
            assertEquals("{}", p.readText("dialogs/a.json"));
            assertEquals("{}", p.readText("./dialogs//a.json"));
            assertTrue(p.exists("main.js"));
            assertFalse(p.exists("nope.js"));
            assertFalse(p.exists("dialogs"));
        }
    }

    @Test
    public void aByteOrderMarkIsDropped() throws Exception {
        for (PluginPackage p : bothKinds(PluginFiles.files("plugin.json", JSON, "main.js", "\uFEFFvar a;"))) {
            assertEquals("var a;", p.readText("main.js"));
        }
    }

    @Test
    public void pathsThatLeaveThePluginAreRefused() throws Exception {
        for (PluginPackage p : bothKinds(PluginFiles.files("plugin.json", JSON, "main.js", ""))) {
            for (String bad : new String[]{"../x", "a/../../x", "/etc/passwd", "C:/x", "a\\b", "", ".", "a/.."}) {
                try {
                    p.readText(bad);
                    fail("accepted " + bad);
                } catch (PluginException expected) {
                    // fine
                }
                assertFalse(bad, p.exists(bad));
            }
        }
    }

    @Test
    public void aLinkOutOfAFolderIsNotFollowed() throws Exception {
        File parent = PluginFiles.tempDir();
        File secret = new File(parent, "secret.txt");
        Files.writeString(secret.toPath(), "secret");
        File dir = PluginFiles.folder(parent, "dir", PluginFiles.files("plugin.json", JSON, "main.js", ""));
        try {
            Files.createSymbolicLink(new File(dir, "leak.txt").toPath(), Path.of(secret.getPath()));
        } catch (UnsupportedOperationException | java.io.IOException e) {
            return; // no symbolic links here (for example, Windows without the right)
        }
        PluginPackage p = PluginPackage.open(dir);
        assertFalse(p.exists("leak.txt"));
        try {
            p.readText("leak.txt");
            fail();
        } catch (PluginException expected) {
            // fine
        }
    }

    @Test
    public void aLargeFileIsRefused() throws Exception {
        String big = "x".repeat(PluginPackage.MAX_FILE_BYTES + 1);
        for (PluginPackage p : bothKinds(PluginFiles.files("plugin.json", JSON, "main.js", big))) {
            try {
                p.readText("main.js");
                fail();
            } catch (PluginException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("larger than"));
            }
        }
    }

    @Test
    public void thingsThatAreNotPluginsAreRefused() throws Exception {
        File parent = PluginFiles.tempDir();
        try {
            PluginPackage.open(PluginFiles.zip(parent, "n.zip", null, PluginFiles.files("main.js", "")));
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("plugin.json"));
        }
        try {
            PluginPackage.open(PluginFiles.zip(parent, "two.zip", null, PluginFiles.files("a/plugin.json", JSON, "b/x.js", "")));
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("plugin.json"));
        }
        try {
            PluginPackage.open(new File(parent, "none"));
            fail();
        } catch (PluginException expected) {
            // fine
        }
        File empty = new File(parent, "empty");
        empty.mkdirs();
        try {
            PluginPackage.open(empty);
            fail();
        } catch (PluginException e) {
            assertTrue(e.getMessage().contains("plugin.json"));
        }
    }

    @Test
    public void macFilesInAZipAreIgnored() throws Exception {
        File zip = PluginFiles.zip(PluginFiles.tempDir(), "m.zip", null, PluginFiles.files(
                "__MACOSX/._plugin.json", "junk", ".DS_Store", "junk", "plugin.json", JSON, "main.js", ""));
        assertEquals("", PluginPackage.open(zip).readText("main.js"));
        File wrapped = PluginFiles.zip(PluginFiles.tempDir(), "mw.zip", null, PluginFiles.files(
                "__MACOSX/dir/._plugin.json", "junk", "dir/plugin.json", JSON, "dir/main.js", "ok"));
        assertEquals("ok", PluginPackage.open(wrapped).readText("main.js"));
    }
}
