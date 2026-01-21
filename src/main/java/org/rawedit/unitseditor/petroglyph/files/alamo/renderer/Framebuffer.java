package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Offscreen Framebuffer für JavaFX Integration
 */
public class Framebuffer {
    
    private int fboId;
    private int textureId;
    private int rboId;  // Renderbuffer für Depth
    
    private int width;
    private int height;
    
    private ByteBuffer pixelBuffer;
    
    public Framebuffer(int width, int height) {
        this.width = width;
        this.height = height;
        
        // Pixel Buffer für Transfer zu JavaFX
        pixelBuffer = MemoryUtil.memAlloc(width * height * 4); // RGBA
        
        create();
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
     * Bindet den Framebuffer (rendern geht hierhin)
     */
    public void bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        glViewport(0, 0, width, height);
    }
    
    /**
     * Unbindet den Framebuffer
     */
    public void unbind() {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }
    
    /**
     * Liest Pixel aus Framebuffer (für JavaFX Transfer)
     */
    public ByteBuffer readPixels() {
        glBindFramebuffer(GL_FRAMEBUFFER, fboId);
        
        pixelBuffer.clear();
        glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixelBuffer);
        
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        
        return pixelBuffer;
    }
    
    /**
     * Resize
     */
    public void resize(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height) return;
        
        cleanup();
        
        this.width = newWidth;
        this.height = newHeight;
        
        // Reallocate pixel buffer
        MemoryUtil.memFree(pixelBuffer);
        pixelBuffer = MemoryUtil.memAlloc(width * height * 4);
        
        create();
    }
    
    /**
     * Cleanup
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
    
    public void dispose() {
        cleanup();
        if (pixelBuffer != null) {
            MemoryUtil.memFree(pixelBuffer);
        }
    }
    
    public int getWidth() {
        return width;
    }
    
    public int getHeight() {
        return height;
    }
}