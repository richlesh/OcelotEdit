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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** A plugin's input dialog, read from a JSON file: a title and a list of fields. */
public final class FormSpec {

    public enum Type { TEXT, TEXTAREA, NUMBER, CHECKBOX, CHOICE, LABEL, PATH }

    /**
     * One field. {@code id} is the name the value has in the {@code options} object the plugin function gets
     * (null for a label). {@code defaultValue} is a String, Double, Boolean or, for a choice, one of the options.
     * A path field (a file or folder the user picks) has {@code choose} ("file", "folder" or "any") and
     * {@code read} ("none", "text" or "listing"): what the plugin is given about the item the user picked.
     * A choice has a {@code style}: "popup" (a pop-up menu, the default) or "radio" (a list of radio buttons).
     */
    public record Field(Type type, String id, String label, String help, Object defaultValue, List<String> options,
                        double min, double max, double step, boolean integer, boolean required, int rows,
                        String choose, String read, String style) { }

    static final int MAX_FIELDS = 40;
    private static final Pattern ID = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final double LIMIT = 1e12;

    private final String title;
    private final List<Field> fields;

    private FormSpec(String title, List<Field> fields) {
        this.title = title;
        this.fields = fields;
    }

    public String title() { return title; }
    public List<Field> fields() { return fields; }

