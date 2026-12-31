/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Parses SVG for the preview. An SVG file can ask for other files and web addresses (images, fonts,
 * entities); none of that is followed, so opening a file never reads another file or makes a network request.
 */
public final class SvgLoader {

    private SvgLoader() {}

    static {
        // The parser prints a stack trace for every damaged file, and a file being typed is damaged most of the time
        java.util.logging.Logger.getLogger("com.github.weisj.jsvg").setLevel(java.util.logging.Level.OFF);
    }

    /**
     * The only references that are followed are {@code data:} addresses, which hold the resource inside the
     * SVG itself (an embedded picture). Everything else, a path or a web address, is left unresolved.
     */
    private static final ResourcePolicy EMBEDDED_ONLY = new ResourcePolicy() {
        @Override
        public URI resolveResourceURI(URI base, String uri) {
            if (uri == null || !uri.regionMatches(true, 0, "data:", 0, 5)) return null;
            try {
                return URI.create(uri.replaceAll("\\s", ""));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        @Override
        public URI resolveResourceURI(URI base, URI uri) {
            return uri != null && "data".equalsIgnoreCase(uri.getScheme()) ? uri : null;
        }
    };

    public static SVGDocument load(byte[] data) throws IOException {
        // An entity declaration can pull in a local file or blow up into gigabytes of text
        String head = new String(data, 0, Math.min(data.length, 1 << 20), StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
        if (head.contains("<!entity")) {
            throw new IOException("This SVG declares entities, which are not followed, so it is not shown");
        }
        LoaderContext context = LoaderContext.builder().externalResourcePolicy(EMBEDDED_ONLY).build();
        SVGDocument doc;
        try {
            doc = new SVGLoader().load(new ByteArrayInputStream(data), URI.create("file:///"), context);
        } catch (RuntimeException e) {
            throw new IOException("This is not a valid SVG: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
        if (doc == null) throw new IOException("This is not a valid SVG");
        return doc;
    }
}
