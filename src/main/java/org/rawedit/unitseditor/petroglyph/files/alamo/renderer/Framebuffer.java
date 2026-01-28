package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Offscreen framebuffer used for JavaFX integration and image readback.
 *
 * Creates an FBO with a color texture and a depth renderbuffer. Provides
 * methods to bind/unbind the framebuffer, read pixel data into a ByteBuffer
 * and resize or dispose resources.
 */
public class Framebuffer {
    
    private int fboId;
    private int textureId;
    private int rboId;  // Renderbuffer for depth

    private int width;
    private int height;
    
    private ByteBuffer pixelBuffer;

    private boolean ready = false;
    private boolean memoryFreed = true;

    public Framebuffer(int width, int height) {
        this.width = width;
        this.height = height;
        
        // Pixel Buffer for transfer to JavaFX
        pixelBuffer = BufferUtils.createByteBuffer(width * height * 4); // RGBA
        memoryFreed = false;

        create();
        ready = true;
    }
    
    private void create() {
        // Framebuffer Object
        fboId = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        
        // Color Texture
        textureId = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, textureId);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textureId, 0);
        
        // Depth Renderbuffer
        rboId = glGenRenderbuffers();
        glBindRenderbuffer(GL_RENDERBUFFER, rboId);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, rboId);
        
        // Check status
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Framebuffer is not complete!");
        }
        
        // Unbind
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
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
     * Reads pixels from the framebuffer into an internal ByteBuffer and
     * returns it. The returned buffer is reused until resize/dispose.
     *
     * @return ByteBuffer containing RGBA pixel data (bottom-left origin)
     */
    public ByteBuffer readPixels() {
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        
        pixelBuffer.clear();
        glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixelBuffer);
        
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        
        return pixelBuffer;
    }
    
    /**
     * Resizes the framebuffer and re-allocates internal resources.
     *
     * @param newWidth new width in pixels
     * @param newHeight new height in pixels
     */
    public void resize(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height) return;
        ready = false;
        
        cleanup();
        
        this.width = newWidth;
        this.height = newHeight;

        if (!memoryFreed) {
            // Skip memory free for now, because it may crash the application when the window gets resized rapidly.
            // MemoryUtil.memFree(pixelBuffer);
            memoryFreed = true;
        }
        // Reallocate pixel buffer
        pixelBuffer = BufferUtils.createByteBuffer(width * height * 4);
        memoryFreed = false;
        
        create();
        ready = true;
    }
    
    /**
     * Releases OpenGL resources owned by this framebuffer (FBO, texture,
     * renderbuffer).
     */
    public void cleanup() {
        if (fboId != 0) {
            glDeleteFramebuffers(fboId);
        }
        if (textureId != 0) {
            glDeleteTextures(textureId);
        }
        if (rboId != 0) {
            glDeleteRenderbuffers(rboId);
        }
    }
    
    /**
     * Dispose and free native memory for internal pixel buffer as well.
     */
    public void dispose() {
        cleanup();
        if (pixelBuffer != null) {
            // System.out.println("Freeing pixel buffer memory");
            // MemoryUtil.memFree(pixelBuffer);
        }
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