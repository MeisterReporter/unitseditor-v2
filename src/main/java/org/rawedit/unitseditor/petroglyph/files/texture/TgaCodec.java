package org.rawedit.unitseditor.petroglyph.files.texture;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Reads and writes TGA images. Reads colour mapped, true colour and grey images with 8 to 32 bits, raw or run length
 * encoded, with any origin; writes true colour with 24 or 32 bits.
 */
public final class TgaCodec {

    private static final int HEADER_SIZE = 18;

    /**
     * A decoded image with the properties needed to write it the same way.
     *
     * @param bits    bits per pixel
     * @param rle     run length encoded
     * @param topDown first row on top
     */
    public record Decoded(TextureImage image, int bits, boolean rle, boolean topDown) {
    }

    private TgaCodec() {
    }

    private static int u8(byte[] data, int offset) {
        return data[offset] & 0xFF;
    }

    private static int u16(byte[] data, int offset) {
        return u8(data, offset) | u8(data, offset + 1) << 8;
    }

    /**
     * TGA has no signature, this checks the header for plausible values.
     */
    static boolean isTga(byte[] data) {
        if (data.length < HEADER_SIZE) {
            return false;
        }
        int type = u8(data, 2);
        int bits = u8(data, 16);
        return u8(data, 1) <= 1 && (type >= 1 && type <= 3 || type >= 9 && type <= 11)
                && (bits == 8 || bits == 15 || bits == 16 || bits == 24 || bits == 32)
                && u16(data, 12) > 0 && u16(data, 14) > 0;
    }

    public static Decoded read(byte[] data) throws IOException {
        if (!isTga(data)) {
            throw new IOException("Not a TGA image");
        }
        int type = u8(data, 2);
        boolean rle = type >= 9;
        int kind = type & 7; // 1 colour mapped, 2 true colour, 3 grey
        int mapOrigin = u16(data, 3);
        int mapLength = u8(data, 1) == 1 ? u16(data, 5) : 0;
        int mapBits = u8(data, 7);
        int width = u16(data, 12);
        int height = u16(data, 14);
        int bits = u8(data, 16);
        int descriptor = u8(data, 17);
        int bytes = (bits + 7) / 8;

        int position = HEADER_SIZE + u8(data, 0);
        int[] map = null;
        if (mapLength > 0) {
            int mapBytes = (mapBits + 7) / 8;
            if (position + (long) mapLength * mapBytes > data.length) {
                throw new IOException("The colour map of the TGA image is truncated");
            }
            map = new int[mapLength];
            for (int i = 0; i < mapLength; i++) {
                map[i] = color(data, position + i * mapBytes, mapBits);
            }
            position += mapLength * mapBytes;
        }
        if (kind == 1 && (map == null || bits != 8)) {
            throw new IOException("The TGA image has no usable colour map");
        }

        int[] pixels = new int[width * height];
        if (rle) {
            int index = 0;
            while (index < pixels.length) {
                if (position >= data.length) {
                    throw new IOException("The TGA image is truncated");
                }
                int packet = u8(data, position++);
                int count = Math.min((packet & 0x7F) + 1, pixels.length - index);
                boolean run = (packet & 0x80) != 0;
                if (position + (long) (run ? 1 : count) * bytes > data.length) {
                    throw new IOException("The TGA image is truncated");
                }
                if (run) {
                    Arrays.fill(pixels, index, index + count, pixel(data, position, kind, bits, map, mapOrigin));
                    position += bytes;
                } else {
                    for (int i = 0; i < count; i++, position += bytes) {
                        pixels[index + i] = pixel(data, position, kind, bits, map, mapOrigin);
                    }
                }
                index += count;
            }
        } else {
            if (position + (long) pixels.length * bytes > data.length) {
                throw new IOException("The TGA image is truncated");
            }
            for (int i = 0; i < pixels.length; i++, position += bytes) {
                pixels[i] = pixel(data, position, kind, bits, map, mapOrigin);
            }
        }

        // 32 bits without declared alpha bits: the channel counts unless it is empty
        if (bits == 32 && (descriptor & 15) == 0) {
            boolean empty = true;
            for (int i = 0; i < pixels.length && empty; i++) {
                empty = pixels[i] >>> 24 == 0;
            }
            if (empty) {
                for (int i = 0; i < pixels.length; i++) {
                    pixels[i] |= 0xFF000000;
                }
            }
        }

        TextureImage image = new TextureImage(width, height, pixels);
        boolean topDown = (descriptor & 0x20) != 0;
        if (!topDown) {
            image = image.flipVertically();
        }
        if ((descriptor & 0x10) != 0) {
            image = image.flipHorizontally();
        }
        return new Decoded(image, bits, rle, topDown);
    }

