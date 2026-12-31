/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Runs a function of one of the example plugins in the repository's plugins folder, as the app would. */
public final class PluginHarness {

    private final PluginRegistry.Plugin plugin;

    public PluginHarness(String folder) {
        plugin = PluginRegistry.load(new File("../plugins/" + folder));
        if (!plugin.isUsable()) throw new AssertionError(folder + ": " + plugin.error());
    }

    public PluginRegistry.Plugin plugin() { return plugin; }

    public String run(String function, String text) throws PluginException {
        return run(function, text, new HashMap<>(), new HashMap<>());
    }

    public String run(String function, String text, Map<String, Object> options) throws PluginException {
        return run(function, text, options, new HashMap<>());
    }

    public String run(String function, String text, Map<String, Object> options, Map<String, Object> context) throws PluginException {
        return ScriptRunner.run(plugin.pkg(), plugin.manifest(), function, text, options, context, () -> false);
    }

    /** The message of the error a function ends with; fails the test if it does not. */
    public String failure(String function, String text, Map<String, Object> options, Map<String, Object> context) {
        try {
            run(function, text, options, context);
        } catch (PluginException e) {
            return e.getMessage();
        }
        throw new AssertionError(function + " should have failed");
    }

    public static Map<String, Object> options(Object... keysAndValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) m.put((String) keysAndValues[i], keysAndValues[i + 1]);
        return m;
    }
}