    public static FormSpec parse(String json) throws PluginException {
        JsonObject o;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) throw new PluginException("A dialog file must be a JSON object.");
            o = root.getAsJsonObject();
        } catch (JsonParseException e) {
            String m = e.getMessage() == null ? "" : e.getMessage();
            throw new PluginException("The dialog file is not valid JSON: " + (m.indexOf('\n') < 0 ? m : m.substring(0, m.indexOf('\n'))));
        }
        String title = text(o, "title", false, 100, "dialog");
        if (!o.has("fields") || !o.get("fields").isJsonArray()) throw new PluginException("The dialog needs a \"fields\" list.");
        JsonArray array = o.getAsJsonArray("fields");
        if (array.size() > MAX_FIELDS) throw new PluginException("A dialog may have at most " + MAX_FIELDS + " fields.");
        List<Field> fields = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < array.size(); i++) {
            String where = "field " + (i + 1);
            if (!array.get(i).isJsonObject()) throw new PluginException(where + " is not an object.");
            Field f = field(array.get(i).getAsJsonObject(), where);
            if (f.id() != null && !ids.add(f.id())) throw new PluginException(where + ": the id \"" + f.id() + "\" is used twice.");
            fields.add(f);
        }
        return new FormSpec(title, List.copyOf(fields));
    }

    private static Field field(JsonObject o, String where) throws PluginException {
        String typeName = text(o, "type", false, 20, where);
        Type type;
        switch (typeName.isEmpty() ? "text" : typeName.toLowerCase(java.util.Locale.ROOT)) {
            case "text" -> type = Type.TEXT;
            case "textarea" -> type = Type.TEXTAREA;
            case "number" -> type = Type.NUMBER;
            case "checkbox" -> type = Type.CHECKBOX;
            case "choice" -> type = Type.CHOICE;
            case "label" -> type = Type.LABEL;
            case "path" -> type = Type.PATH;
            default -> throw new PluginException(where + ": unknown type \"" + typeName + "\". Use text, textarea, number, checkbox, choice, path or label.");
        }
        String label = text(o, "label", false, 500, where);
        if (type == Type.LABEL) {
            if (label.isEmpty()) throw new PluginException(where + ": a label field needs \"label\" text.");
            return new Field(type, null, label, "", null, List.of(), 0, 0, 1, false, false, 0, "", "", "");
        }
        String id = text(o, "id", true, 60, where);
        if (!ID.matcher(id).matches()) {
            throw new PluginException(where + ": \"" + id + "\" is not a valid id. Use letters, digits and underscores, not starting with a digit.");
        }
        if (label.isEmpty()) label = id;
        String help = text(o, "help", false, 500, where);
        boolean required = o.has("required") && o.get("required").isJsonPrimitive() && o.get("required").getAsBoolean();
        switch (type) {
            case TEXT, TEXTAREA -> {
                String def = o.has("default") ? text(o, "default", false, 100_000, where) : "";
                int rows = type == Type.TEXTAREA && o.has("rows") ? (int) number(o, "rows", where, 5, 1, 30) : 5;
                return new Field(type, id, label, help, def, List.of(), 0, 0, 1, false, required, rows, "", "", "");
            }
            case CHECKBOX -> {
                boolean def = o.has("default") && o.get("default").isJsonPrimitive() && o.get("default").getAsBoolean();
                return new Field(type, id, label, help, def, List.of(), 0, 0, 1, false, false, 0, "", "", "");
            }
            case PATH -> {
                String choose = o.has("choose") ? text(o, "choose", false, 10, where).toLowerCase(java.util.Locale.ROOT) : "file";
                if (!choose.equals("file") && !choose.equals("folder") && !choose.equals("any")) {
                    throw new PluginException(where + " (" + id + "): \"choose\" must be file, folder or any.");
                }
                String read = o.has("read") ? text(o, "read", false, 10, where).toLowerCase(java.util.Locale.ROOT) : "none";
                if (!read.equals("none") && !read.equals("text") && !read.equals("listing")) {
                    throw new PluginException(where + " (" + id + "): \"read\" must be none, text or listing.");
                }
                return new Field(type, id, label, help, null, List.of(), 0, 0, 1, false, required, 0, choose, read, "");
            }
            case CHOICE -> {
                if (!o.has("options") || !o.get("options").isJsonArray() || o.getAsJsonArray("options").isEmpty()) {
                    throw new PluginException(where + " (" + id + "): a choice needs an \"options\" list.");
                }
                List<String> options = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("options")) {
                    if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new PluginException(where + " (" + id + "): every option must be text.");
                    options.add(e.getAsString());
                }
                if (options.size() > 200) throw new PluginException(where + " (" + id + "): a choice may have at most 200 options.");
                String def = o.has("default") ? text(o, "default", false, 1000, where) : options.get(0);
                if (!options.contains(def)) throw new PluginException(where + " (" + id + "): the default \"" + def + "\" is not one of the options.");
                String style = o.has("style") ? text(o, "style", false, 10, where).toLowerCase(java.util.Locale.ROOT) : "popup";
                if (!style.equals("popup") && !style.equals("radio")) {
                    throw new PluginException(where + " (" + id + "): \"style\" must be popup or radio.");
                }
                return new Field(type, id, label, help, def, List.copyOf(options), 0, 0, 1, false, false, 0, "", "", style);
            }
            default -> {
                boolean integer = o.has("integer") && o.get("integer").isJsonPrimitive() && o.get("integer").getAsBoolean();
                double min = o.has("min") ? number(o, "min", where, 0, -LIMIT, LIMIT) : -LIMIT;
                double max = o.has("max") ? number(o, "max", where, 0, -LIMIT, LIMIT) : LIMIT;
                if (min > max) throw new PluginException(where + " (" + id + "): \"min\" is larger than \"max\".");
                double def = o.has("default") ? number(o, "default", where, 0, -LIMIT, LIMIT) : Math.max(min, Math.min(0, max));
                if (def < min || def > max) throw new PluginException(where + " (" + id + "): the default " + def + " is outside min and max.");
                double step = o.has("step") ? number(o, "step", where, 1, 1e-9, LIMIT) : 1;
                return new Field(type, id, label, help, def, List.of(), min, max, step, integer, false, 0, "", "", "");
            }
        }
    }

    private static double number(JsonObject o, String key, String where, double fallback, double lo, double hi) throws PluginException {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new PluginException(where + ": \"" + key + "\" must be a number.");
        double v = e.getAsDouble();
        if (Double.isNaN(v) || v < lo || v > hi) throw new PluginException(where + ": \"" + key + "\" must be between " + lo + " and " + hi + ".");
        return v;
    }

    private static String text(JsonObject o, String key, boolean required, int max, String where) throws PluginException {
        if (!o.has(key) || o.get(key).isJsonNull()) {
            if (required) throw new PluginException(where + ": \"" + key + "\" is missing.");
            return "";
        }
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new PluginException(where + ": \"" + key + "\" must be text.");
        String s = e.getAsString();
        if (s.length() > max) throw new PluginException(where + ": \"" + key + "\" is longer than " + max + " characters.");
        return s;
    }
}