    private static int pixel(byte[] data, int position, int kind, int bits, int[] map, int mapOrigin) {
        if (kind == 1) {
            int index = u8(data, position) - mapOrigin;
            return index >= 0 && index < map.length ? map[index] : 0xFF000000;
        }
        if (kind == 3) {
            int grey = u8(data, position);
            int alpha = bits == 16 ? u8(data, position + 1) : 0xFF;
            return alpha << 24 | grey * 0x010101;
        }
        return color(data, position, bits);
    }

    private static int color(byte[] data, int position, int bits) {
        if (bits == 15 || bits == 16) {
            int value = u16(data, position);
            int r = value >> 10 & 31;
            int g = value >> 5 & 31;
            int b = value & 31;
            return 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 3 | g >> 2) << 8 | (b << 3 | b >> 2);
        }
        if (bits == 8) {
            return 0xFF000000 | u8(data, position) * 0x010101;
        }
        int alpha = bits == 32 ? u8(data, position + 3) : 0xFF;
        return alpha << 24 | u8(data, position + 2) << 16 | u8(data, position + 1) << 8 | u8(data, position);
    }

    /**
     * Writes an image.
     *
     * @param alpha   32 bits with alpha, otherwise 24 bits
     * @param rle     run length encode the rows
     * @param topDown store the top row first (otherwise the bottom row, the usual order of the format)
     */
    public static byte[] write(TextureImage image, boolean alpha, boolean rle, boolean topDown) {
        int width = image.width();
        int height = image.height();
        int bytes = alpha ? 4 : 3;
        ByteArrayOutputStream out = new ByteArrayOutputStream(HEADER_SIZE + (rle ? width * height
                : width * height * bytes));
        byte[] header = new byte[HEADER_SIZE];
        header[2] = (byte) (rle ? 10 : 2);
        header[12] = (byte) width;
        header[13] = (byte) (width >> 8);
        header[14] = (byte) height;
        header[15] = (byte) (height >> 8);
        header[16] = (byte) (bytes * 8);
        header[17] = (byte) ((alpha ? 8 : 0) | (topDown ? 0x20 : 0));
        out.writeBytes(header);

        byte[] row = new byte[width * bytes + (width + 127) / 128 + 1];
        for (int y = 0; y < height; y++) {
            int source = (topDown ? y : height - 1 - y) * width;
            int length = rle ? encodeRow(image.pixels(), source, width, alpha, row)
                    : copyRow(image.pixels(), source, width, alpha, row, 0);
            out.write(row, 0, length);
        }
        return out.toByteArray();
    }

    private static int copyRow(int[] pixels, int source, int count, boolean alpha, byte[] out, int position) {
        for (int x = 0; x < count; x++) {
            int pixel = pixels[source + x];
            out[position++] = (byte) pixel;
            out[position++] = (byte) (pixel >> 8);
            out[position++] = (byte) (pixel >> 16);
            if (alpha) {
                out[position++] = (byte) (pixel >> 24);
            }
        }
        return position;
    }

    private static int encodeRow(int[] pixels, int source, int width, boolean alpha, byte[] out) {
        int mask = alpha ? -1 : 0xFFFFFF;
        int position = 0;
        int x = 0;
        while (x < width) {
            int run = 1;
            while (run < 128 && x + run < width
                    && (pixels[source + x + run] & mask) == (pixels[source + x] & mask)) {
                run++;
            }
            if (run > 1) {
                out[position++] = (byte) (0x80 | run - 1);
                position = copyRow(pixels, source + x, 1, alpha, out, position);
                x += run;
                continue;
            }
            // Raw pixels until three equal ones follow; splitting for a run of two would not save anything
            int count = 1;
            while (count < 128 && x + count < width) {
                int next = source + x + count;
                if (x + count + 2 < width && (pixels[next] & mask) == (pixels[next + 1] & mask)
                        && (pixels[next] & mask) == (pixels[next + 2] & mask)) {
                    break;
                }
                count++;
            }
            out[position++] = (byte) (count - 1);
            position = copyRow(pixels, source + x, count, alpha, out, position);
            x += count;
        }
        return position;
    }
}
