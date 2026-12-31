/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Makes plugins on disk for tests. */
public final class PluginFiles {

    private PluginFiles() {}

    public static String manifest(String id, String name, String menu) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"version\":\"1.0.0\",\"script\":\"main.js\",\"menu\":" + menu + "}";
    }

    /** A folder plugin with the given files (path to text). */
    public static File folder(File parent, String dirName, Map<String, String> files) throws IOException {
        File dir = new File(parent, dirName);
        for (Map.Entry<String, String> e : files.entrySet()) {
            File f = new File(dir, e.getKey());
            f.getParentFile().mkdirs();
            Files.writeString(f.toPath(), e.getValue());
        }
        return dir;
    }

    public static Map<String, String> files(String... pathsAndText) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pathsAndText.length; i += 2) m.put(pathsAndText[i], pathsAndText[i + 1]);
        return m;
    }

    /** A ZIP plugin; {@code wrapper} is the folder name that holds everything inside the ZIP, or null for none. */
    public static File zip(File parent, String zipName, String wrapper, Map<String, String> files) throws IOException {
        File zip = new File(parent, zipName);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (Map.Entry<String, String> e : files.entrySet()) {
                out.putNextEntry(new ZipEntry((wrapper == null ? "" : wrapper + "/") + e.getKey()));
                out.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return zip;
    }

    /** A ZIP of an existing folder, with the folder's contents at the top level. */
    public static File zipOf(File dir, File zip) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip));
             java.util.stream.Stream<java.nio.file.Path> walk = Files.walk(dir.toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk::iterator) {
                if (Files.isDirectory(p)) continue;
                out.putNextEntry(new ZipEntry(dir.toPath().relativize(p).toString().replace('\\', '/')));
                out.write(Files.readAllBytes(p));
                out.closeEntry();
            }
        }
        return zip;
    }

    public static File tempDir() throws IOException {
        return Files.createTempDirectory("ocelot-plugins").toFile();
    }
}
