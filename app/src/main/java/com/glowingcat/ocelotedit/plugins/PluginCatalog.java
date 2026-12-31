/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The list of plugins that can be downloaded, and the download itself. The list is a small JSON file,
 * {@code plugins-index.json}, that the release workflow writes next to the plugin ZIP files. Every ZIP is
 * checked against the size and SHA-256 in the list, and against the id it is listed under, before it is used.
 *
 * <p>The place to look is a "plugins repo" address. For GitHub that is the address of the newest release,
 * {@code https://github.com/richlesh/OcelotEdit/releases/latest}, which redirects to the release's own page.
 * The files of a release are downloaded from {@code .../releases/download/<tag>/}. Any other address is
 * taken as the folder that holds the files. In the folder, a {@code plugins/} folder is tried first and then
 * the folder itself (GitHub releases have no folders, so there the files sit next to the installers).
 */
public final class PluginCatalog {

    /** One plugin in the list. */
    public record Entry(String id, String name, String version, String author, String description,
                        String file, long size, String sha256) { }

    public static final String INDEX_FILE = "plugins-index.json";

    /** Where the files of the plugins are looked for, unless the user's settings say otherwise. */
    public static final String DEFAULT_REPO_URL = "https://github.com/richlesh/OcelotEdit/releases/latest";

    /** Most redirects followed from the plugins repo address. */
    static final int MAX_REDIRECTS = 5;

    static final int MAX_INDEX_BYTES = 1024 * 1024;
    static final long MAX_ZIP_BYTES = 5L * 1024 * 1024;
    static final int MAX_ENTRIES = 500;
    private static final Pattern FILE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,150}\\.zip");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final int SCHEMA = 1;

    private final URI start;
    private final boolean followRedirects;
    private final String userAgent;
    /** The folder the files are in, once the start address has been resolved. */
    private URI folder;
    /** The folder the list was found in, so that downloads come from the same place. */
    private URI indexFolder;

    private PluginCatalog(URI start, boolean followRedirects, String userAgent) {
        this.start = start;
        this.followRedirects = followRedirects;
        this.userAgent = userAgent;
        if (!followRedirects) this.folder = start;
    }

    /**
     * A catalog whose files are in a known folder, such as a web server's folder of plugins.
     *
     * @param base      the folder, as an address. It must be https, except for the loopback address, which tests use.
     * @param userAgent what to call this program in requests
     */
    public PluginCatalog(String base, String userAgent) {
        this(check(URI.create(base.endsWith("/") ? base : base + "/")), false, userAgent);
    }

    /**
     * A catalog that starts from a plugins repo address, which may redirect (as GitHub's {@code releases/latest}
     * does) to the release that holds the files. The address is looked up when the list is fetched.
     *
     * @throws IllegalArgumentException if the address is not https (or loopback http)
     */
    public static PluginCatalog forRepo(String repoUrl, String userAgent) {
        URI uri;
        try {
            uri = URI.create(repoUrl.trim());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("The plugins repo address is not a valid address: " + repoUrl);
        }
        return new PluginCatalog(check(uri), true, userAgent);
    }

    /** Only https is accepted, and http only for the computer's own loopback address (for tests). */
    private static URI check(URI uri) {
        boolean loopback = "127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()) || "[::1]".equals(uri.getHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !("http".equalsIgnoreCase(uri.getScheme()) && loopback)) {
            throw new IllegalArgumentException("The plugins repo address must start with https://: " + uri);
        }
        return uri;
    }

    /** The address the catalog was made from. */
    public URI base() { return start; }

    /** The folder the files are in; null until a repo address has been looked up. */
    public URI folder() { return folder; }

    // ================================================================ the list

    /** Downloads and reads the list. Entries that are not valid are left out. */
    public List<Entry> fetch() throws PluginException {
        URI where = resolveFolder();
        NotFound missing = null;
        // A plugins/ folder first, then the folder itself
        for (URI candidate : new URI[]{where.resolve("plugins/"), where}) {
            try {
                byte[] body = get(candidate.resolve(INDEX_FILE), MAX_INDEX_BYTES, "the list of plugins");
                List<Entry> entries = parse(new String(body, java.nio.charset.StandardCharsets.UTF_8));
                indexFolder = candidate;
                return entries;
            } catch (NotFound e) {
                missing = e;
            }
        }
        throw missing;
    }

    /** A 404, which means "try the next place" and not "something is wrong". */
    private static final class NotFound extends PluginException {
        NotFound(String message) {
            super(message);
        }
    }

    /**
     * The folder the files are in. For a plugins repo address that is worked out by following its redirects:
     * GitHub's {@code .../releases/latest} goes to {@code .../releases/tag/<tag>}, whose files are in
     * {@code .../releases/download/<tag>/}. An address that does not redirect is taken as the folder.
     */
    synchronized URI resolveFolder() throws PluginException {
        if (folder != null) return folder;
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        URI uri = start;
        for (int hop = 0; ; hop++) {
            if (hop > MAX_REDIRECTS) throw new PluginException("The plugins repo address redirects too many times.");
            try {
                check(uri);
            } catch (IllegalArgumentException e) {
                throw new PluginException(e.getMessage());
            }
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).header("User-Agent", userAgent).GET().build();
            HttpResponse<Void> response;
            try {
                response = client.send(request, HttpResponse.BodyHandlers.discarding());
            } catch (IOException e) {
                throw new PluginException("Cannot reach " + uri.getHost() + " to find the plugins. Check your internet connection.", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new PluginException("Cancelled");
            }
            int status = response.statusCode();
            String location = response.headers().firstValue("Location").orElse(null);
            if (status >= 300 && status < 400 && location != null) {
                uri = uri.resolve(location);
                continue;
            }
            break;
        }
        folder = toFolder(uri);
        return folder;
    }

    /** {@code /owner/repo/releases/tag/1.2.0} is a GitHub release page; its files are in {@code /owner/repo/releases/download/1.2.0/}. */
    static URI toFolder(URI uri) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*)/releases/tag/([^/]+)/?$").matcher(path);
        String folderPath = m.matches() ? m.group(1) + "/releases/download/" + m.group(2) + "/" : (path.endsWith("/") ? path : path + "/");
        return URI.create(uri.getScheme() + "://" + uri.getRawAuthority() + folderPath);
    }

    static List<Entry> parse(String json) throws PluginException {
        JsonObject root;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) throw new PluginException("The list of plugins is not in the form OcelotEdit expects.");
            root = e.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new PluginException("The list of plugins is damaged.");
        }
        int schema = root.has("schema") && root.get("schema").isJsonPrimitive() ? root.get("schema").getAsInt() : 0;
        if (schema > SCHEMA) throw new PluginException("The list of plugins is for a newer version of OcelotEdit. Please update OcelotEdit.");
        if (schema != SCHEMA || !root.has("plugins") || !root.get("plugins").isJsonArray()) {
            throw new PluginException("The list of plugins is not in the form OcelotEdit expects.");
        }
        JsonArray array = root.getAsJsonArray("plugins");
        List<Entry> out = new ArrayList<>();
        for (JsonElement item : array) {
            if (out.size() >= MAX_ENTRIES) break;
            Entry entry = entry(item);
            if (entry != null) out.add(entry);
        }
        return out;
    }

    /** One entry, or null if it has anything wrong with it. */
    private static Entry entry(JsonElement item) {
        try {
            JsonObject o = item.getAsJsonObject();
            String id = text(o, "id", 100);
            String name = text(o, "name", 100);
            String file = text(o, "file", 200);
            String sha = text(o, "sha256", 64).toLowerCase(Locale.ROOT);
            long size = o.get("size").getAsLong();
            if (!PluginManifest.isValidId(id) || name.isEmpty() || !FILE.matcher(file).matches() || !SHA256.matcher(sha).matches()
                    || size <= 0 || size > MAX_ZIP_BYTES) {
                return null;
            }
            return new Entry(id, name, optional(o, "version", 50), optional(o, "author", 200), optional(o, "description", 2000), file, size, sha);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject o, String key, int max) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(key);
        String s = e.getAsString().trim();
        if (s.length() > max) throw new IllegalArgumentException(key);
        return s;
    }

    private static String optional(JsonObject o, String key, int max) {
        return o.has(key) && !o.get(key).isJsonNull() ? text(o, key, max) : "";
    }

    // ================================================================ a download

    /**
     * Downloads a plugin's ZIP into {@code dir} and checks it. The file is deleted if anything is wrong with it.
     *
     * @return the downloaded file
     */
    public File download(Entry entry, File dir) throws PluginException {
        File target = new File(dir, entry.file());
        try {
            byte[] data = get(downloadFolder().resolve(entry.file()), (int) Math.min(MAX_ZIP_BYTES, entry.size() + 1), entry.name());
            if (data.length != entry.size()) throw new PluginException(entry.name() + " was not downloaded completely.");
            if (!sha256(data).equalsIgnoreCase(entry.sha256())) {
                throw new PluginException(entry.name() + " does not match the list (its checksum is different), so it was not installed.");
            }
            Files.write(target.toPath(), data);
            PluginRegistry.Plugin p = PluginRegistry.load(target);
            if (!p.isUsable()) throw new PluginException(entry.name() + " cannot be used: " + p.error());
            if (!p.manifest().id().equals(entry.id())) {
                throw new PluginException(entry.name() + " is not the plugin the list says it is, so it was not installed.");
            }
            return target;
        } catch (PluginException e) {
            target.delete();
            throw e;
        } catch (IOException e) {
            target.delete();
            throw new PluginException("Cannot save " + entry.name() + ": " + e.getMessage());
        }
    }

    /** Where the files are: the folder the list came from, or else the resolved folder. */
    private URI downloadFolder() throws PluginException {
        return indexFolder != null ? indexFolder : resolveFolder();
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Reads an address into memory, refusing more than {@code limit} bytes. */
    private byte[] get(URI uri, int limit, String what) throws PluginException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", userAgent)
                .GET()
                .build();
        try {
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                if (response.statusCode() == 404) throw new NotFound("Cannot find " + what + " online yet.");
                if (response.statusCode() != 200) throw new PluginException("Cannot get " + what + ": the server answered " + response.statusCode() + ".");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > limit) throw new PluginException(what + " is larger than expected, so it was not used.");
                }
                return out.toByteArray();
            }
        } catch (IOException e) {
            throw new PluginException("Cannot reach " + uri.getHost() + " to get " + what + ". Check your internet connection.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PluginException("Cancelled");
        }
    }
}
