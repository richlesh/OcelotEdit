/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Map;
import org.junit.Test;

public class FormSpecTest {

    private static String error(String json) {
        try {
            FormSpec.parse(json);
        } catch (PluginException e) {
            return e.getMessage();
        }
        fail("expected an error for " + json);
        return null;
    }

    @Test
    public void everyFieldTypeIsRead() throws Exception {
        FormSpec s = FormSpec.parse("{\"title\":\"T\",\"fields\":["
                + "{\"type\":\"label\",\"label\":\"Some words\"},"
                + "{\"id\":\"name\",\"label\":\"Name\",\"default\":\"x\",\"required\":true,\"help\":\"tip\"},"
                + "{\"id\":\"notes\",\"type\":\"textarea\",\"rows\":3},"
                + "{\"id\":\"width\",\"type\":\"number\",\"default\":80,\"min\":10,\"max\":500,\"integer\":true},"
                + "{\"id\":\"on\",\"type\":\"checkbox\",\"label\":\"On\",\"default\":true},"
                + "{\"id\":\"mode\",\"type\":\"choice\",\"options\":[\"A\",\"B\"]}]}");
        assertEquals("T", s.title());
        assertEquals(6, s.fields().size());
        assertEquals(FormSpec.Type.LABEL, s.fields().get(0).type());
        assertNull(s.fields().get(0).id());
        assertEquals("x", s.fields().get(1).defaultValue());
        assertTrue(s.fields().get(1).required());
        assertEquals("tip", s.fields().get(1).help());
        assertEquals(3, s.fields().get(2).rows());
        assertEquals(80.0, (Double) s.fields().get(3).defaultValue(), 0);
        assertTrue(s.fields().get(3).integer());
        assertEquals(true, s.fields().get(4).defaultValue());
        assertEquals("A", s.fields().get(5).defaultValue());
    }

