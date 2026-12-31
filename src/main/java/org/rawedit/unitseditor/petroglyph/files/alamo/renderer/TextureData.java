package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.EXTTextureCompressionS3TC.*;
import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.opengl.GL42.GL_COMPRESSED_RGBA_BPTC_UNORM;

/**
 * A decoded texture file, ready to be uploaded. The first row of the picture comes first, as in Direct3D, so texture
 * coordinates need no change.
 * <p>
 * Decoding touches no OpenGL state and may run on any thread.
 */
final class TextureData {

    /**
     * One mipmap of one cube face (0 for other textures).
     */
    record Level(int face, int level, int width, int height, int depth, ByteBuffer pixels) {
    }

    private static final int DDS_MAGIC = 0x20534444;

    Dimension dimension = Dimension.TEXTURE_2D;
    boolean compressed;
    int internalFormat = GL_RGBA8;
    int format = GL_BGRA;
    int type = GL_UNSIGNED_BYTE;
    int levelCount = 1;
    final List<Level> levels = new ArrayList<>();

    private TextureData() {
    }

    /**
     * Decodes a file. The content decides about the format, not the name: mods rename textures.
     */
    static TextureData decode(byte[] bytes) throws IOException {
        if (bytes.length >= 128 && ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(0) == DDS_MAGIC) {
            return decodeDds(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN));
        }
        return decodeImage(bytes);
    }

    // ------
    // DDS --
    // ------

    private static TextureData decodeDds(ByteBuffer file) throws IOException {
        int height = file.getInt(12);
        int width = file.getInt(16);
        int depth = Math.max(file.getInt(24), 1);
        int mipmaps = Math.max(file.getInt(28), 1);
        int pixelFlags = file.getInt(80);
        int fourCC = file.getInt(84);
        int bitCount = file.getInt(88);
        int caps = file.getInt(112);
        int offset = 128;
        if (width <= 0 || height <= 0 || width > 32768 || height > 32768 || depth > 4096) {
            throw new IOException("DDS file with a size of %d x %d x %d".formatted(width, height, depth));
        }

        TextureData data = new TextureData();
        int faces = 1;
        if ((caps & 0x200) != 0) {
            data.dimension = Dimension.CUBE;
            faces = 6;
            depth = 1;
        } else if ((caps & 0x200000) != 0) {
            data.dimension = Dimension.VOLUME;
        } else {
            depth = 1;
        }

        int blockSize = 0;
        if ((pixelFlags & 0x4) != 0) {
            if (fourCC == fourCC("DX10")) {
                fourCC = file.getInt(128);
                offset = 148;
            }
            data.compressed = true;
            // DXGI_FORMAT values of BC1 (70-72), BC2, BC3, BC4 (79-81), BC5 (82-84) and BC7 (97-99)
            if (fourCC == fourCC("DXT1") || fourCC >= 70 && fourCC <= 72) {
                data.internalFormat = GL_COMPRESSED_RGBA_S3TC_DXT1_EXT;
                blockSize = 8;
            } else if (fourCC == fourCC("DXT2") || fourCC == fourCC("DXT3") || fourCC >= 73 && fourCC <= 75) {
                data.internalFormat = GL_COMPRESSED_RGBA_S3TC_DXT3_EXT;
                blockSize = 16;
            } else if (fourCC == fourCC("DXT4") || fourCC == fourCC("DXT5") || fourCC >= 76 && fourCC <= 78) {
                data.internalFormat = GL_COMPRESSED_RGBA_S3TC_DXT5_EXT;
                blockSize = 16;
            } else if (fourCC == fourCC("ATI1") || fourCC == fourCC("BC4U") || fourCC == 79 || fourCC == 80) {
                data.internalFormat = GL_COMPRESSED_RED_RGTC1;
                blockSize = 8;
            } else if (fourCC == fourCC("ATI2") || fourCC == fourCC("BC5U") || fourCC == 82 || fourCC == 83) {
                data.internalFormat = GL_COMPRESSED_RG_RGTC2;
                blockSize = 16;
            } else if (fourCC >= 97 && fourCC <= 99) {
                data.internalFormat = GL_COMPRESSED_RGBA_BPTC_UNORM;
                blockSize = 16;
            } else {
                throw new IOException("DDS format 0x%08X is not supported".formatted(fourCC));
            }
        } else if (bitCount != 8 && bitCount != 16 && bitCount != 24 && bitCount != 32) {
            throw new IOException("DDS file with %d bits per pixel".formatted(bitCount));
        }

        boolean signed = (pixelFlags & 0x80000) != 0 && bitCount == 16;
        if (signed) {
            // V8U8: the slopes of a bump map
            data.internalFormat = GL_RG8_SNORM;
            data.format = GL_RG;
            data.type = GL_BYTE;
        }
        int[] masks = new int[4];
        for (int i = 0; i < 4; i++) {
            masks[i] = file.getInt(92 + i * 4);
        }
        if ((pixelFlags & 0x20000) != 0) {
            // Luminance
            masks[1] = masks[2] = masks[0];
        }
        if ((pixelFlags & 0x3) == 0 && !data.compressed) {
            masks[3] = 0;
        }

        for (int face = 0; face < faces; face++) {
            for (int level = 0; level < mipmaps; level++) {
                int w = Math.max(width >> level, 1);
                int h = Math.max(height >> level, 1);
                int d = Math.max(depth >> level, 1);
                long size = data.compressed ? (long) ((w + 3) / 4) * ((h + 3) / 4) * blockSize * d
                        : (long) w * h * d * (bitCount / 8);
                if (offset + size > file.capacity()) {
                    if (level == 0) {
                        throw new IOException("DDS file is cut off");
                    }
                    // Fewer mipmaps than the header says
                    mipmaps = level;
                    break;
                }
                ByteBuffer source = file.slice(offset, (int) size).order(ByteOrder.LITTLE_ENDIAN);
                ByteBuffer pixels;
                if (data.compressed || signed) {
                    pixels = BufferUtils.createByteBuffer((int) size).put(source).flip();
                } else {
                    pixels = expand(source, w * h * d, bitCount / 8, masks);
                }
                data.levels.add(new Level(face, level, w, h, d, pixels));
                offset += (int) size;
            }
        }
        data.levelCount = mipmaps;
        int usable = mipmaps;
        data.levels.removeIf(level -> level.level >= usable);
        return data;
    }

    private static int fourCC(String text) {
        return text.charAt(0) | text.charAt(1) << 8 | text.charAt(2) << 16 | text.charAt(3) << 24;
    }

    /** Converts pixels with any channel masks to blue, green, red, alpha with 8 bits each. */
    private static ByteBuffer expand(ByteBuffer source, int count, int pixelSize, int[] masks) {
        ByteBuffer target = BufferUtils.createByteBuffer(count * 4);
        int[] shifts = new int[4];
        int[] maxima = new int[4];
        for (int c = 0; c < 4; c++) {
            shifts[c] = masks[c] == 0 ? 0 : Integer.numberOfTrailingZeros(masks[c]);
            maxima[c] = masks[c] >>> shifts[c];
        }
        int[] order = {2, 1, 0, 3};
        for (int i = 0; i < count; i++) {
            int pixel = 0;
            for (int b = 0; b < pixelSize; b++) {
                pixel |= (source.get(i * pixelSize + b) & 0xFF) << b * 8;
            }
            for (int c : order) {
                int value = maxima[c] == 0 ? c == 3 ? 255 : 0
                        : (int) (((pixel & masks[c]) >>> shifts[c]) * 255L / maxima[c]);
                target.put((byte) value);
            }
        }
        return target.flip();
    }

    // ----------------
    // TGA, PNG, ... --
    // ----------------

    private static TextureData decodeImage(byte[] bytes) throws IOException {
        ByteBuffer file = BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);
            ByteBuffer image = STBImage.stbi_load_from_memory(file, width, height, channels, 4);
            if (image == null) {
                throw new IOException("not an image: " + STBImage.stbi_failure_reason());
            }
            try {
                ByteBuffer pixels = BufferUtils.createByteBuffer(image.remaining()).put(image).flip();
                TextureData data = new TextureData();
                data.format = GL_RGBA;
                data.levels.add(new Level(0, 0, width.get(0), height.get(0), 1, pixels));
                return data;
            } finally {
                image.position(0);
                STBImage.stbi_image_free(image);
            }
        }
    }

    // ---------
    // Upload --
    // ---------

    static int targetOf(Dimension dimension) {
        return switch (dimension) {
            case TEXTURE_2D -> GL_TEXTURE_2D;
            case CUBE -> GL_TEXTURE_CUBE_MAP;
            case VOLUME -> GL_TEXTURE_3D;
        };
    }

    /**
     * Creates the OpenGL texture. Must run on the thread of the context.
     */
    int upload() {
        int target = targetOf(dimension);
        int id = glGenTextures();
        glBindTexture(target, id);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        for (Level level : levels) {
            if (dimension == Dimension.VOLUME) {
                if (compressed) {
                    glCompressedTexImage3D(target, level.level, internalFormat, level.width, level.height, level.depth,
                            0, level.pixels);
                } else {
                    glTexImage3D(target, level.level, internalFormat, level.width, level.height, level.depth, 0,
                            format, type, level.pixels);
                }
                continue;
            }
            int image = dimension == Dimension.CUBE ? GL_TEXTURE_CUBE_MAP_POSITIVE_X + level.face : target;
            if (compressed) {
                glCompressedTexImage2D(image, level.level, internalFormat, level.width, level.height, 0, level.pixels);
            } else {
                glTexImage2D(image, level.level, internalFormat, level.width, level.height, 0, format, type,
                        level.pixels);
            }
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        if (levelCount == 1 && !compressed) {
            glGenerateMipmap(target);
        } else {
            // A chain that stops early is complete only up to its last level
            glTexParameteri(target, GL_TEXTURE_MAX_LEVEL, levelCount - 1);
        }
        glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(target, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(target, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glBindTexture(target, 0);
        return id;
    }
}
