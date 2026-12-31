/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.Test;

/** plugins/build.py, which the release workflow runs, and that the app can read what it writes. */
public class BuildScriptTest {

    /** Runs the script with whichever Python is installed; skips the test if there is none. */
    private static String build(File out, String... args) throws Exception {
        for (String python : new String[]{"python3", "python"}) {
            List<String> cmd = new ArrayList<>(List.of(python, new File("../plugins/build.py").getPath(), "--out", out.getPath()));
            cmd.addAll(List.of(args));
            Process p;
            try {
                p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            } catch (java.io.IOException e) {
                continue; // this name is not installed
            }
            String output = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            if (!p.waitFor(60, TimeUnit.SECONDS)) throw new AssertionError("build.py did not finish");
            if (p.exitValue() != 0 && output.contains("was not found")) continue; // Windows' stand-in for Python
            assertEquals(output, 0, p.exitValue());
            return output;
        }
        Assume.assumeTrue("Python is not installed", false);
        return null;
    }

    @Test
    public void theScriptWritesZipsNamedByIdAndAListTheAppCanRead() throws Exception {
        File out = new File(PluginFiles.tempDir(), "dist");
        build(out);

        String json = Files.readString(new File(out, "plugins-index.json").toPath());
        List<PluginCatalog.Entry> entries = PluginCatalog.parse(json);
        assertEquals(List.of("Comments", "Duplicate Lines", "Insert", "Line Numbers", "Line Wrap", "Quotes", "Sort Lines", "Text Case", "Whitespace", "Zap Gremlins"), entries.stream().map(PluginCatalog.Entry::name).toList());

        for (PluginCatalog.Entry e : entries) {
            File zip = new File(out, e.file());
            assertEquals(e.id() + ".zip", e.file());
            assertTrue(zip.isFile());
            byte[] bytes = Files.readAllBytes(zip.toPath());
            assertEquals(e.size(), bytes.length);
            assertEquals(e.sha256(), PluginCatalog.sha256(bytes));

            // What the list says is what the plugin says about itself
            PluginRegistry.Plugin p = PluginRegistry.load(zip);
            assertTrue(p.error(), p.isUsable());
            assertEquals(e.id(), p.manifest().id());
            assertEquals(e.name(), p.manifest().name());
            assertEquals(e.version(), p.manifest().version());
            assertEquals(e.author(), p.manifest().author());
            assertEquals(e.description(), p.manifest().description());
        }
    }

    @Test
    public void buildingTwiceGivesTheSameFiles() throws Exception {
        File a = new File(PluginFiles.tempDir(), "a");
        File b = new File(PluginFiles.tempDir(), "b");
        build(a);
        build(b);
        assertEquals(Files.readString(new File(a, "plugins-index.json").toPath()), Files.readString(new File(b, "plugins-index.json").toPath()));
    }

    @Test
    public void foldersCanBeChosen() throws Exception {
        File out = new File(PluginFiles.tempDir(), "one");
        build(out, "text-case");
        assertEquals(List.of("Text Case"), PluginCatalog.parse(Files.readString(new File(out, "plugins-index.json").toPath())).stream().map(PluginCatalog.Entry::name).toList());
        assertTrue(new File(out, "com.glowingcat.text-case.zip").isFile());
        assertTrue(!new File(out, "com.glowingcat.sort-lines.zip").exists());
    }
}
