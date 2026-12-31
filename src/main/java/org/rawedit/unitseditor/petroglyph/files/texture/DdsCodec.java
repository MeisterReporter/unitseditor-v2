package org.rawedit.unitseditor.petroglyph.files.texture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes DirectDraw Surface files.
 * <p>
 * Reads DXT1 to DXT5, all uncompressed formats described by bit masks (8 to 32 bits), cube maps and volume textures;
 * writes two-dimensional textures with DXT1, DXT3, DXT5, A8R8G8B8 and R8G8B8.
 */
public final class DdsCodec {

    private static final int HEADER_SIZE = 128;

    private static final int FLAG_MIP_COUNT = 0x20000;
    private static final int PIXEL_ALPHA = 0x1;
    private static final int PIXEL_ALPHA_ONLY = 0x2;
    private static final int PIXEL_FOURCC = 0x4;
    private static final int PIXEL_RGB = 0x40;
    private static final int PIXEL_LUMINANCE = 0x20000;
    private static final int CAPS2_CUBE = 0x200;
    private static final int CAPS2_VOLUME = 0x200000;

    private static final int MAXIMUM_SIZE = 16384;

    private DdsCodec() {
    }

    public static TextureFile read(byte[] data) throws IOException {
        if (data.length < HEADER_SIZE || data[0] != 'D' || data[1] != 'D' || data[2] != 'S' || data[3] != ' ') {
            throw new IOException("Not a DDS file");
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int height = in.getInt(12);
        int width = in.getInt(16);
        int depth = in.getInt(24);
        int pixelFlags = in.getInt(80);
        int caps2 = in.getInt(112);
        if (width <= 0 || height <= 0 || width > MAXIMUM_SIZE || height > MAXIMUM_SIZE) {
            throw new IOException("Implausible texture size %dx%d".formatted(width, height));
        }
        int declaredLevels = (in.getInt(8) & FLAG_MIP_COUNT) != 0 ? Math.max(in.getInt(28), 1) : 1;
        int possibleLevels = 32 - Integer.numberOfLeadingZeros(Math.max(width, height));
        int levels = Math.min(declaredLevels, possibleLevels);

        TextureFormat format;
        String formatName;
        Masks masks = null;
        if ((pixelFlags & PIXEL_FOURCC) != 0) {
            String fourCC = new String(data, 84, 4, StandardCharsets.ISO_8859_1);
            format = switch (fourCC) {
                case "DXT1" -> TextureFormat.DXT1;
                case "DXT2", "DXT3" -> TextureFormat.DXT3;
                case "DXT4", "DXT5" -> TextureFormat.DXT5;
                default -> throw new IOException("Unsupported DDS format '%s'".formatted(fourCC.trim()));
            };
            formatName = fourCC;
        } else {
            masks = new Masks(in, pixelFlags);
            formatName = masks.name();
            format = switch (formatName) {
                case "A8R8G8B8" -> TextureFormat.ARGB8;
                case "R8G8B8" -> TextureFormat.RGB8;
                default -> TextureFormat.OTHER;
            };
        }

        boolean cube = (caps2 & CAPS2_CUBE) != 0;
        boolean volume = (caps2 & CAPS2_VOLUME) != 0 && depth > 1;
        int faces = cube ? Integer.bitCount(caps2 & 0xFC00) : 1;
        if (cube && faces == 0) {
            faces = 6;
        }

        List<List<TextureImage>> surfaces = new ArrayList<>();
        int position = HEADER_SIZE;
        if (volume) {
            // Every level holds all of its slices, their number halves as well; only level 0 is shown
            for (int slice = 0; slice < depth; slice++) {
                int size = levelSize(format, masks, width, height);
                if (position + (long) size > data.length) break;
                surfaces.add(List.of(level(data, position, format, masks, width, height)));
                position += size;
            }
        } else {
            for (int face = 0; face < faces; face++) {
                List<TextureImage> images = new ArrayList<>();
                for (int level = 0; level < levels; level++) {
                    int w = Math.max(width >> level, 1);
                    int h = Math.max(height >> level, 1);
                    int size = levelSize(format, masks, w, h);
                    if (position + (long) size > data.length) break; // keep the complete levels
                    images.add(level(data, position, format, masks, w, h));
                    position += size;
                }
                if (images.isEmpty()) break;
                surfaces.add(List.copyOf(images));
            }
        }
        if (surfaces.isEmpty()) {
            throw new IOException("The DDS file is truncated");
        }
        return new TextureFile(TextureContainer.DDS, format, formatName, List.copyOf(surfaces), cube, volume,
                false, false);
    }

    private static int levelSize(TextureFormat format, Masks masks, int width, int height) {
        return masks == null ? BlockCompression.size(format, width, height) : width * height * masks.bytes;
    }

    private static TextureImage level(byte[] data, int position, TextureFormat format, Masks masks, int width,
                                      int height) {
        int[] pixels = masks == null ? BlockCompression.decode(format, data, position, width, height)
                : masks.decode(data, position, width * height);
        return new TextureImage(width, height, pixels);
    }

    /**
     * An uncompressed pixel format described by one bit mask per channel.
     */
    private static final class Masks {
        final int bytes;
        final int bits;
        final int red;
        final int green;
        final int blue;
        final int alpha;
        final boolean luminance;

        Masks(ByteBuffer in, int flags) throws IOException {
            bits = in.getInt(88);
            if (bits != 8 && bits != 16 && bits != 24 && bits != 32) {
                throw new IOException("Unsupported DDS format with %d bits".formatted(bits));
            }
            bytes = bits / 8;
            luminance = (flags & PIXEL_LUMINANCE) != 0;
            boolean alphaOnly = (flags & PIXEL_ALPHA_ONLY) != 0;
            red = alphaOnly ? 0 : in.getInt(92);
            green = alphaOnly ? 0 : luminance ? red : in.getInt(96);
            blue = alphaOnly ? 0 : luminance ? red : in.getInt(100);
            alpha = (flags & (PIXEL_ALPHA | PIXEL_ALPHA_ONLY)) != 0 ? in.getInt(104) : 0;
            if ((flags & PIXEL_RGB) == 0 && !luminance && !alphaOnly) {
                throw new IOException("Unsupported DDS format (flags 0x%X)".formatted(flags));
            }
        }

        private static int[] table(int mask) {
            // Scales all values of a channel to 8 bits; masks are never wider than that in practice
            int bits = Integer.bitCount(mask);
            if (bits == 0 || bits > 12) return null;
            int maximum = (1 << bits) - 1;
            int[] table = new int[maximum + 1];
            for (int i = 0; i <= maximum; i++) {
                table[i] = (i * 255 + maximum / 2) / maximum;
            }
            return table;
        }

        private static int channel(int value, int mask, int[] table, int missing) {
            return table == null ? missing : table[(value & mask) >>> Integer.numberOfTrailingZeros(mask)];
        }

        int[] decode(byte[] data, int position, int count) {
            int[] r = table(red);
            int[] g = table(green);
            int[] b = table(blue);
            int[] a = table(alpha);
            int[] pixels = new int[count];
            for (int i = 0; i < count; i++) {
                int value = 0;
                for (int k = 0; k < bytes; k++) {
                    value |= (data[position++] & 0xFF) << k * 8;
                }
                pixels[i] = channel(value, alpha, a, 255) << 24 | channel(value, red, r, 0) << 16
                        | channel(value, green, g, 0) << 8 | channel(value, blue, b, 0);
            }
            return pixels;
        }

        /**
         * The Direct3D name, channels from the highest to the lowest bit.
         */
        String name() {
            if (luminance) {
                return (alpha != 0 ? "A" + Integer.bitCount(alpha) : "") + "L" + Integer.bitCount(red);
            }
            StringBuilder name = new StringBuilder();
            int used = red | green | blue | alpha;
            for (int bit = bits - 1; bit >= 0; ) {
                int mask = 1 << bit;
                char letter = (alpha & mask) != 0 ? 'A' : (red & mask) != 0 ? 'R' : (green & mask) != 0 ? 'G'
                        : (blue & mask) != 0 ? 'B' : 'X';
                int channel = switch (letter) {
                    case 'A' -> alpha;
                    case 'R' -> red;
                    case 'G' -> green;
                    case 'B' -> blue;
                    default -> ~used;
                };
                int count = 0;
                while (bit >= 0 && (channel & 1 << bit) != 0) {
                    count++;
                    bit--;
                }
                name.append(letter).append(count);
            }
            return name.toString();
        }
    }

    /**
     * Writes a two-dimensional texture.
     *
     * @param format  any format except {@link TextureFormat#OTHER}
     * @param mipMaps whether to generate all smaller levels
     */
    public static byte[] write(TextureImage image, TextureFormat format, boolean mipMaps) {
        if (format == TextureFormat.OTHER) {
            throw new IllegalArgumentException("Not a writable format");
        }
        List<TextureImage> levels = mipMaps ? ImageScaler.mipChain(image) : List.of(image);
        List<byte[]> encoded = levels.parallelStream().map(level -> encode(level, format)).toList();
        int size = HEADER_SIZE;
        for (byte[] level : encoded) {
            size += level.length;
        }
        ByteBuffer out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        out.put(new byte[]{'D', 'D', 'S', ' '});
        out.putInt(124);
        // Caps, height, width and pixel format are always valid
        int flags = 0x1 | 0x2 | 0x4 | 0x1000 | (format.isCompressed() ? 0x80000 : 0x8);
        out.putInt(flags | (mipMaps ? FLAG_MIP_COUNT : 0));
        out.putInt(image.height());
        out.putInt(image.width());
        out.putInt(format.isCompressed() ? encoded.getFirst().length : image.width() * format.bitsPerPixel() / 8);
        out.putInt(0); // depth
        out.putInt(mipMaps ? levels.size() : 0);
        out.position(76);
        out.putInt(32);
        if (format.isCompressed()) {
            out.putInt(PIXEL_FOURCC);
            out.put(format.name().getBytes(StandardCharsets.US_ASCII));
            out.position(out.position() + 20);
        } else {
            boolean alpha = format == TextureFormat.ARGB8;
            out.putInt(PIXEL_RGB | (alpha ? PIXEL_ALPHA : 0));
            out.putInt(0);
            out.putInt(format.bitsPerPixel());
            out.putInt(0xFF0000).putInt(0xFF00).putInt(0xFF).putInt(alpha ? 0xFF000000 : 0);
        }
        out.putInt(0x1000 | (mipMaps ? 0x8 | 0x400000 : 0)); // texture, complex, mip map
        out.position(HEADER_SIZE);
        encoded.forEach(out::put);
        return out.array();
    }

    private static byte[] encode(TextureImage image, TextureFormat format) {
        if (format.isCompressed()) {
            return BlockCompression.encode(format, image);
        }
        int bytes = format.bitsPerPixel() / 8;
        byte[] data = new byte[image.width() * image.height() * bytes];
        int position = 0;
        for (int i = 0; i < image.width() * image.height(); i++) {
            int pixel = image.pixels()[i];
            data[position++] = (byte) pixel;
            data[position++] = (byte) (pixel >> 8);
            data[position++] = (byte) (pixel >> 16);
            if (bytes == 4) {
                data[position++] = (byte) (pixel >> 24);
            }
        }
        return data;
    }
}
