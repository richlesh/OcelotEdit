/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.Test;

/** View > Byte Inspector follows the caret in the hex editor. */
public class ByteInspectorWindowTest extends WindowTestBase {

    private static String cell(OcelotWindow w, int row, int col) throws Exception {
        return onEdt(() -> w.byteInspector().cell(row, col));
    }

    @Test
    public void theInspectorShowsTheBytesAtTheCaretAndFollowsIt() throws Exception {
        File bin = file("data.bin", new byte[]{0, 1, 2, 3, 4, 5, 6, 7, 8, (byte) 0xFF, (byte) 0xFE});
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(bin)));
        openMenu(w, "View");
        assertTrue(find(w, "View", "Byte Inspector").isEnabled());
        click(w, "View", "Byte Inspector");
        assertNotNull(w.byteInspector());
        assertTrue(onEdt(() -> w.byteInspector().isVisible()));
        assertTrue(onEdt(() -> w.byteInspector().headerText()), onEdt(() -> w.byteInspector().headerText()).contains("00 01 02 03 04 05 06 07"));
        assertEquals("Unsigned 16-bit", cell(w, 4, 0));
        assertEquals("256", cell(w, 4, 1));
        assertEquals("1", cell(w, 4, 2));

        onEdt(() -> { w.selectedHex().view().goTo(9); return null; });
        assertTrue(onEdt(() -> w.byteInspector().headerText()).startsWith("Offset 9 (0x9): FF FE"));
        assertEquals("Signed 8-bit", cell(w, 0, 0));
        assertEquals("-1", cell(w, 0, 1));
        assertEquals("", cell(w, 5, 1)); // two bytes left: no 32-bit value
        assertEquals("Unsigned 16-bit", cell(w, 4, 0));
        assertEquals("65279", cell(w, 4, 1));
    }

    @Test
    public void theInspectorIsOnlyForTheHexEditorAndSaysSoWhenYouLeaveIt() throws Exception {
        OcelotWindow w = newWindow();
        assertTrue(onEdt(() -> w.openFile(file("a.txt", "hello"))));
        openMenu(w, "View");
        assertFalse(find(w, "View", "Byte Inspector").isEnabled());

        assertTrue(onEdt(() -> w.openFile(file("b.bin", new byte[]{1, 2, 3}))));
        openMenu(w, "View");
        assertTrue(find(w, "View", "Byte Inspector").isEnabled());
        click(w, "View", "Byte Inspector");
        assertTrue(onEdt(() -> w.byteInspector().rowCount()) > 0);
        assertTrue(onEdt(() -> w.openFile(file("c.txt", "x"))));
        assertEquals(0, (int) onEdt(() -> w.byteInspector().rowCount()));
        assertTrue(onEdt(() -> w.byteInspector().headerText()).contains("hex editor"));
    }
}
