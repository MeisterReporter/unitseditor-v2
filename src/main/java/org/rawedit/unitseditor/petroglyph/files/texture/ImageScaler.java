package org.rawedit.unitseditor.petroglyph.files.texture;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Resizes images and builds mip chains.
 * <p>
 * The four channels are filtered independently, without weighting the colour by alpha: in textures of the game the alpha
 * channel is often no transparency but a team colour mask or gloss, and the colour below alpha 0 is visible then.
 */
public final class ImageScaler {

    private ImageScaler() {
    }

    /**
     * Resizes with a triangle filter that covers all source pixels when shrinking.
     */
    public static TextureImage resize(TextureImage image, int width, int height) {
        if (image.width() == width && image.height() == height) {
            return image;
        }
        Weights horizontal = new Weights(image.width(), width);
        Weights vertical = new Weights(image.height(), height);
        int sourceWidth = image.width();
        int[] source = image.pixels();
        float[] rows = new float[width * image.height() * 4];
        IntStream.range(0, image.height()).parallel().forEach(y -> {
            for (int x = 0; x < width; x++) {
                float a = 0, r = 0, g = 0, b = 0;
                int first = horizontal.first[x];
                float[] weights = horizontal.weights[x];
                for (int i = 0; i < weights.length; i++) {
                    int pixel = source[y * sourceWidth + first + i];
                    float weight = weights[i];
                    a += (pixel >>> 24) * weight;
                    r += (pixel >> 16 & 0xFF) * weight;
                    g += (pixel >> 8 & 0xFF) * weight;
                    b += (pixel & 0xFF) * weight;
                }
                int out = (y * width + x) * 4;
                rows[out] = a;
                rows[out + 1] = r;
                rows[out + 2] = g;
                rows[out + 3] = b;
            }
        });
        int[] result = new int[width * height];
        IntStream.range(0, height).parallel().forEach(y -> {
            int first = vertical.first[y];
            float[] weights = vertical.weights[y];
            for (int x = 0; x < width; x++) {
                float a = 0, r = 0, g = 0, b = 0;
                for (int i = 0; i < weights.length; i++) {
                    int in = ((first + i) * width + x) * 4;
                    float weight = weights[i];
                    a += rows[in] * weight;
                    r += rows[in + 1] * weight;
                    g += rows[in + 2] * weight;
                    b += rows[in + 3] * weight;
                }
                result[y * width + x] = round(a) << 24 | round(r) << 16 | round(g) << 8 | round(b);
            }
        });
        return new TextureImage(width, height, result);
    }

    private static int round(float value) {
        return Math.max(0, Math.min(255, (int) (value + 0.5f)));
    }

    /**
     * The image and all smaller levels down to 1x1, each half the size of the previous one.
     */
    public static List<TextureImage> mipChain(TextureImage image) {
        List<TextureImage> levels = new ArrayList<>();
        levels.add(image);
        while (image.width() > 1 || image.height() > 1) {
            image = resize(image, Math.max(image.width() / 2, 1), Math.max(image.height() / 2, 1));
            levels.add(image);
        }
        return levels;
    }

    /**
     * The power of two closest to a size (on a logarithmic scale, so 768 becomes 1024 and 700 becomes 512).
     */
    public static int nearestPowerOfTwo(int size) {
        int lower = Integer.highestOneBit(Math.max(size, 1));
        return (double) size / lower < Math.sqrt(2) ? lower : lower * 2;
    }

    private static final class Weights {
        final int[] first;
        final float[][] weights;

        Weights(int sourceSize, int targetSize) {
            first = new int[targetSize];
            weights = new float[targetSize][];
            double scale = (double) sourceSize / targetSize;
            // An exact halving is a plain average of two pixels; the wider triangle would blur the mips
            boolean box = sourceSize % targetSize == 0;
            double radius = box ? scale / 2 : Math.max(scale, 1);
            for (int i = 0; i < targetSize; i++) {
                double center = (i + 0.5) * scale;
                int begin = Math.max((int) Math.floor(center - radius + (box ? 0.5 : 0)), 0);
                int end = Math.min((int) Math.ceil(center + radius - (box ? 0.5 : 0)), sourceSize);
                float[] values = new float[Math.max(end - begin, 1)];
                double sum = 0;
                for (int k = 0; k < values.length; k++) {
                    double distance = Math.abs(begin + k + 0.5 - center);
                    double weight = box ? 1 : Math.max(0, 1 - distance / radius);
                    values[k] = (float) weight;
                    sum += weight;
                }
                for (int k = 0; k < values.length; k++) {
                    values[k] = sum > 0 ? (float) (values[k] / sum) : 1f / values.length;
                }
                first[i] = begin;
                weights[i] = values;
            }
        }
    }
}
