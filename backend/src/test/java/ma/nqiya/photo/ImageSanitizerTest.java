package ma.nqiya.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import ma.nqiya.common.exception.ApiException;
import org.junit.jupiter.api.Test;

class ImageSanitizerTest {

    @Test
    void reEncodesAndDownscalesLargePhotos() throws IOException {
        byte[] png = encode(gradient(3200, 1600), "png");
        ImageSanitizer.CleanImage clean = ImageSanitizer.sanitize(png);
        BufferedImage out = ImageIO.read(new ByteArrayInputStream(clean.jpeg()));
        assertThat(ImageSanitizer.isJpeg(clean.jpeg())).isTrue();
        assertThat(out.getWidth()).isEqualTo(ImageSanitizer.MAX_SIDE);
        assertThat(out.getHeight()).isEqualTo(800);
    }

    @Test
    void dropsMetadataAndTrailingPayloads() throws IOException {
        byte[] jpeg = encode(gradient(200, 100), "jpeg");
        byte[] withPayload = concat(jpeg, "<?php system($_GET['c']); ?>".getBytes(StandardCharsets.US_ASCII));
        byte[] clean = ImageSanitizer.sanitize(withPayload).jpeg();
        assertThat(new String(clean, StandardCharsets.ISO_8859_1)).doesNotContain("php");
    }

    @Test
    void refusesFilesThatAreNotJpegOrPng() {
        byte[] gif = "GIF89a....".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> ImageSanitizer.sanitize(gif)).isInstanceOf(ApiException.class)
                .hasMessageContaining("JPEG or PNG");
        byte[] truncated = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01};
        assertThatThrownBy(() -> ImageSanitizer.sanitize(truncated)).isInstanceOf(ApiException.class);
    }

    @Test
    void perceptualHashSurvivesRecompressionButSeparatesDifferentPictures() throws IOException {
        BufferedImage a = gradient(400, 300);
        long original = ImageSanitizer.sanitize(encode(a, "png")).dhash();
        long recompressed = ImageSanitizer.sanitize(ImageSanitizer.sanitize(encode(a, "jpeg")).jpeg()).dhash();
        assertThat(Long.bitCount(original ^ recompressed)).isLessThanOrEqualTo(4);

        BufferedImage b = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 300; y++) {
            for (int x = 0; x < 400; x++) {
                b.setRGB(x, y, ((x / 50 + y / 50) % 2 == 0) ? 0xFFFFFF : 0x000000);
            }
        }
        long other = ImageSanitizer.sanitize(encode(b, "png")).dhash();
        assertThat(Long.bitCount(original ^ other)).isGreaterThan(10);
    }

    private static BufferedImage gradient(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = (int) (255.0 * Math.abs(Math.sin(x / 40.0) * Math.cos(y / 30.0)));
                img.setRGB(x, y, (v << 16) | ((255 - v) << 8) | (x * 255 / w));
            }
        }
        return img;
    }

    private static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }
}
