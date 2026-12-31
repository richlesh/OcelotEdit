/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.hex;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/** What the bytes at the caret mean as numbers, for the byte inspector. */
public final class ByteValues {

    private ByteValues() {}

    /** One row of the inspector. A value is empty when there are too few bytes after the caret. */
    public record Row(String type, String little, String big) { }

    /** The most bytes any row reads. */
    public static final int MAX_BYTES = 8;

    /** @param bytes the bytes from the caret on, at most {@link #MAX_BYTES} of them */
    public static List<Row> describe(byte[] bytes) {
        int n = Math.min(bytes.length, MAX_BYTES);
        List<Row> rows = new ArrayList<>();
        if (n == 0) return rows;
        int b = bytes[0];
        rows.add(new Row("Signed 8-bit", String.valueOf((byte) b), String.valueOf((byte) b)));
        rows.add(new Row("Unsigned 8-bit", String.valueOf(b & 0xFF), String.valueOf(b & 0xFF)));
        String bits = String.format("%8s", Integer.toBinaryString(b & 0xFF)).replace(' ', '0');
        rows.add(new Row("Binary", bits, bits));
        for (int size : new int[]{2, 4, 8}) {
            int bitsCount = size * 8;
            rows.add(new Row("Signed " + bitsCount + "-bit", integer(bytes, n, size, true, true), integer(bytes, n, size, true, false)));
            rows.add(new Row("Unsigned " + bitsCount + "-bit", integer(bytes, n, size, false, true), integer(bytes, n, size, false, false)));
        }
        rows.add(new Row("Float 32-bit", real(bytes, n, 4, true), real(bytes, n, 4, false)));
        rows.add(new Row("Float 64-bit", real(bytes, n, 8, true), real(bytes, n, 8, false)));
        return rows;
    }

    private static ByteBuffer buffer(byte[] bytes, int size, boolean little) {
        return ByteBuffer.wrap(bytes, 0, size).order(little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    }

    private static String integer(byte[] bytes, int n, int size, boolean signed, boolean little) {
        if (n < size) return "";
        ByteBuffer bb = buffer(bytes, size, little);
        long v = switch (size) {
            case 2 -> signed ? bb.getShort() : bb.getShort() & 0xFFFFL;
            case 4 -> signed ? bb.getInt() : bb.getInt() & 0xFFFFFFFFL;
            default -> bb.getLong();
        };
        if (!signed && size == 8) return new BigInteger(Long.toUnsignedString(v)).toString();
        return String.valueOf(v);
    }

    private static String real(byte[] bytes, int n, int size, boolean little) {
        if (n < size) return "";
        ByteBuffer bb = buffer(bytes, size, little);
        return size == 4 ? Float.toString(bb.getFloat()) : Double.toString(bb.getDouble());
    }
}
