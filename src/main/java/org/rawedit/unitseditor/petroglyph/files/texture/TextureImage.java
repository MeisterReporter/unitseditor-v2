package org.rawedit.unitseditor.petroglyph.files.texture;

import java.awt.image.BufferedImage;

/**
 * An image in straight (not premultiplied) ARGB, top row first. The pixels are shared, not copied; treat them as
 * read-only.
 */
public record TextureImage(int width, int height, int[] pixels) {

    public TextureImage {
        if (width <= 0 || height <= 0 || pixels.length < (long) width * height) {
            throw new IllegalArgumentException("Invalid image %dx%d with %d pixels"
                    .formatted(width, height, pixels.length));
        }
    }

    public static TextureImage of(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        return new TextureImage(width, height, image.getRGB(0, 0, width, height, null, 0, width));
    }

    public BufferedImage toBufferedImage(boolean withAlpha) {
        BufferedImage image = new BufferedImage(
                width, height, withAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB
        );
        image.setRGB(0, 0, width, height, pixels, 0, width);
        return image;
    }

    /**
     * Whether any pixel is not fully opaque.
     */
    public boolean isTranslucent() {
        for (int pixel : pixels) {
            if (pixel >>> 24 != 0xFF) {
                return true;
            }
        }
        return false;
    }

    public boolean isPowerOfTwo() {
        return Integer.bitCount(width) == 1 && Integer.bitCount(height) == 1;
    }

    public TextureImage flipHorizontally() {
        int[] result = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                result[y * width + x] = pixels[y * width + width - 1 - x];
            }
        }
        return new TextureImage(width, height, result);
    }

    public TextureImage flipVertically() {
        int[] result = new int[width * height];
        for (int y = 0; y < height; y++) {
            System.arraycopy(pixels, (height - 1 - y) * width, result, y * width, width);
        }
        return new TextureImage(width, height, result);
    }

    /**
     * Rotates by 90 degrees.
     */
    public TextureImage rotate(boolean clockwise) {
        int[] result = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int targetX = clockwise ? height - 1 - y : y;
                int targetY = clockwise ? x : width - 1 - x;
                result[targetY * height + targetX] = pixels[y * width + x];
            }
        }
        return new TextureImage(height, width, result);
    }
}
