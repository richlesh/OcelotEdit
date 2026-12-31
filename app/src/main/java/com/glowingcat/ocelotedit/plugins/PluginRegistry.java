/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The plugins in the plugins folder: ZIP files and folders of loose files. A ZIP is read again only when it
 * changes. A plugin that cannot be loaded stays in the list with the reason, so the user can see and remove it.
 */
public final class PluginRegistry {

    /** A plugin found in the folder. If {@code error} is not null the plugin cannot be used, and manifest may be null. */
    public record Plugin(File location, PluginPackage pkg, PluginManifest manifest, String error) {

        public boolean isUsable() { return error == null && manifest != null; }

        public boolean isFolder() { return location.isDirectory(); }

        public String displayName() { return manifest != null ? manifest.name() : location.getName(); }
    }

    static final int MAX_PLUGINS = 200;

    private final File dir;
    private final Map<String, Object[]> zipCache = new HashMap<>();

    public PluginRegistry(File dir) {
        this.dir = dir;
    }

    /** {@code ~/.config/glowingcat/ocelotedit/plugins}, worked out when asked, so it follows the user's home folder. */
    public static File defaultDir() {
        return new File(new File(new File(new File(System.getProperty("user.home"), ".config"), "glowingcat"), "ocelotedit"), "plugins");
    }

    public File dir() { return dir; }

    /** Reads the folder and returns the plugins, by name. Usable plugins have unique ids; a repeat is listed with an error. */
    public synchronized List<Plugin> refresh() {
        File[] children = dir.listFiles();
        List<Plugin> found = new ArrayList<>();
        if (children != null) {
            Arrays.sort(children, Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT)));
            Set<String> seen = new HashSet<>();
            for (File f : children) {
                if (found.size() >= MAX_PLUGINS) break;
                String name = f.getName();
                if (name.startsWith(".") || name.equals("__MACOSX")) continue;
                Plugin p;
                if (f.isDirectory()) {
                    if (!new File(f, PluginPackage.MANIFEST).isFile()) continue; // not a plugin
                    p = load(f);
                } else if (f.isFile() && name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    p = loadCached(f);
                } else {
                    continue;
                }
                if (p.isUsable() && !seen.add(p.manifest().id())) {
                    p = new Plugin(f, p.pkg(), p.manifest(), "Another plugin with the id \"" + p.manifest().id() + "\" is installed.");
                }
                found.add(p);
            }
            Set<String> present = new HashSet<>();
            for (Plugin p : found) present.add(p.location().getPath());
            zipCache.keySet().retainAll(present);
        }
        found.sort(Comparator.comparing((Plugin p) -> p.displayName().toLowerCase(Locale.ROOT)).thenComparing(p -> p.location().getName()));
        return found;
    }

    private Plugin loadCached(File zip) {
        String key = zip.getPath();
        long stamp = zip.lastModified() * 31 + zip.length();
        Object[] cached = zipCache.get(key);
        if (cached != null && (Long) cached[0] == stamp) return (Plugin) cached[1];
        Plugin p = load(zip);
        zipCache.put(key, new Object[]{stamp, p});
        return p;
    }

    /** Opens a ZIP or folder and checks everything that can be checked without running the script. */
    public static Plugin load(File location) {
        PluginPackage pkg = null;
        try {
            pkg = PluginPackage.open(location);
            PluginManifest m = PluginManifest.parse(pkg.readText(PluginPackage.MANIFEST));
            if (!pkg.exists(m.script())) throw new PluginException("The script " + m.script() + " is missing.");
            for (PluginManifest.Entry command : m.commands()) {
                if (command.dialog() == null) continue;
                if (!pkg.exists(command.dialog())) throw new PluginException("The dialog file " + command.dialog() + " is missing.");
                try {
                    FormSpec.parse(pkg.readText(command.dialog()));
                } catch (PluginException e) {
                    throw new PluginException(command.dialog() + ": " + e.getMessage());
                }
            }
            return new Plugin(location, pkg, m, null);
        } catch (PluginException e) {
            return new Plugin(location, pkg, null, e.getMessage());
        }
    }

    /**
     * Copies a ZIP into the plugins folder as {@code <id>.zip}. If a plugin with the same id is there,
     * {@code confirmReplace} is asked first. Returns the installed plugin, or null if the user declined.
     */
    public synchronized Plugin install(File source, Predicate<Plugin> confirmReplace) throws PluginException {
        if (!source.isFile() || !source.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new PluginException("Choose a plugin ZIP file.");
        }
        Plugin candidate = load(source);
        if (!candidate.isUsable()) throw new PluginException(source.getName() + ": " + candidate.error());
        String id = candidate.manifest().id();
        File target = new File(dir, id + ".zip");
        List<File> replaced = new ArrayList<>();
        for (Plugin existing : refresh()) {
            if (!existing.isUsable() || !existing.manifest().id().equals(id)) continue;
            if (existing.isFolder()) {
                throw new PluginException("The folder " + existing.location().getName() + " in the plugins folder already has the id \""
                        + id + "\". Remove the folder first.");
            }
            if (sameFile(existing.location(), source)) return existing; // it is already installed
            if (!confirmReplace.test(existing)) return null;
            replaced.add(existing.location());
        }
        if (!dir.isDirectory() && !dir.mkdirs()) throw new PluginException("Cannot create the plugins folder " + dir + ".");
        try {
            File temp = File.createTempFile("install-", ".tmp", dir);
            try {
                Files.copy(source.toPath(), temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp.toPath());
            }
            for (File old : replaced) if (!sameFile(old, target)) Files.deleteIfExists(old.toPath());
        } catch (IOException e) {
            throw new PluginException("Cannot install the plugin: " + e.getMessage());
        }
        zipCache.remove(target.getPath());
        return load(target);
    }

    /** Deletes a plugin's ZIP file. A development folder is never deleted. */
    public synchronized void uninstall(Plugin plugin) throws PluginException {
        if (plugin.isFolder()) {
            throw new PluginException(plugin.location().getName() + " is a folder of loose files. Remove it yourself, in the file manager.");
        }
        try {
            Files.deleteIfExists(plugin.location().toPath());
        } catch (IOException e) {
            throw new PluginException("Cannot remove " + plugin.location().getName() + ": " + e.getMessage());
        }
        zipCache.remove(plugin.location().getPath());
    }

    private static boolean sameFile(File a, File b) {
        try {
            return a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (IOException e) {
            return a.getAbsoluteFile().equals(b.getAbsoluteFile());
        }
    }
}
