package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

import static org.lwjgl.opengl.EXTTextureCompressionS3TC.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;
import static org.lwjgl.opengl.GL13.glCompressedTexImage2D;
import static org.lwjgl.opengl.GL30.GL_R8;
import static org.lwjgl.opengl.GL30.glGenerateMipmap;
import static org.lwjgl.opengl.GL46.GL_MAX_TEXTURE_MAX_ANISOTROPY;
import static org.lwjgl.opengl.GL46.GL_TEXTURE_MAX_ANISOTROPY;

/**
 * Loads DDS (DirectDraw Surface) textures, handling common compressed formats (DXT1/3/5) and several uncompressed pixel
 * formats.
 * <p>
 * The loader reads the DDS header, determines whether the texture is compressed and uploads mipmaps and texture data to
 * OpenGL accordingly.
 */
public class DDSLoader {

    private static final int DDS_MAGIC = 0x20534444; // "DDS "

    // DDS Header flags
    private static final int DDSD_MIPMAPCOUNT = 0x20000;

    // Pixel format flags
    private static final int DDPF_ALPHAPIXELS = 0x1;
    private static final int DDPF_ALPHA = 0x2;
    private static final int DDPF_FOURCC = 0x4;
    private static final int DDPF_RGB = 0x40;
    private static final int DDPF_RGBA = 0x41;

    // FourCC codes
    private static final int FOURCC_DXT1 = 0x31545844; // "DXT1"
    private static final int FOURCC_DXT3 = 0x33545844; // "DXT3"
    private static final int FOURCC_DXT5 = 0x35545844; // "DXT5"

    public static int loadDDS(File file) throws IOException {
        byte[] fileData = Files.readAllBytes(file.toPath());
        ByteBuffer buffer = BufferUtils.createByteBuffer(fileData.length);
        buffer.put(fileData).flip();
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        // Verify DDS magic
        int magic = buffer.getInt();
        if (magic != DDS_MAGIC) {
            throw new IOException("Not a valid DDS file");
        }

        // Read header
        int headerSize = buffer.getInt();
        int flags = buffer.getInt();
        int height = buffer.getInt();
        int width = buffer.getInt();
        int pitchOrLinearSize = buffer.getInt();
        int depth = buffer.getInt();
        int mipmapCount = buffer.getInt();

        boolean hasMipmaps = (flags & DDSD_MIPMAPCOUNT) != 0 && mipmapCount > 1;
        if (!hasMipmaps) {
            mipmapCount = 1;
        }

        // Skip reserved
        buffer.position(buffer.position() + 11 * 4);

        // Pixel format
        int pfSize = buffer.getInt();
        int pfFlags = buffer.getInt();
        int fourCC = buffer.getInt();
        int rgbBitCount = buffer.getInt();
        int rBitMask = buffer.getInt();
        int gBitMask = buffer.getInt();
        int bBitMask = buffer.getInt();
        int aBitMask = buffer.getInt();

        // Skip rest of header
        buffer.position(128);

        // Determine format
        boolean isCompressed = (pfFlags & DDPF_FOURCC) != 0;

        int textureId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, textureId);

        if (isCompressed) {
            loadCompressedDDS(buffer, width, height, mipmapCount, fourCC);
        } else {
            loadUncompressedDDS(buffer, width, height, mipmapCount, pfFlags,
                    rgbBitCount, rBitMask, gBitMask, bBitMask, aBitMask);
        }

        // Texture parameters
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER,
                hasMipmaps ? GL_LINEAR_MIPMAP_LINEAR : GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

