package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL33.*;

/**
 * Offscreen framebuffer used for JavaFX integration and image readback.
 * <p>
 * Creates an FBO with a multisampled color buffer and a depth and stencil buffer. Provides methods to bind/unbind the
 * framebuffer, read pixel data into a ByteBuffer and resize or dispose resources.
 */
public class Framebuffer {

    private static final int SAMPLES = 4;

    private int fboId;
    private int colorId;
    private int depthId;
    /** Receives the picture without multisampling. */
    private int resolveFboId;
    private int resolveColorId;
    /** Receives the picture upside down and without alpha. */
    private int outputFboId;
    private int outputColorId;

    private int width;
    private int height;

    private ByteBuffer pixelBuffer;

    private boolean ready = false;

    public Framebuffer(int width, int height) {
        this.width = Math.max(width, 1);
        this.height = Math.max(height, 1);
        allocate();
    }

    private void allocate() {
        // Pixel Buffer for transfer to JavaFX, freed by the garbage collector
        pixelBuffer = BufferUtils.createByteBuffer(width * height * 4);

        int samples = Math.min(SAMPLES, glGetInteger(GL_MAX_SAMPLES));
        fboId = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        colorId = createBuffer(samples, GL_RGBA8, GL_COLOR_ATTACHMENT0);
        depthId = createBuffer(samples, GL_DEPTH24_STENCIL8, GL_DEPTH_STENCIL_ATTACHMENT);
        checkStatus();

        resolveFboId = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, resolveFboId);
        resolveColorId = createBuffer(0, GL_RGBA8, GL_COLOR_ATTACHMENT0);
        checkStatus();

        outputFboId = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, outputFboId);
        outputColorId = createBuffer(0, GL_RGB8, GL_COLOR_ATTACHMENT0);
        checkStatus();

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        ready = true;
    }

    private int createBuffer(int samples, int format, int attachment) {
        int id = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, id);
        glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, format, width, height);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, attachment, GL_RENDERBUFFER, id);
        return id;
    }

    private static void checkStatus() {
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Framebuffer is not complete!");
        }
    }

    /**
     * Binds the framebuffer (subsequent rendering goes into this FBO).
     */
    public void bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        glViewport(0, 0, width, height);
    }

    /**
     * Unbinds the framebuffer (binds the default framebuffer).
     */
    public void unbind() {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    /**
     * Reads pixels from the framebuffer into an internal ByteBuffer and returns it. The returned buffer is reused until
     * resize/dispose.
     *
     * @return ByteBuffer containing opaque BGRA pixel data (top-left origin), as JavaFX' byte BGRA format expects it
     */
    public ByteBuffer readPixels() {
        // Resolving and flipping cannot be done in one step
        glBindFramebuffer(GL_READ_FRAMEBUFFER, fboId);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveFboId);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, resolveFboId);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, outputFboId);
        glBlitFramebuffer(0, 0, width, height, 0, height, width, 0, GL_COLOR_BUFFER_BIT, GL_NEAREST);

        glBindFramebuffer(GL_FRAMEBUFFER, outputFboId);
        pixelBuffer.clear();
        glReadPixels(0, 0, width, height, GL_BGRA, GL_UNSIGNED_BYTE, pixelBuffer);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);

        return pixelBuffer;
    }

    /**
     * Resizes the framebuffer and re-allocates internal resources.
     *
     * @param newWidth  new width in pixels
     * @param newHeight new height in pixels
     */
    public void resize(int newWidth, int newHeight) {
        newWidth = Math.max(newWidth, 1);
        newHeight = Math.max(newHeight, 1);
        if (newWidth == width && newHeight == height) return;

        cleanup();
        this.width = newWidth;
        this.height = newHeight;
        allocate();
    }

    /**
     * Releases OpenGL resources owned by this framebuffer.
     */
    public void cleanup() {
        ready = false;
        // Deleting 0 is allowed and does nothing
        glDeleteFramebuffers(new int[]{fboId, resolveFboId, outputFboId});
        glDeleteRenderbuffers(new int[]{colorId, depthId, resolveColorId, outputColorId});
        fboId = resolveFboId = outputFboId = 0;
        colorId = depthId = resolveColorId = outputColorId = 0;
    }

    /**
     * Disposes the framebuffer for good.
     */
    public void dispose() {
        cleanup();
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isReady() {
        return ready;
    }
}
