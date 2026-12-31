/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * The files of one plugin, read-only: a ZIP file, or a folder of loose files for development. A ZIP is
 * never extracted; a file is read into memory when it is asked for. Paths are relative to the plugin's
 * top level, and anything that would leave it is refused.
 */
public final class PluginPackage {

    public enum Kind { ZIP, FOLDER }

    /** The largest file read from a plugin. */
    public static final int MAX_FILE_BYTES = 1024 * 1024;

    public static final String MANIFEST = "plugin.json";

    private final File location;
    private final Kind kind;
    /** For a ZIP whose files sit in one folder: that folder's name with a slash, else empty. */
    private final String prefix;

    private PluginPackage(File location, Kind kind, String prefix) {
        this.location = location;
        this.kind = kind;
        this.prefix = prefix;
    }

    /** Opens a ZIP file or a folder and checks that it holds a plugin.json. */
    public static PluginPackage open(File location) throws PluginException {
        if (location.isDirectory()) {
            if (!new File(location, MANIFEST).isFile()) throw new PluginException("There is no " + MANIFEST + " in this folder.");
            return new PluginPackage(location, Kind.FOLDER, "");
        }
        if (!location.isFile()) throw new PluginException("Cannot find " + location.getName() + ".");
        try (ZipFile zip = new ZipFile(location)) {
            String prefix = findRoot(zip);
            if (prefix == null) throw new PluginException("The ZIP file has no " + MANIFEST + " at its top level.");
            return new PluginPackage(location, Kind.ZIP, prefix);
        } catch (ZipException e) {
            throw new PluginException(location.getName() + " is not a valid ZIP file.");
        } catch (IOException e) {
            throw new PluginException("Cannot read " + location.getName() + ": " + e.getMessage());
        }
    }

    private static boolean ignored(String name) {
        return name.startsWith("__MACOSX/") || name.endsWith(".DS_Store");
    }

    /** The folder inside the ZIP that holds plugin.json: the top level, or the one folder that holds everything. */
    private static String findRoot(ZipFile zip) {
        Set<String> top = new LinkedHashSet<>();
        boolean hasManifestAtTop = false;
        List<String> names = new ArrayList<>();
        for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
            ZipEntry entry = e.nextElement();
            String name = entry.getName();
            if (entry.isDirectory() || ignored(name)) continue;
            names.add(name);
            int slash = name.indexOf('/');
            if (slash < 0) {
                if (name.equals(MANIFEST)) hasManifestAtTop = true;
                top.add(name);
            } else {
                top.add(name.substring(0, slash + 1));
            }
        }
        if (hasManifestAtTop) return "";
        // A folder that was zipped as a whole has everything inside one top-level folder
        if (top.size() == 1) {
            String dir = top.iterator().next();
            if (dir.endsWith("/") && names.contains(dir + MANIFEST)) return dir;
        }
        return null;
    }

    public File location() { return location; }

    public Kind kind() { return kind; }

    /** A value that changes when the plugin's files change, for caching what was read from a ZIP. */
    public long stamp() {
        return location.lastModified() * 31 + location.length();
    }

    /** Checks a path and returns it in its plain form: forward slashes, no leading slash, no "." or ".." parts. */
    static String clean(String path) throws PluginException {
        if (path == null || path.isBlank()) throw new PluginException("A file name is empty.");
        if (path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.startsWith("/") || path.indexOf('\0') >= 0) {
            throw new PluginException("\"" + path + "\" is not a valid path inside the plugin. Use a relative path with forward slashes.");
        }
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) throw new PluginException("\"" + path + "\" leaves the plugin. Paths may not contain \"..\".");
            parts.add(part);
        }
        if (parts.isEmpty()) throw new PluginException("A file name is empty.");
        return String.join("/", parts);
    }

    public boolean exists(String path) {
        try {
            String p = clean(path);
            if (kind == Kind.FOLDER) return folderFile(p) != null;
            try (ZipFile zip = new ZipFile(location)) {
                ZipEntry e = zip.getEntry(prefix + p);
                return e != null && !e.isDirectory();
            }
        } catch (PluginException | IOException e) {
            return false;
        }
    }

    /** Reads a file as UTF-8 text. */
    public String readText(String path) throws PluginException {
        String p = clean(path);
        try {
            byte[] bytes = kind == Kind.FOLDER ? readFolder(p) : readZip(p);
            String text = new String(bytes, StandardCharsets.UTF_8);
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (IOException e) {
            throw new PluginException("Cannot read " + p + ": " + e.getMessage());
        }
    }

    /**
     * The file inside the folder, or null if it is missing, is not a file, or reaches outside through a link.
     * Real paths are used because File.getCanonicalFile does not resolve symbolic links on Windows.
     */
    private File folderFile(String p) {
        try {
            java.nio.file.Path base = location.toPath().toRealPath();
            java.nio.file.Path f = base.resolve(p).toRealPath();
            if (!f.startsWith(base) || !java.nio.file.Files.isRegularFile(f)) return null;
            return f.toFile();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private byte[] readFolder(String p) throws PluginException, IOException {
        File f = folderFile(p);
        if (f == null) throw new PluginException("The plugin has no file " + p + ".");
        if (f.length() > MAX_FILE_BYTES) throw tooLarge(p);
        return java.nio.file.Files.readAllBytes(f.toPath());
    }

    private byte[] readZip(String p) throws PluginException, IOException {
        try (ZipFile zip = new ZipFile(location)) {
            ZipEntry e = zip.getEntry(prefix + p);
            if (e == null || e.isDirectory()) throw new PluginException("The plugin has no file " + p + ".");
            if (e.getSize() > MAX_FILE_BYTES) throw tooLarge(p);
            // The size in the ZIP can be wrong, so the amount actually read is limited too
            try (InputStream in = zip.getInputStream(e)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_FILE_BYTES) throw tooLarge(p);
                }
                return out.toByteArray();
            }
        }
    }

    private static PluginException tooLarge(String p) {
        return new PluginException(p + " is larger than " + (MAX_FILE_BYTES / 1024) + " KB, the most a plugin file may be.");
    }
}
