package net.npe.tga;

import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;
import org.rawedit.unitseditor.petroglyph.files.texture.TgaCodec;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * A TGA image whose pixels can be read and changed in areas.
 */
public class TGAFile {

    private int[] pixels;
    private int width;
    private int height;

    // Written as it was read
    private final boolean rle;
    private final boolean topDown;

    /**
     * @throws UncheckedIOException if the file cannot be read
     */
    public TGAFile(File file) {
        this(readUnchecked(file));
    }

    public TGAFile(byte[] data) throws IOException {
        this(TgaCodec.read(data));
    }

    private TGAFile(TgaCodec.Decoded decoded) {
        pixels = decoded.image().pixels();
        width = decoded.image().width();
        height = decoded.image().height();
        rle = decoded.rle();
        topDown = decoded.topDown();
    }

    private static TgaCodec.Decoded readUnchecked(File file) {
        try {
            return TgaCodec.read(Files.readAllBytes(file.toPath()));
        } catch (IOException e) {
            throw new UncheckedIOException("Reading %s failed: %s".formatted(file.getName(), e.getMessage()), e);
        }
    }

    /**
     * An area as image; parts outside are transparent.
     */
    public BufferedImage getImage(int x, int y, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, getPixels(x, y, width, height), 0, width);
        return image;
    }

    /**
     * The ARGB pixels of an area; parts outside are transparent.
     */
    public int[] getPixels(int x, int y, int width, int height) {
        int[] result = new int[width * height];
        int left = Math.max(x, 0);
        int right = Math.min(x + width, this.width);
        for (int row = Math.max(y, 0); row < Math.min(y + height, this.height) && left < right; row++) {
            System.arraycopy(pixels, row * this.width + left, result, (row - y) * width + left - x, right - left);
        }
        return result;
    }

    public void copyRow(int y, int[] target) {
        System.arraycopy(pixels, y * width, target, 0, width);
    }

    public void writeImage(int x, int y, int width, int height, int[] source) {
        for (int row = 0; row < height; row++) {
            System.arraycopy(source, row * width, pixels, (y + row) * this.width + x, width);
        }
    }

    /**
     * Changes the size; new areas are transparent, areas outside are cut off.
     */
    public void resize(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height) {
            return;
        }
        int[] resized;
        if (newWidth == width) {
            resized = Arrays.copyOf(pixels, newWidth * newHeight);
        } else {
            resized = new int[newWidth * newHeight];
            for (int y = 0; y < Math.min(height, newHeight); y++) {
                System.arraycopy(pixels, y * width, resized, y * newWidth, Math.min(width, newWidth));
            }
        }
        pixels = resized;
        width = newWidth;
        height = newHeight;
    }

    /**
     * The current pixels, shared and not copied.
     */
    public TextureImage toTextureImage() {
        return new TextureImage(width, height, pixels);
    }

    /**
     * Writes 32 bits with alpha in the row order and compression of the file that was read.
     */
    public void saveToFile(File file) throws IOException {
        Files.write(file.toPath(), TgaCodec.write(toTextureImage(), true, rle, topDown));
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
