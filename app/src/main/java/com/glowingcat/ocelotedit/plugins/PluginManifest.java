/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The contents of a plugin's plugin.json: who it is, where its script is, and what its menu looks like. */
public final class PluginManifest {

    /**
     * One line of the plugin's menu. It is a command (it has a {@code function}), a submenu (it has
     * {@code items}), or a separator.
     */
    public record Entry(String label, String function, String dialog, List<Entry> items, boolean separator, String mode) {
        public boolean isCommand() { return function != null; }
        public boolean isSubmenu() { return items != null; }

        /** True if the command's result goes at the caret, or over the selection, and never replaces the whole document. */
        public boolean isInsert() { return INSERT.equals(mode); }
    }

    /** The command works on the selection, or on the whole document if there is none, and its result replaces that. */
    public static final String REPLACE = "replace";
    /** The command's result is put at the caret, or over the selection. */
    public static final String INSERT = "insert";
    /** The command works on the whole lines the selection touches, or on the caret's line. */
    public static final String LINES = "lines";
    /** The command works on the selection exactly, or on the caret's line if nothing is selected. */
    public static final String SELECTION = "selection";

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,99}");
    private static final Pattern FUNCTION = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    static final int MAX_DEPTH = 3;
    static final int MAX_ENTRIES = 200;

    private final String id;
    private final String name;
    private final String version;
    private final String author;
    private final String description;
    private final String script;
    private final Entry menu;

    private PluginManifest(String id, String name, String version, String author, String description, String script, Entry menu) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.script = script;
        this.menu = menu;
    }

    /** True if the text can be a plugin id. */
    static boolean isValidId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    public String id() { return id; }
    public String name() { return name; }
    public String version() { return version; }
    public String author() { return author; }
    public String description() { return description; }
    /** Path of the script inside the plugin. */
    public String script() { return script; }
    /** The plugin's own menu line: a command, or a submenu with items. */
    public Entry menu() { return menu; }

    /** Every command in the menu, for checking that their dialogs exist. */
    public List<Entry> commands() {
        List<Entry> out = new ArrayList<>();
        collect(menu, out);
        return out;
    }

    private static void collect(Entry e, List<Entry> out) {
        if (e.isCommand()) out.add(e);
        if (e.isSubmenu()) for (Entry child : e.items()) collect(child, out);
    }

    public static PluginManifest parse(String json) throws PluginException {
        JsonObject o;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) throw new PluginException(PluginPackage.MANIFEST + " must be a JSON object.");
            o = root.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new PluginException(PluginPackage.MANIFEST + " is not valid JSON: " + firstLine(e.getMessage()));
        }
        String id = string(o, "id", true, 100);
        if (!ID.matcher(id).matches()) {
            throw new PluginException("\"id\" may only have letters, digits, dots, dashes and underscores, and must start with a letter or digit.");
        }
        String name = string(o, "name", true, 100);
        String version = string(o, "version", false, 50);
        String author = string(o, "author", false, 200);
        String description = string(o, "description", false, 2000);
        String script = string(o, "script", true, 200);
        PluginPackage.clean(script);
        if (!o.has("menu") || !o.get("menu").isJsonObject()) throw new PluginException("\"menu\" is missing. It must be an object with a \"label\".");
        int[] count = {0};
        String mode = mode(o, REPLACE, "plugin.json");
        Entry menu = entry(o.getAsJsonObject("menu"), 0, false, count, "menu", mode);
        return new PluginManifest(id, name, version, author, description, script, menu);
    }

    private static Entry entry(JsonObject o, int depth, boolean inSubmenu, int[] count, String where, String inherited) throws PluginException {
        if (depth >= MAX_DEPTH) throw new PluginException(where + ": menus may be nested only " + (MAX_DEPTH - 1) + " levels deep.");
        if (++count[0] > MAX_ENTRIES) throw new PluginException("The menu has more than " + MAX_ENTRIES + " items.");
        if (o.has("separator") && o.get("separator").isJsonPrimitive() && o.get("separator").getAsBoolean()) {
            if (!inSubmenu) throw new PluginException(where + ": a separator can only be an item inside a submenu.");
            return new Entry(null, null, null, null, true, inherited);
        }
        String label = string(o, "label", true, 60, where);
        String mode = mode(o, inherited, where);
        boolean hasFunction = o.has("function");
        boolean hasItems = o.has("items");
        if (hasFunction == hasItems) {
            throw new PluginException(where + " (\"" + label + "\"): give either \"function\" (a command) or \"items\" (a submenu), not both and not neither.");
        }
        if (hasFunction) {
            String function = string(o, "function", true, 100, where);
            if (!FUNCTION.matcher(function).matches()) {
                throw new PluginException(where + " (\"" + label + "\"): \"" + function + "\" is not a JavaScript function name.");
            }
            String dialog = string(o, "dialog", false, 200, where);
            if (dialog != null && dialog.isEmpty()) dialog = null;
            if (dialog != null) PluginPackage.clean(dialog);
            return new Entry(label, function, dialog, null, false, mode);
        }
        if (o.has("dialog")) throw new PluginException(where + " (\"" + label + "\"): a submenu cannot have a \"dialog\".");
        if (!o.get("items").isJsonArray() || o.getAsJsonArray("items").isEmpty()) {
            throw new PluginException(where + " (\"" + label + "\"): \"items\" must be a list with at least one item.");
        }
        JsonArray array = o.getAsJsonArray("items");
        List<Entry> items = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            if (!array.get(i).isJsonObject()) throw new PluginException(where + " (\"" + label + "\"): item " + (i + 1) + " is not an object.");
            items.add(entry(array.get(i).getAsJsonObject(), depth + 1, true, count, where + " > item " + (i + 1), mode));
        }
        return new Entry(label, null, null, List.copyOf(items), false, mode);
    }

    /** The "mode" of a plugin, submenu or command: "replace", "insert", "lines" or "selection". It is inherited from the level above when missing. */
    private static String mode(JsonObject o, String inherited, String where) throws PluginException {
        if (!o.has("mode") || o.get("mode").isJsonNull()) return inherited;
        String m = string(o, "mode", true, 20, where.equals("plugin.json") ? "plugin.json" : where);
        if (!m.equals(REPLACE) && !m.equals(INSERT) && !m.equals(LINES) && !m.equals(SELECTION)) {
            throw new PluginException(where + ": \"mode\" must be \"replace\", \"insert\", \"lines\" or \"selection\", not \"" + m + "\".");
        }
        return m;
    }

    private static String string(JsonObject o, String key, boolean required, int max) throws PluginException {
        return string(o, key, required, max, null);
    }

    /** A text value. Returns "" (or null for an optional value in a menu line) when it is absent. */
    private static String string(JsonObject o, String key, boolean required, int max, String where) throws PluginException {
        String at = where == null ? "" : where + ": ";
        if (!o.has(key) || o.get(key).isJsonNull()) {
            if (required) throw new PluginException(at + "\"" + key + "\" is missing.");
            return where == null ? "" : null;
        }
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new PluginException(at + "\"" + key + "\" must be text.");
        String s = e.getAsString().trim();
        if (required && s.isEmpty()) throw new PluginException(at + "\"" + key + "\" is empty.");
        if (s.length() > max) throw new PluginException(at + "\"" + key + "\" is longer than " + max + " characters.");
        return s;
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int nl = s.indexOf('\n');
        return nl < 0 ? s : s.substring(0, nl);
    }
}
