package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.opengl.GL11.glDeleteTextures;

/**
 * A texture that may still be loading. Several materials share it; everyone who got it from
 * {@link TextureLoader#acquire} has to {@link #release()} it.
 */
public final class Texture {

    private final String name;
    private final CompletableFuture<TextureData> data;
    private Dimension dimension;
    private int id;
    private int users;
    private boolean uploaded;

    Texture(String name, CompletableFuture<TextureData> data) {
        this.name = name;
        this.data = data;
    }

    public String getName() {
        return name;
    }

    /** Whether loading is over, successfully or not. */
    public boolean isLoaded() {
        return data.isDone();
    }

    /**
     * Returns the OpenGL texture, 0 while it is loading, if it does not exist, or if it is of another kind.
     */
    public int getId(Dimension wanted) {
        if (!uploaded && data.isDone()) {
            uploaded = true;
            TextureData loaded = data.getNow(null);
            if (loaded != null) {
                dimension = loaded.dimension;
                id = loaded.upload();
            }
        }
        return dimension == wanted ? id : 0;
    }

    void waitUntilLoaded() {
        data.join();
    }

    Texture use() {
        users++;
        return this;
    }

    /**
     * Gives the texture back; the last user deletes it.
     */
    public void release() {
        if (--users > 0) {
            return;
        }
        TextureLoader.remove(this);
        if (id != 0) {
            glDeleteTextures(id);
            id = 0;
        }
    }
}
