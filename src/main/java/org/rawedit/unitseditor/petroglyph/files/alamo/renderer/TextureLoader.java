package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.glGenerateMipmap;
import static org.lwjgl.opengl.GL46.GL_MAX_TEXTURE_MAX_ANISOTROPY;
import static org.lwjgl.opengl.GL46.GL_TEXTURE_MAX_ANISOTROPY;

/**
 * Lädt und verwaltet Texturen (DDS, PNG, TGA, etc.)
 */
public class TextureLoader {

    private static final Map<String, Integer> textureCache = new HashMap<>();

    /**
     * Lädt eine Texture und gibt OpenGL Texture ID zurück
     */
    public static int loadTexture(File textureFile) {
        if (textureFile == null || !textureFile.exists()) {
            return createDefaultTexture();
        }

        String path = textureFile.getAbsolutePath();

        // Cache check
        if (textureCache.containsKey(path)) {
            return textureCache.get(path);
        }

        int textureId = 0;
        String extension = getExtension(textureFile.getName()).toLowerCase();

        try {
            if (extension.equals("dds")) {
                textureId = loadDDSTexture(textureFile);
            } else {
                // PNG, TGA, BMP, JPG via STB
                textureId = loadSTBTexture(textureFile);
            }

            if (textureId > 0) {
                textureCache.put(path, textureId);
            }

        } catch (Exception e) {
            System.err.println("Failed to load texture: " + path);
            e.printStackTrace();
            textureId = createDefaultTexture();
        }

        return textureId;
    }

    /**
     * Lädt DDS Texture (komprimiert oder unkomprimiert)
     */
    private static int loadDDSTexture(File file) throws IOException {
        // DDS Loader - siehe unten
        return DDSLoader.loadDDS(file);
    }

    /**
     * Lädt Texture via STB (PNG, TGA, JPG, BMP)
     */
    private static int loadSTBTexture(File file) throws IOException {
        ByteBuffer imageBuffer = null;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);

            // Load image data
            byte[] fileData = Files.readAllBytes(file.toPath());
            ByteBuffer fileBuffer = BufferUtils.createByteBuffer(fileData.length);
            fileBuffer.put(fileData).flip();

            // Flip vertically (OpenGL expects bottom-left origin)
            STBImage.stbi_set_flip_vertically_on_load(true);

            imageBuffer = STBImage.stbi_load_from_memory(
                    fileBuffer, w, h, channels, 4 // Force RGBA
            );

            if (imageBuffer == null) {
                throw new IOException("Failed to load image: " + STBImage.stbi_failure_reason());
            }

            int width = w.get(0);
            int height = h.get(0);

            // Create OpenGL Texture
            int textureId = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, textureId);

            // Upload texture data
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0,
                    GL_RGBA, GL_UNSIGNED_BYTE, imageBuffer);

            // Generate mipmaps
            glGenerateMipmap(GL_TEXTURE_2D);

            // Texture parameters
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

            // Anisotropic filtering (optional, aber empfohlen)
            float maxAniso = glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY);
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY, Math.min(16.0f, maxAniso));

            glBindTexture(GL_TEXTURE_2D, 0);

            return textureId;

        } finally {
            if (imageBuffer != null) {
                STBImage.stbi_image_free(imageBuffer);
            }
        }
    }

    /**
     * Erstellt Default Texture (Magenta Checkerboard)
     */
    private static int createDefaultTexture() {
        // 2x2 Magenta/Black checkerboard
        byte[] pixels = {
                (byte) 255, 0, (byte) 255, (byte) 255,  // Magenta
                0, 0, 0, (byte) 255,                  // Black
                0, 0, 0, (byte) 255,                  // Black
                (byte) 255, 0, (byte) 255, (byte) 255   // Magenta
        };

        ByteBuffer buffer = BufferUtils.createByteBuffer(pixels.length);
        buffer.put(pixels).flip();

        int textureId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, textureId);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 2, 2, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);

        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);

        glBindTexture(GL_TEXTURE_2D, 0);

        return textureId;
    }

    /**
     * Sucht Texture-File im Data-Verzeichnis
     */
    public static File findTextureFile(String textureName, File dataDirectory) {
        if (textureName == null || textureName.isEmpty()) {
            return null;
        }

        // Entferne Pfad, behalte nur Dateinamen
        String fileName = new File(textureName).getName();

        // Ersetze Extension mit .dds falls nötig
        String baseName = fileName.substring(0, fileName.lastIndexOf('.'));

        File artFolder = FileUtil.findSubFile(dataDirectory, "Art");
        if (artFolder.exists()) {
            File texturesFolder = FileUtil.findSubFile(artFolder, "Textures");
            if (texturesFolder.exists()) {
                // Versuche mit .dds
                File ddsFile = FileUtil.findSubFile(texturesFolder, baseName + ".dds");
                if (ddsFile.exists()) {
                    return ddsFile;
                }

                // Versuche mit .tga
                File tgaFile = FileUtil.findSubFile(texturesFolder, baseName + ".tga");
                if (tgaFile.exists()) {
                    return tgaFile;
                }

                // Original filename
                File originalFile = FileUtil.findSubFile(texturesFolder, fileName);
                if (originalFile.exists()) {
                    return originalFile;
                }
            }
        }

        System.err.println("Texture not found: " + textureName);
        return null;
    }

    /**
     * Cleanup
     */
    public static void cleanup() {
        for (int textureId : textureCache.values()) {
            glDeleteTextures(textureId);
        }
        textureCache.clear();
    }

    private static String getExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot > 0) {
            return filename.substring(lastDot + 1);
        }
        return "";
    }
}