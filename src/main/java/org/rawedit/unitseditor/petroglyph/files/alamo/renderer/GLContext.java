package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

/**
 * Verwaltet OpenGL Context (Hidden Window für Offscreen Rendering)
 */
public class GLContext {
    
    private static GLContext instance;
    
    private long window;
    private boolean initialized = false;
    
    private GLContext() {}
    
    public static GLContext getInstance() {
        if (instance == null) {
            instance = new GLContext();
        }
        return instance;
    }
    
    /**
     * Initialisiert GLFW und erstellt verstecktes Window
     */
    public void init() {
        if (initialized) return;
        
        // Error Callback
        GLFWErrorCallback.createPrint(System.err).set();
        
        // GLFW initialisieren
        if (!glfwInit()) {
            throw new IllegalStateException("Unable to initialize GLFW");
        }
        
        // Window Hints
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE); // Versteckt!
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        
        // Verstecktes Window erstellen (1x1 pixel)
        window = glfwCreateWindow(1, 1, "Hidden OpenGL Context", MemoryUtil.NULL, MemoryUtil.NULL);
        
        if (window == MemoryUtil.NULL) {
            throw new RuntimeException("Failed to create GLFW window");
        }
        
        // Context current machen
        glfwMakeContextCurrent(window);
        
        // VSync (optional)
        glfwSwapInterval(0); // 0 = Aus, 1 = An
        
        // OpenGL Capabilities
        GL.createCapabilities();
        
        System.out.println("OpenGL Version: " + glGetString(GL_VERSION));
        System.out.println("OpenGL Renderer: " + glGetString(GL_RENDERER));
        
        initialized = true;
    }
    
    /**
     * Macht Context current (wichtig für Multi-Threading)
     */
    public void makeCurrent() {
        if (window != MemoryUtil.NULL) {
            glfwMakeContextCurrent(window);
        }
    }
    
    /**
     * Cleanup
     */
    public void cleanup() {
        if (window != MemoryUtil.NULL) {
            glfwDestroyWindow(window);
        }
        glfwTerminate();
        
        GLFWErrorCallback callback = glfwSetErrorCallback(null);
        if (callback != null) {
            callback.free();
        }
    }
    
    public boolean isInitialized() {
        return initialized;
    }
    
    public long getWindow() {
        return window;
    }
}