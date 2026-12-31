/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/** Reads the latest release tag from the GitHub API and compares version numbers. */
final class UpdateCheck {

    private UpdateCheck() {}

    /** The {@code tag_name} of a GitHub release document, or null if it has none. */
    static String tagName(String json) {
        try {
            JsonElement tag = JsonParser.parseString(json).getAsJsonObject().get("tag_name");
            return tag != null && tag.isJsonPrimitive() ? tag.getAsString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Version tags in this project have no "v" prefix, but older tags in other projects do. */
    static String stripV(String tag) {
        return tag.startsWith("v") ? tag.substring(1) : tag;
    }

    /** True if {@code remote} is a newer version than {@code current} (for example "1.5.1" and "1.5.0"). */
    static boolean isNewer(String remote, String current) {
        String[] r = remote.split("\\.");
        String[] c = current.split("\\.");
        for (int i = 0; i < Math.max(r.length, c.length); i++) {
            int rv = i < r.length ? part(r[i]) : 0;
            int cv = i < c.length ? part(c[i]) : 0;
            if (rv != cv) return rv > cv;
        }
        return false;
    }

    private static int part(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