        // Anisotropic filtering
        float maxAniso = glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY);
        glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY, Math.min(16.0f, maxAniso));

        glBindTexture(GL_TEXTURE_2D, 0);

        return textureId;
    }

    /**
     * Loads compressed DDS (DXT1/3/5) mipmap levels.
     */
    private static void loadCompressedDDS(ByteBuffer buffer, int width, int height,
                                          int mipmapCount, int fourCC) throws IOException {
        int format;
        int blockSize;

        if (fourCC == FOURCC_DXT1) {
            format = GL_COMPRESSED_RGBA_S3TC_DXT1_EXT;
            blockSize = 8;
        } else if (fourCC == FOURCC_DXT3) {
            format = GL_COMPRESSED_RGBA_S3TC_DXT3_EXT;
            blockSize = 16;
        } else if (fourCC == FOURCC_DXT5) {
            format = GL_COMPRESSED_RGBA_S3TC_DXT5_EXT;
            blockSize = 16;
        } else {
            throw new IOException("Unsupported compressed DDS format: " + Integer.toHexString(fourCC));
        }

        int mipWidth = width;
        int mipHeight = height;

        for (int level = 0; level < mipmapCount; level++) {
            int size = ((mipWidth + 3) / 4) * ((mipHeight + 3) / 4) * blockSize;

            if (buffer.remaining() < size) {
                break;
            }

            ByteBuffer mipData = buffer.slice();
            mipData.limit(size);

            glCompressedTexImage2D(GL_TEXTURE_2D, level, format, mipWidth, mipHeight, 0, mipData);

            buffer.position(buffer.position() + size);

            mipWidth = Math.max(1, mipWidth / 2);
            mipHeight = Math.max(1, mipHeight / 2);
        }
    }

    /**
     * Loads uncompressed DDS formats (various RGB/RGBA/BGRA/BGR and 16-bit formats). Uploads mipmaps if present or
     * generates them otherwise.
     */
    private static void loadUncompressedDDS(ByteBuffer buffer, int width, int height,
                                            int mipmapCount, int pfFlags, int rgbBitCount,
                                            int rBitMask, int gBitMask, int bBitMask, int aBitMask) throws IOException {

        // Determine format based on bit masks
        int format;
        int internalFormat;
        int type = GL_UNSIGNED_BYTE;
        int bytesPerPixel;

        boolean hasAlpha = (pfFlags & DDPF_ALPHAPIXELS) != 0 || aBitMask != 0;

        if (rgbBitCount == 32 && hasAlpha) {
            // RGBA 32-bit
            bytesPerPixel = 4;
            format = GL_RGBA;
            internalFormat = GL_RGBA8;

            // Check for BGRA (common in DDS)
            if (rBitMask == 0x00FF0000 && bBitMask == 0x000000FF) {
                format = GL_BGRA;
            }
        } else if (rgbBitCount == 24) {
            // RGB 24-bit
            bytesPerPixel = 3;
            format = GL_RGB;
            internalFormat = GL_RGB8;

            // Check for BGR
            if (rBitMask == 0x00FF0000 && bBitMask == 0x000000FF) {
                format = GL_BGR;
            }
        } else if (rgbBitCount == 16) {
            // 16-bit formats (RGB565, RGBA4444, etc.)
            bytesPerPixel = 2;

            if (hasAlpha) {
                // RGBA 4444 or 5551
                format = GL_RGBA;
                internalFormat = GL_RGBA4;
                type = GL_UNSIGNED_SHORT_4_4_4_4;
            } else {
                // RGB 565
                format = GL_RGB;
                internalFormat = GL_RGB5;
                type = GL_UNSIGNED_SHORT_5_6_5;
            }
        } else if (rgbBitCount == 8 && (pfFlags & DDPF_ALPHA) != 0) {
            // Alpha only
            bytesPerPixel = 1;
            format = GL_RED;
            internalFormat = GL_R8;
        } else {
            throw new IOException("Unsupported uncompressed DDS format: " + rgbBitCount + " bits per pixel");
        }

        int mipWidth = width;
        int mipHeight = height;

        for (int level = 0; level < mipmapCount; level++) {
            int mipSize = mipWidth * mipHeight * bytesPerPixel;

            if (buffer.remaining() < mipSize) {
                break;
            }

            ByteBuffer mipData = buffer.slice();
            mipData.limit(mipSize);

            glTexImage2D(GL_TEXTURE_2D, level, internalFormat, mipWidth, mipHeight,
                    0, format, type, mipData);

            buffer.position(buffer.position() + mipSize);

            mipWidth = Math.max(1, mipWidth / 2);
            mipHeight = Math.max(1, mipHeight / 2);
        }

        // Generate mipmaps if none were provided
        if (mipmapCount == 1) {
            glGenerateMipmap(GL_TEXTURE_2D);
        }
    }
}