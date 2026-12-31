package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.opengl.GL33.*;

/**
 * Finds, loads and shares textures. Files are read and decoded in the background; everything else runs on the thread
 * of the OpenGL context.
 */
public final class TextureLoader {

    public static final String TEXTURE_FOLDER = "data/art/textures/";

    private static final Logger log = Logger.getClientInstance();

    private static final Map<String, Texture> textures = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Integer> plainTextures = new HashMap<>();

    private TextureLoader() {
    }

    /**
     * Returns a texture by the name a material gives it. Loading continues in the background.
     *
     * @return {@code null} if the name says that there is no texture
     */
    public static Texture acquire(String textureName) {
        String file = fileNameOf(textureName);
        if (file == null) {
            return null;
        }
        Texture texture = textures.get(file);
        if (texture == null) {
            ResourceProvider provider = RenderResources.getProvider();
            texture = new Texture(file, CompletableFuture.supplyAsync(() -> load(provider, file),
                    RenderResources.getLoader()));
            textures.put(file, texture);
        }
        return texture.use();
    }

    static void remove(Texture texture) {
        textures.remove(texture.getName(), texture);
    }

    /**
     * Forgets all textures, so that the next user loads the file again. Current users keep theirs.
     */
    static void clear() {
        if (textures.isEmpty()) {
            return;
        }
        textures.clear();
    }

    /**
     * Returns the files that may supply a texture, relative to the root of the data, the preferred one first. The game
     * looks for the {@code .dds} of a {@code .tga} first.
     */
    static List<String> findFiles(String file) {
        List<String> files = new ArrayList<>();
        int dot = file.lastIndexOf('.');
        String stem = dot < 0 ? file : file.substring(0, dot);
        files.add(TEXTURE_FOLDER + stem + ".dds");
        files.add(TEXTURE_FOLDER + stem + ".tga");
        if (dot >= 0 && !files.contains(TEXTURE_FOLDER + file)) {
            files.add(TEXTURE_FOLDER + file);
        }
        return files;
    }

    /** Returns the file name without folders, in lower case, or {@code null} for no texture. */
    private static String fileNameOf(String textureName) {
        if (textureName == null) {
            return null;
        }
        String name = textureName.replace('\\', '/').trim().toLowerCase(Locale.ROOT);
        name = name.substring(name.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        return stem.isEmpty() || stem.equals("none") ? null : name;
    }

    private static TextureData load(ResourceProvider provider, String file) {
        for (String path : findFiles(file)) {
            byte[] bytes = provider.read(path);
            if (bytes == null) {
                continue;
            }
            try {
                return TextureData.decode(bytes);
            } catch (IOException | RuntimeException e) {
                log.warning("Texture %s cannot be read: %s".formatted(path, e.getMessage()));
            }
        }
        log.warning("Texture not found: " + file);
        return null;
    }

    /**
     * Returns a texture of a single colour that stands in for a missing one.
     */
    public static int getPlainTexture(Dimension dimension, boolean white) {
        return plainTextures.computeIfAbsent(dimension.name() + white, key -> {
            byte value = (byte) (white ? 255 : 0);
            ByteBuffer pixel = BufferUtils.createByteBuffer(4).put(value).put(value).put(value).put((byte) 255).flip();
            int target = TextureData.targetOf(dimension);
            int id = glGenTextures();
            glBindTexture(target, id);
            switch (dimension) {
                case TEXTURE_2D -> glTexImage2D(target, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                case VOLUME -> glTexImage3D(target, 0, GL_RGBA8, 1, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                case CUBE -> {
                    for (int face = 0; face < 6; face++) {
                        glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_RGBA8, 1, 1, 0, GL_RGBA,
                                GL_UNSIGNED_BYTE, pixel);
                    }
                }
            }
            glTexParameteri(target, GL_TEXTURE_MAX_LEVEL, 0);
            glBindTexture(target, 0);
            return id;
        });
    }
}
