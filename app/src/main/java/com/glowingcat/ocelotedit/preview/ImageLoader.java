/*
 * (c) 2026 Glowing Cat Software
 */
package com.glowingcat.ocelotedit.preview;

import com.twelvemonkeys.imageio.stream.ByteArrayImageInputStream;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

/**
 * Decodes a bitmap image from bytes: PNG, JPEG, GIF and BMP from Java itself, and WebP, TIFF, PSD, ICO,
 * CUR, ICNS, TGA and PNM from the TwelveMonkeys plug-ins. HEIC, AVIF and JPEG 2000 are converted by an installed
 * program, see {@link ExternalImageDecoder}. An image too big to hold in memory is read at a
 * reduced size, and one that is absurdly big is refused before any of it is decoded.
 */
public final class ImageLoader {

    private ImageLoader() {}

    static {
        // Decode from the byte array, not from temporary files
        ImageIO.setUseCache(false);
    }

    /** Above this many pixels an image is read at a reduced size. */
    public static final long DECODE_PIXELS = 25_000_000L;
    /** Above this many pixels, as the file declares them, an image is not opened at all. */
    public static final long REFUSE_PIXELS = 2_000_000_000L;

    /**
     * The decoded image.
     *
     * @param image       the pixels, possibly reduced
     * @param format      the format's name, such as "png" or "JPEG"
     * @param width       the width in pixels of the image as stored
     * @param height      the height in pixels of the image as stored
     * @param reducedBy   1 if the image is whole size, otherwise the factor it was reduced by when read
     * @param frames      how many images the file holds, or 0 if not known; the first (or largest icon) is shown
     */
    public record Loaded(BufferedImage image, String format, int width, int height, int reducedBy, int frames) { }

    public static Loaded load(byte[] data) throws IOException {
        return load(data, DECODE_PIXELS, REFUSE_PIXELS);
    }

    /** As {@link #load(byte[])} with other limits, so tests need not build enormous images. */
    static Loaded load(byte[] data, long decodePixels, long refusePixels) throws IOException {
        // A stream over the array that can seek anywhere: some formats (TGA) read the end of the file first
        try (ImageInputStream in = new ByteArrayImageInputStream(data)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                // HEIC, AVIF and JPEG 2000 have no Java decoder: an installed converter may be able to
                ExternalImageDecoder.Format external = ExternalImageDecoder.sniff(data);
                if (external != null) return ExternalImageDecoder.load(data, external, decodePixels, refusePixels);
                throw new IOException("This is not an image format that can be shown");
            }
            ImageReader reader = readers.next();
            try {
                // Some formats (TGA) look at the end of the file, so the stream must be able to go back
                reader.setInput(in, false, true);
                String format = reader.getFormatName();
                int frames = safeImageCount(reader, false);
                int index = pick(reader, format, frames);
                if (index > 0 && frames < index + 1) frames = index + 1;
                int w = reader.getWidth(index);
                int h = reader.getHeight(index);
                if ((long) w * h > refusePixels) {
                    throw new IOException(String.format(Locale.US, "The image is %,d \u00d7 %,d pixels, too large to open", w, h));
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int reduce = 1;
                if ((long) w * h > decodePixels) {
                    reduce = (int) Math.ceil(Math.sqrt((double) w * h / decodePixels));
                    param.setSourceSubsampling(reduce, reduce, 0, 0);
                }
                BufferedImage img;
                try {
                    img = reader.read(index, param);
                } catch (OutOfMemoryError e) {
                    throw new IOException(String.format(Locale.US, "Not enough memory to show an image of %,d \u00d7 %,d pixels", w, h));
                }
                if (img == null) throw new IOException("The image could not be decoded");
                return new Loaded(img, format, w, h, reduce, frames);
            } catch (IllegalArgumentException | IndexOutOfBoundsException | NullPointerException e) {
                // Damaged files make some decoders throw instead of reporting an error
                throw new IOException("The image data is damaged: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            } finally {
                reader.dispose();
            }
        }
    }

    private static int safeImageCount(ImageReader reader, boolean search) {
        try {
            return Math.max(0, reader.getNumImages(search));
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** An icon file holds the same picture at several sizes: show the biggest. Anything else: the first. */
    private static int pick(ImageReader reader, String format, int frames) throws IOException {
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        boolean icon = f.contains("ico") || f.contains("cur") || f.contains("icns");
        if (!icon) return 0;
        // Counting an icon's pictures means reading its directory, which is cheap; a long animation is not scanned
        frames = Math.max(frames, safeImageCount(reader, true));
        if (frames <= 1) return 0;
        int best = 0;
        long bestArea = -1;
        for (int i = 0; i < frames; i++) {
            long area = (long) reader.getWidth(i) * reader.getHeight(i);
            if (area > bestArea) {
                bestArea = area;
                best = i;
            }
        }
        return best;
    }
}
