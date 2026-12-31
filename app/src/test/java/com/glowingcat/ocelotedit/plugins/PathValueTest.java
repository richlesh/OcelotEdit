/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** What a plugin is told about a file or folder the user picked. */
public class PathValueTest {

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> entries(Map<String, Object> v) {
        return (List<Map<String, Object>>) v.get("entries");
    }

    @Test
    public void everyItemHasItsPlainFacts() throws Exception {
        File dir = PluginFiles.tempDir();
        File f = new File(dir, "a.txt");
        Files.writeString(f.toPath(), "12345");
        Map<String, Object> v = PathValue.of(f, "none");
        assertEquals(f.getAbsolutePath(), v.get("path"));
        assertEquals("a.txt", v.get("name"));
        assertEquals(dir.getAbsolutePath(), v.get("parent"));
        assertEquals(false, v.get("directory"));
        assertEquals(5.0, (Double) v.get("size"), 0);
        assertTrue((Double) v.get("modified") > 0);
        assertFalse("nothing more than was asked for", v.containsKey("text") || v.containsKey("entries"));

        Map<String, Object> d = PathValue.of(dir, "none");
        assertEquals(true, d.get("directory"));
        assertEquals(0.0, (Double) d.get("size"), 0);
    }

    @Test
    public void textIsReadOnlyWhenAskedFor() throws Exception {
        File dir = PluginFiles.tempDir();
        File f = new File(dir, "a.txt");
        Files.write(f.toPath(), "one\r\ntwo\rthree\nf\u00fcr \uD83D\uDE00".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> v = PathValue.of(f, "text");
        assertEquals("one\ntwo\nthree\nf\u00fcr \uD83D\uDE00", v.get("text"));
        assertNull(v.get("error"));
        assertFalse(PathValue.of(f, "listing").containsKey("text"));
        assertFalse("a folder has no text", PathValue.of(dir, "text").containsKey("text"));
    }

    @Test
    public void textThatCannotBeReadSaysWhy() throws Exception {
        File dir = PluginFiles.tempDir();
        File bin = new File(dir, "b.bin");
        Files.write(bin.toPath(), new byte[]{'a', 0, 'b'});
        assertNull(PathValue.of(bin, "text").get("text"));
        assertTrue(((String) PathValue.of(bin, "text").get("error")).contains("not a text file"));

        File latin = new File(dir, "l.txt");
        Files.write(latin.toPath(), new byte[]{(byte) 0xE9});
        assertTrue(((String) PathValue.of(latin, "text").get("error")).contains("not UTF-8"));

        File big = new File(dir, "big.txt");
        Files.write(big.toPath(), new byte[PathValue.MAX_TEXT_BYTES + 1]);
        assertTrue(((String) PathValue.of(big, "text").get("error")).contains("larger than 1024 KB"));
        File exact = new File(dir, "exact.txt");
        Files.write(exact.toPath(), "x".repeat(PathValue.MAX_TEXT_BYTES).getBytes(StandardCharsets.UTF_8));
        assertEquals(PathValue.MAX_TEXT_BYTES, ((String) PathValue.of(exact, "text").get("text")).length());
    }

    @Test
    public void aListingIsSortedIgnoringCaseAndMarksFoldersAndHiddenItems() throws Exception {
        File dir = PluginFiles.tempDir();
        Files.writeString(new File(dir, "b.txt").toPath(), "bb");
        Files.writeString(new File(dir, "A.txt").toPath(), "a");
        Files.writeString(new File(dir, ".dot").toPath(), "");
        new File(dir, "Zeta").mkdir();
        Map<String, Object> v = PathValue.of(dir, "listing");
        List<Map<String, Object>> list = entries(v);
        assertEquals(List.of(".dot", "A.txt", "b.txt", "Zeta"), list.stream().map(e -> (String) e.get("name")).toList());
        assertEquals(true, list.get(0).get("hidden"));
        assertEquals(false, list.get(1).get("hidden"));
        assertEquals(false, list.get(1).get("directory"));
        assertEquals(1.0, (Double) list.get(1).get("size"), 0);
        assertEquals(true, list.get(3).get("directory"));
        assertEquals(0.0, (Double) list.get(3).get("size"), 0);
        assertEquals(false, v.get("truncated"));
        assertNull(v.get("error"));
    }

    @Test
    public void aHugeFolderIsCutAndSaysSo() throws Exception {
        File dir = PluginFiles.tempDir();
        for (int i = 0; i < PathValue.MAX_ENTRIES + 5; i++) Files.write(new File(dir, String.format("f%04d", i)).toPath(), new byte[0]);
        Map<String, Object> v = PathValue.of(dir, "listing");
        assertEquals(PathValue.MAX_ENTRIES, entries(v).size());
        assertEquals(true, v.get("truncated"));
    }

    @Test
    public void aFileIsNotListedAndAFolderIsNotRead() throws Exception {
        File dir = PluginFiles.tempDir();
        File f = new File(dir, "a.txt");
        Files.writeString(f.toPath(), "x");
        assertFalse(PathValue.of(f, "listing").containsKey("entries"));
        assertFalse(PathValue.of(dir, "text").containsKey("text"));
    }
}
