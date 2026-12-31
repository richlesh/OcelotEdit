/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads and writes text files in a chosen encoding and line ending. */
final class FileText {

    static final String LF = "\n";
    static final String CR = "\r";
    static final String CRLF = "\r\n";

    private FileText() {}

    /** A file's text with line breaks normalized to {@code \n}, and how it was stored. */
    record Decoded(String text, TextEncoding encoding, String lineEnding) {}

    /** The line ending a new document starts with on this system. */
    static String systemLineEnding() {
        return System.lineSeparator().equals(CRLF) ? CRLF : LF;
    }

    static Decoded read(Path path) throws IOException {
        return decode(Files.readAllBytes(path));
    }

    static Decoded decode(byte[] bytes) {
        return decode(bytes, null);
    }

    /**
     * Decodes bytes. With no {@code forced} encoding it works out the encoding from a byte order
     * mark, then by whether the bytes are valid UTF-8, and otherwise assumes Windows Latin-1. The
     * mark is kept in the result so a save writes it back. A forced encoding is used as given; a
     * byte order mark that matches it is dropped from the text and remembered.
     */
    static Decoded decode(byte[] bytes, TextEncoding forced) {
        TextEncoding enc;
        int skip = 0;
        TextEncoding marked = TextEncoding.fromByteOrderMark(bytes);
        if (forced != null) {
            boolean hasMark = marked != null && marked.charset().equals(forced.charset());
            enc = new TextEncoding(forced.charset(), hasMark || forced.bom());
            if (hasMark) skip = marked.bomBytes().length;
        } else if (marked != null) {
            enc = marked;
            skip = marked.bomBytes().length;
        } else if (isValidUtf8(bytes)) {
            enc = TextEncoding.UTF_8;
        } else {
            enc = TextEncoding.WINDOWS_1252;
        }
        String text = new String(bytes, skip, bytes.length - skip, enc.charset());
        String eol = text.contains(CRLF) ? CRLF : text.contains(CR) ? CR : text.contains(LF) ? LF : systemLineEnding();
        return new Decoded(text.replace(CRLF, LF).replace(CR, LF), enc, eol);
    }

    private static boolean isValidUtf8(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    /** True if every character of the text exists in the character set. */
    static boolean canEncode(String text, Charset cs) {
        return cs.newEncoder().canEncode(text);
    }

    /**
     * The bytes to store for text whose line breaks are {@code \n}: the byte order mark if the encoding
     * has one, then the text with the chosen line ending. Characters the set cannot hold become '?'.
     */
    static byte[] encode(String text, TextEncoding enc, String lineEnding) {
        String s = LF.equals(lineEnding) ? text : text.replace(LF, lineEnding);
        byte[] body;
        try {
            CharsetEncoder encoder = enc.charset().newEncoder()
                    .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
            // '?' as a single byte is not valid in every encoding (UTF-16 needs two bytes); those keep
            // the encoder's own replacement character
            byte[] question = {'?'};
            if (encoder.isLegalReplacement(question)) encoder.replaceWith(question);
            ByteBuffer buf = encoder.encode(CharBuffer.wrap(s));
            body = new byte[buf.remaining()];
            buf.get(body);
        } catch (CharacterCodingException e) {
            body = s.getBytes(enc.charset());
        }
        byte[] mark = enc.bomBytes();
        if (mark.length == 0) return body;
        byte[] out = new byte[mark.length + body.length];
        System.arraycopy(mark, 0, out, 0, mark.length);
        System.arraycopy(body, 0, out, mark.length, body.length);
        return out;
    }
}
