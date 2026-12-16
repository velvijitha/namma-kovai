package com.nammakovai.storage;

import com.nammakovai.common.exception.InvalidFieldException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;

/**
 * Turns any uploaded photo into two clean JPEG files. Drawing the picture again instead of
 * keeping the original file has three benefits:
 * 1. Privacy: phone photos contain the GPS position where they were taken. It is gone afterwards.
 * 2. Safety: a file that only pretends to be a photo, or hides a script, does not survive.
 * 3. Speed: a 5 MB photo becomes a few hundred KB.
 */
@Component
public class ImageProcessor {

    private static final Set<String> FORMATS = Set.of("jpeg", "png");
    private static final long MAX_PIXELS = 25_000_000;
    private static final int FULL_SIZE = 1600;
    private static final int THUMBNAIL_SIZE = 480;

    public ProcessedImage process(byte[] file) {
        try {
            checkFormatAndSize(file);
            // Thumbnailator also reads the "which way is up" note of phone cameras and turns the photo.
            BufferedImage upright = Thumbnails.of(new ByteArrayInputStream(file)).scale(1).asBufferedImage();
            BufferedImage picture = onWhite(upright);
            return new ProcessedImage(toJpeg(picture, FULL_SIZE), toJpeg(picture, THUMBNAIL_SIZE));
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidFieldException known) {
                throw known;
            }
            throw new InvalidFieldException("file", "is damaged or not a supported photo");
        }
    }

    /**
     * Looks at the real content; the file name and type sent by the browser can lie. Only the
     * header is read here: a tiny file can claim 50,000 x 50,000 pixels, and opening it would
     * need 10 GB of memory.
     */
    private static void checkFormatAndSize(byte[] file) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new InvalidFieldException("file", "must be a JPEG or PNG photo");
            }
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new InvalidFieldException("file", "must be a JPEG or PNG photo");
                }
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new InvalidFieldException("file", "is too large (at most 25 megapixels)");
                }
            } finally {
                reader.dispose();
            }
        }
    }

    /** JPEG has no transparency. Without this, see-through parts of a PNG would turn black. */
    private static BufferedImage onWhite(BufferedImage image) {
        BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D canvas = result.createGraphics();
        canvas.drawImage(image, 0, 0, Color.WHITE, null);
        canvas.dispose();
        return result;
    }

    private static byte[] toJpeg(BufferedImage picture, int maxSide) throws IOException {
        // Never enlarge: a small photo would only get blurry.
        double scale = Math.min(1.0, (double) maxSide / Math.max(picture.getWidth(), picture.getHeight()));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thumbnails.of(picture).scale(scale).outputFormat("jpg").outputQuality(0.85).toOutputStream(output);
        return output.toByteArray();
    }
}
