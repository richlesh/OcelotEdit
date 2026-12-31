/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateCheckTest {

    @Test
    public void readsTheTagFromAReleaseDocument() {
        assertEquals("1.2.3", UpdateCheck.tagName("{\"tag_name\":\"1.2.3\",\"name\":\"x\"}"));
        assertNull(UpdateCheck.tagName("{\"name\":\"x\"}"));
        assertNull(UpdateCheck.tagName("not json"));
        assertNull(UpdateCheck.tagName("{\"tag_name\":{\"a\":1}}"));
        assertEquals("1.0", UpdateCheck.stripV("v1.0"));
        assertEquals("1.0", UpdateCheck.stripV("1.0"));
    }

    @Test
    public void comparesVersionsNumerically() {
        assertTrue(UpdateCheck.isNewer("1.5.1", "1.5.0"));
        assertTrue(UpdateCheck.isNewer("1.10.0", "1.9.9"));
        assertTrue(UpdateCheck.isNewer("2", "1.9.9"));
        assertFalse(UpdateCheck.isNewer("1.5.0", "1.5.0"));
        assertFalse(UpdateCheck.isNewer("1.4.9", "1.5.0"));
        assertFalse(UpdateCheck.isNewer("1.5", "1.5.0"));
        assertTrue(UpdateCheck.isNewer("1.0.0", "DEVELOPMENT"));
    }
}
