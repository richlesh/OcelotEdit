/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class PluginManifestTest {

    private static String json(String menu) {
        return "{\"id\":\"a.b\",\"name\":\"Name\",\"version\":\"1.2\",\"author\":\"Me\",\"description\":\"D\",\"script\":\"main.js\",\"menu\":" + menu + "}";
    }

    private static String error(String json) {
        try {
            PluginManifest.parse(json);
        } catch (PluginException e) {
            return e.getMessage();
        }
        fail("expected an error for " + json);
        return null;
    }

    @Test
    public void aSingleCommandHasALabelAndAFunction() throws Exception {
        PluginManifest m = PluginManifest.parse(json("{\"label\":\"Do It\",\"function\":\"doIt\",\"dialog\":\"dialogs/x.json\"}"));
        assertEquals("a.b", m.id());
        assertEquals("Name", m.name());
        assertEquals("1.2", m.version());
        assertEquals("Me", m.author());
        assertEquals("D", m.description());
        assertEquals("main.js", m.script());
        assertTrue(m.menu().isCommand());
        assertEquals("doIt", m.menu().function());
        assertEquals("dialogs/x.json", m.menu().dialog());
        assertEquals(1, m.commands().size());
    }

    @Test
    public void aSubmenuHasItemsAndSeparators() throws Exception {
        PluginManifest m = PluginManifest.parse(json("{\"label\":\"Case\",\"items\":["
                + "{\"label\":\"Upper\",\"function\":\"up\"},{\"separator\":true},{\"label\":\"More\",\"items\":[{\"label\":\"Deep\",\"function\":\"deep\"}]}]}"));
        assertTrue(m.menu().isSubmenu());
        assertEquals(3, m.menu().items().size());
        assertTrue(m.menu().items().get(1).separator());
        assertEquals("deep", m.menu().items().get(2).items().get(0).function());
        assertEquals(2, m.commands().size());
        assertNull(m.menu().items().get(0).dialog());
    }

    @Test
    public void optionalFieldsMayBeLeftOut() throws Exception {
        PluginManifest m = PluginManifest.parse("{\"id\":\"x\",\"name\":\"X\",\"script\":\"s.js\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}");
        assertEquals("", m.version());
        assertEquals("", m.author());
        assertEquals("", m.description());
    }

    @Test
    public void unknownKeysAreIgnoredSoNewerPluginsStillLoad() throws Exception {
        PluginManifest.parse("{\"id\":\"x\",\"name\":\"X\",\"script\":\"s.js\",\"homepage\":\"h\",\"menu\":{\"label\":\"X\",\"function\":\"f\",\"icon\":\"i\"}}");
    }

    @Test
    public void requiredFieldsAreChecked() {
        assertTrue(error("{}").contains("\"id\""));
        assertTrue(error("{\"id\":\"x\"}").contains("\"name\""));
        assertTrue(error("{\"id\":\"x\",\"name\":\"X\"}").contains("\"script\""));
        assertTrue(error("{\"id\":\"x\",\"name\":\"X\",\"script\":\"s.js\"}").contains("\"menu\""));
        assertTrue(error("[]").contains("object"));
        assertTrue(error("{not json").contains("not valid JSON"));
        assertTrue(error("{\"id\":5,\"name\":\"X\",\"script\":\"s.js\",\"menu\":{}}").contains("must be text"));
    }

    @Test
    public void theIdHasASafeForm() {
        for (String bad : new String[]{"has space", "../x", "a/b", ".hidden", "-x", ""}) {
            assertFalse(bad, error("{\"id\":\"" + bad + "\",\"name\":\"X\",\"script\":\"s.js\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}").isEmpty());
        }
    }

    @Test
    public void aMenuLineIsACommandOrASubmenuNotBothNorNeither() {
        assertTrue(error(json("{\"label\":\"X\"}")).contains("either"));
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"f\",\"items\":[{\"label\":\"Y\",\"function\":\"g\"}]}")).contains("either"));
        assertTrue(error(json("{\"label\":\"X\",\"items\":[]}")).contains("at least one"));
        assertTrue(error(json("{\"function\":\"f\"}")).contains("\"label\""));
        assertTrue(error(json("{\"label\":\"X\",\"items\":[{\"label\":\"Y\",\"function\":\"g\"}],\"dialog\":\"d.json\"}")).contains("submenu cannot have"));
    }

    @Test
    public void functionNamesMustBeJavaScriptNames() {
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"do it\"}")).contains("function name"));
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"1a\"}")).contains("function name"));
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"a();b\"}")).contains("function name"));
    }

    @Test
    public void pathsCannotLeaveThePlugin() {
        assertTrue(error("{\"id\":\"x\",\"name\":\"X\",\"script\":\"../main.js\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}").contains(".."));
        assertTrue(error("{\"id\":\"x\",\"name\":\"X\",\"script\":\"/etc/passwd\",\"menu\":{\"label\":\"X\",\"function\":\"f\"}}").contains("not a valid path"));
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"f\",\"dialog\":\"../../d.json\"}")).contains(".."));
        assertTrue(error(json("{\"label\":\"X\",\"function\":\"f\",\"dialog\":\"C:\\\\d.json\"}")).contains("not a valid path"));
    }

    @Test
    public void separatorsOnlyBelongInsideASubmenuAndNestingIsLimited() {
        assertTrue(error(json("{\"separator\":true}")).contains("separator"));
        String deep = "{\"label\":\"A\",\"items\":[{\"label\":\"B\",\"items\":[{\"label\":\"C\",\"items\":[{\"label\":\"D\",\"function\":\"f\"}]}]}]}";
        assertTrue(error(json(deep)).contains("levels deep"));
    }
}