    @Test
    public void aChoiceCanBeShownAsRadioButtons() throws Exception {
        FormSpec s = FormSpec.parse("{\"fields\":[{\"id\":\"a\",\"type\":\"choice\",\"options\":[\"X\",\"Y\"],\"style\":\"Radio\"},"
                + "{\"id\":\"b\",\"type\":\"choice\",\"options\":[\"X\"]}]}");
        assertEquals("radio", s.fields().get(0).style());
        assertEquals("popup", s.fields().get(1).style());
        try {
            FormSpec.parse("{\"fields\":[{\"id\":\"a\",\"type\":\"choice\",\"options\":[\"X\"],\"style\":\"grid\"}]}");
            org.junit.Assert.fail("a style must be popup or radio");
        } catch (PluginException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("popup or radio"));
        }
    }

    @Test
    public void aFieldWithoutATypeIsText() throws Exception {
        FormSpec s = FormSpec.parse("{\"fields\":[{\"id\":\"a\"}]}");
        assertEquals(FormSpec.Type.TEXT, s.fields().get(0).type());
        assertEquals("a", s.fields().get(0).label());
        assertEquals("", s.title());
    }

    @Test
    public void mistakesAreNamedByFieldNumber() {
        assertTrue(error("{}").contains("fields"));
        assertTrue(error("{\"fields\":[{\"type\":\"dial\",\"id\":\"a\"}]}").contains("field 1: unknown type"));
        assertTrue(error("{\"fields\":[{\"id\":\"a\"},{\"id\":\"a\"}]}").contains("field 2: the id \"a\" is used twice"));
        assertTrue(error("{\"fields\":[{\"id\":\"1a\"}]}").contains("not a valid id"));
        assertTrue(error("{\"fields\":[{\"type\":\"text\"}]}").contains("\"id\" is missing"));
        assertTrue(error("{\"fields\":[{\"type\":\"label\"}]}").contains("label"));
        assertTrue(error("{\"fields\":[{\"id\":\"c\",\"type\":\"choice\"}]}").contains("options"));
        assertTrue(error("{\"fields\":[{\"id\":\"c\",\"type\":\"choice\",\"options\":[\"a\"],\"default\":\"z\"}]}").contains("not one of the options"));
        assertTrue(error("{\"fields\":[{\"id\":\"n\",\"type\":\"number\",\"min\":5,\"max\":1}]}").contains("larger than"));
        assertTrue(error("{\"fields\":[{\"id\":\"n\",\"type\":\"number\",\"default\":500,\"max\":10}]}").contains("outside"));
        assertTrue(error("{\"fields\":[{\"id\":\"n\",\"type\":\"number\",\"default\":\"ten\"}]}").contains("must be a number"));
        assertTrue(error("not json").contains("not valid JSON"));
    }

    @Test
    public void tooManyFieldsAreRefused() {
        StringBuilder sb = new StringBuilder("{\"fields\":[");
        for (int i = 0; i < FormSpec.MAX_FIELDS + 1; i++) sb.append(i > 0 ? "," : "").append("{\"id\":\"f").append(i).append("\"}");
        assertTrue(error(sb.append("]}").toString()).contains("at most"));
    }

    @Test
    public void aPathFieldChoosesAFileOrFolderAndSaysWhatToReadOfIt() throws Exception {
        FormSpec s = FormSpec.parse("{\"fields\":[{\"id\":\"a\",\"type\":\"path\"},"
                + "{\"id\":\"b\",\"type\":\"path\",\"choose\":\"Folder\",\"read\":\"LISTING\",\"required\":true},"
                + "{\"id\":\"c\",\"type\":\"path\",\"choose\":\"any\",\"read\":\"text\"}]}");
        assertEquals(FormSpec.Type.PATH, s.fields().get(0).type());
        assertEquals("file", s.fields().get(0).choose());
        assertEquals("none", s.fields().get(0).read());
        assertEquals("folder", s.fields().get(1).choose());
        assertEquals("listing", s.fields().get(1).read());
        assertTrue(s.fields().get(1).required());
        assertEquals("any", s.fields().get(2).choose());
        assertEquals("text", s.fields().get(2).read());
    }

    @Test
    public void aPathFieldWithAWrongChoiceIsRefused() {
        assertTrue(error("{\"fields\":[{\"id\":\"a\",\"type\":\"path\",\"choose\":\"disk\"}]}").contains("\"choose\" must be"));
        assertTrue(error("{\"fields\":[{\"id\":\"a\",\"type\":\"path\",\"read\":\"all\"}]}").contains("\"read\" must be"));
        assertTrue(error("{\"fields\":[{\"type\":\"path\"}]}").contains("\"id\" is missing"));
    }

    @Test
    public void aPathFieldGivesNothingUntilAnItemIsChosenThenWhatItAsksFor() throws Exception {
        java.io.File dir = PluginFiles.tempDir();
        java.io.File file = new java.io.File(dir, "a.txt");
        java.nio.file.Files.writeString(file.toPath(), "hello");
        FormPanel p = new FormPanel(FormSpec.parse("{\"fields\":[{\"id\":\"f\",\"type\":\"path\",\"read\":\"text\",\"required\":true,\"label\":\"The file\"}]}"));
        assertNotNull("required and not chosen", p.problem());
        assertTrue(p.problem().contains("The file"));
        assertNull(p.values().get("f"));

        p.setValue("f", file);
        assertNull(p.problem());
        @SuppressWarnings("unchecked")
        Map<String, Object> v = (Map<String, Object>) p.values().get("f");
        assertEquals(file.getAbsolutePath(), v.get("path"));
        assertEquals("a.txt", v.get("name"));
        assertEquals("hello", v.get("text"));

        java.nio.file.Files.delete(file.toPath());
        assertTrue("an item that is gone is reported", p.problem().contains("does not exist"));
    }

    @Test
    public void aPathFieldThatIsNotRequiredMayBeLeftEmpty() throws Exception {
        FormPanel p = new FormPanel(FormSpec.parse("{\"fields\":[{\"id\":\"f\",\"type\":\"path\"}]}"));
        assertNull(p.problem());
        assertNull(p.values().get("f"));
    }

    @Test
    public void thePanelReturnsDefaultsAndWhatWasEntered() throws Exception {
        FormSpec s = FormSpec.parse("{\"fields\":[{\"id\":\"name\",\"default\":\"x\"},{\"id\":\"width\",\"type\":\"number\",\"default\":80,\"integer\":true,\"min\":1,\"max\":999},"
                + "{\"id\":\"on\",\"type\":\"checkbox\"},{\"id\":\"mode\",\"type\":\"choice\",\"options\":[\"A\",\"B\"]},{\"id\":\"ratio\",\"type\":\"number\",\"default\":1.5},"
                + "{\"id\":\"notes\",\"type\":\"textarea\",\"default\":\"l1\\nl2\"}]}");
        FormPanel p = new FormPanel(s);
        Map<String, Object> v = p.values();
        assertEquals("x", v.get("name"));
        assertEquals(80.0, (Double) v.get("width"), 0);
        assertEquals(false, v.get("on"));
        assertEquals("A", v.get("mode"));
        assertEquals(1.5, (Double) v.get("ratio"), 1e-9);
        assertEquals("l1\nl2", v.get("notes"));
        assertNull(p.problem());

        p.setValue("name", "Zed");
        p.setValue("width", 120);
        p.setValue("on", true);
        p.setValue("mode", "B");
        v = p.values();
        assertEquals("Zed", v.get("name"));
        assertEquals(120.0, (Double) v.get("width"), 0);
        assertEquals(true, v.get("on"));
        assertEquals("B", v.get("mode"));
    }

    @Test
    public void aRequiredFieldMustNotBeBlank() throws Exception {
        FormPanel p = new FormPanel(FormSpec.parse("{\"fields\":[{\"id\":\"name\",\"label\":\"Your name\",\"required\":true}]}"));
        assertNotNull(p.problem());
        assertTrue(p.problem().contains("Your name"));
        p.setValue("name", "  ");
        assertNotNull(p.problem());
        p.setValue("name", "Ada");
        assertNull(p.problem());
        assertFalse(p.values().isEmpty());
    }
}
