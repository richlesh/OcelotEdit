/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class ByteValuesTest {

    private static ByteValues.Row row(List<ByteValues.Row> rows, String type) {
        return rows.stream().filter(r -> r.type().equals(type)).findFirst().orElseThrow();
    }

    private static byte[] b(int... v) {
        byte[] out = new byte[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (byte) v[i];
        return out;
    }

    @Test
    public void noBytesGiveNoRows() {
        assertTrue(ByteValues.describe(new byte[0]).isEmpty());
    }

    @Test
    public void oneByteGivesOnlyTheEightBitRows() {
        List<ByteValues.Row> rows = ByteValues.describe(b(0xFE));
        assertEquals("-2", row(rows, "Signed 8-bit").little());
        assertEquals("254", row(rows, "Unsigned 8-bit").big());
        assertEquals("11111110", row(rows, "Binary").little());
        assertEquals("", row(rows, "Signed 16-bit").little());
        assertEquals("", row(rows, "Float 64-bit").big());
    }

    @Test
    public void bothByteOrdersAreShown() {
        List<ByteValues.Row> rows = ByteValues.describe(b(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08));
        assertEquals("513", row(rows, "Unsigned 16-bit").little());
        assertEquals("258", row(rows, "Unsigned 16-bit").big());
        assertEquals("67305985", row(rows, "Unsigned 32-bit").little());
        assertEquals("16909060", row(rows, "Unsigned 32-bit").big());
        assertEquals("578437695752307201", row(rows, "Signed 64-bit").little());
        assertEquals("72623859790382856", row(rows, "Signed 64-bit").big());
    }

    @Test
    public void signedAndUnsignedDiffer() {
        List<ByteValues.Row> rows = ByteValues.describe(b(0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF));
        assertEquals("-1", row(rows, "Signed 16-bit").little());
        assertEquals("65535", row(rows, "Unsigned 16-bit").little());
        assertEquals("4294967295", row(rows, "Unsigned 32-bit").big());
        assertEquals("-1", row(rows, "Signed 64-bit").big());
        assertEquals("18446744073709551615", row(rows, "Unsigned 64-bit").big());
    }

    @Test
    public void floatsAreDecodedInBothOrders() {
        // 1.5f is 3FC00000; 1.5 as a double is 3FF8000000000000
        List<ByteValues.Row> f = ByteValues.describe(b(0x3F, 0xC0, 0x00, 0x00));
        assertEquals("1.5", row(f, "Float 32-bit").big());
        List<ByteValues.Row> d = ByteValues.describe(b(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0xF8, 0x3F));
        assertEquals("1.5", row(d, "Float 64-bit").little());
    }

    @Test
    public void bytesBeyondEightAreIgnored() {
        List<ByteValues.Row> rows = ByteValues.describe(new byte[20]);
        assertEquals("0", row(rows, "Unsigned 64-bit").little());
    }
}
