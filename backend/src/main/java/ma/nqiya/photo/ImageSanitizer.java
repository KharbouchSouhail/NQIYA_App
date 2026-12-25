package ma.nqiya.photo;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import ma.nqiya.common.exception.ApiException;

/**
 * Turns an untrusted upload into a clean JPEG:
 * <ul>
 *   <li>the format is detected from the file's magic bytes, never from the client's Content-Type;</li>
 *   <li>dimensions are checked before decoding, so a tiny file can't expand into gigabytes (decompression bomb);</li>
 *   <li>the pixels are re-encoded, which drops EXIF/XMP metadata such as the GPS position of the phone, and any
 *       payload hidden after the image data.</li>
 * </ul>
 * It also computes a perceptual hash used to detect the same picture being submitted twice.
 */
public final class ImageSanitizer {

    static final int MAX_SIDE = 1600;
    private static final int MAX_INPUT_SIDE = 12_000;
    private static final long MAX_INPUT_PIXELS = 50_000_000L;
    private static final float JPEG_QUALITY = 0.85f;

    private ImageSanitizer() {
    }

    public record CleanImage(byte[] jpeg, long dhash) {
    }

    public static CleanImage sanitize(byte[] raw) {
        if (!isJpeg(raw) && !isPng(raw)) {
            throw ApiException.badRequest("PHOTO_TYPE", "Only JPEG or PNG photos are accepted");
        }
        BufferedImage decoded = decode(raw);
        BufferedImage rgb = toRgb(decoded, MAX_SIDE);
        return new CleanImage(encodeJpeg(rgb), dHash(rgb));
    }

    static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    static boolean isPng(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length < sig.length) {
            return false;
        }
        for (int i = 0; i < sig.length; i++) {
            if (b[i] != sig[i]) {
                return false;
            }
        }
        return true;
    }

    private static BufferedImage decode(byte[] raw) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(raw))) {
            if (in == null) {
                throw unreadable();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw unreadable();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > MAX_INPUT_SIDE || h > MAX_INPUT_SIDE || (long) w * h > MAX_INPUT_PIXELS) {
                    throw ApiException.badRequest("PHOTO_TOO_LARGE", "The photo's dimensions are too large");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw unreadable();
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw unreadable();
        }
    }

    /** Draws onto a fresh RGB canvas (white behind transparency), scaled so the longest side fits {@code maxSide}. */
    private static BufferedImage toRgb(BufferedImage src, int maxSide) {
        double scale = Math.min(1.0, (double) maxSide / Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(src.getHeight() * scale));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] encodeJpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException e) {
            throw unreadable();
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /**
     * Difference hash: shrink to 9x8 grey pixels and record whether each pixel is brighter than its right neighbour.
     * Re-compressing, resizing or slightly recolouring a picture barely changes it, unlike a byte hash.
     */
    static long dHash(BufferedImage image) {
        BufferedImage grey = new BufferedImage(9, 8, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = grey.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, 9, 8, null);
        } finally {
            g.dispose();
        }
        long hash = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int left = grey.getRaster().getSample(x, y, 0);
                int right = grey.getRaster().getSample(x + 1, y, 0);
                hash = (hash << 1) | (left > right ? 1 : 0);
            }
        }
        return hash;
    }

    private static ApiException unreadable() {
        return ApiException.badRequest("PHOTO_UNREADABLE", "The photo could not be read");
    }
}
