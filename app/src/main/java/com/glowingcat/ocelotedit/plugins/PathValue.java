/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a plugin is told about a file or folder the user picked in a path field. The plugin cannot open files
 * itself: it only ever sees what the user chose, and only as much as the field asks for.
 */
public final class PathValue {

    private PathValue() {}

    /** The largest file whose text is handed to a plugin. */
    public static final int MAX_TEXT_BYTES = 1024 * 1024;

    /** The most entries of a folder that are listed. */
    public static final int MAX_ENTRIES = 1000;

    /**
     * The picked item as plain data: {@code path}, {@code name}, {@code parent}, {@code directory}, {@code size}
     * and {@code modified} (milliseconds since 1970), and for {@code read} "text" a file's {@code text}
     * (null with an {@code error} if it is too large or is not UTF-8 text), and for "listing" a folder's
     * {@code entries}, each with {@code name}, {@code directory}, {@code hidden}, {@code size} and {@code modified}.
     */
    public static Map<String, Object> of(File file, String read) {
        Map<String, Object> v = new LinkedHashMap<>();
        boolean directory = file.isDirectory();
        File parent = file.getAbsoluteFile().getParentFile();
        v.put("path", file.getAbsolutePath());
        v.put("name", file.getName().isEmpty() ? file.getAbsolutePath() : file.getName());
        v.put("parent", parent == null ? "" : parent.getPath());
        v.put("directory", directory);
        v.put("size", directory ? 0.0 : (double) file.length());
        v.put("modified", (double) file.lastModified());
        if ("text".equals(read) && !directory) {
            String[] text = readText(file);
            v.put("text", text[0]);
            v.put("error", text[1]);
        } else if ("listing".equals(read) && directory) {
            listing(file, v);
        }
        return v;
    }

    /** {text, error}: one of them is null. Text has \n line breaks, whatever the file used. */
    static String[] readText(File file) {
        try {
            if (file.length() > MAX_TEXT_BYTES) {
                return new String[]{null, file.getName() + " is larger than " + (MAX_TEXT_BYTES / 1024) + " KB, the most that is read."};
            }
            byte[] bytes = Files.readAllBytes(file.toPath());
            for (byte b : bytes) {
                if (b == 0) return new String[]{null, file.getName() + " is not a text file."};
            }
            int skip = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF ? 3 : 0;
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, skip, bytes.length - skip)).toString();
            return new String[]{text.replace("\r\n", "\n").replace('\r', '\n'), null};
        } catch (CharacterCodingException e) {
            return new String[]{null, file.getName() + " is not UTF-8 text."};
        } catch (IOException e) {
            return new String[]{null, "Cannot read " + file.getName() + ": " + e.getMessage()};
        }
    }

    private static void listing(File dir, Map<String, Object> v) {
        File[] children = dir.listFiles();
        if (children == null) {
            v.put("entries", List.of());
            v.put("error", "Cannot list " + dir.getName() + ".");
            return;
        }
        Arrays.sort(children, Comparator.comparing((File f) -> f.getName().toLowerCase(Locale.ROOT)).thenComparing(File::getName));
        List<Object> entries = new ArrayList<>();
        for (File c : children) {
            if (entries.size() >= MAX_ENTRIES) break;
            Map<String, Object> e = new LinkedHashMap<>();
            boolean d = c.isDirectory();
            e.put("name", c.getName());
            e.put("directory", d);
            e.put("hidden", c.isHidden() || c.getName().startsWith("."));
            e.put("size", d ? 0.0 : (double) c.length());
            e.put("modified", (double) c.lastModified());
            entries.add(e);
        }
        v.put("entries", entries);
        v.put("truncated", children.length > MAX_ENTRIES);
        v.put("error", null);
    }
}
