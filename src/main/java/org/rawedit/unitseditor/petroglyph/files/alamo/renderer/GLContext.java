package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.NVXGPUMemoryInfo;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

/**
 * Manages a hidden OpenGL context for offscreen rendering.
 * <p>
 * This singleton creates a minimal hidden GLFW window used to initialize and own an OpenGL context. The context can be
 * made current on demand and cleaned up when the application shuts down.
 */
public class GLContext {

    private static GLContext instance;

    private long window;
    private boolean initialized = false;

    private GLContext() {
    }

    public static GLContext getInstance() {
        if (instance == null) {
            instance = new GLContext();
        }
        return instance;
    }

    /**
     * Initializes GLFW and creates a hidden window to own an OpenGL context.
     */
    public void init() {
        if (initialized) return;

        // Error Callback
        GLFWErrorCallback.createPrint(System.err).set();

        // GLFW initialize
        if (!glfwInit()) {
            throw new IllegalStateException("Unable to initialize GLFW");
        }

        // Window Hints
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE); // Hidden!
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);

        // Create hidden window (1x1 pixel)
        window = glfwCreateWindow(1, 1, "Hidden OpenGL Context", MemoryUtil.NULL, MemoryUtil.NULL);

        if (window == MemoryUtil.NULL) {
            throw new RuntimeException("Failed to create GLFW window");
        }

        // Make context current
        glfwMakeContextCurrent(window);

        // VSync (optional)
        glfwSwapInterval(0); // 0 = Off, 1 = On

        // OpenGL Capabilities
        GL.createCapabilities();

        System.out.println("OpenGL Version: " + glGetString(GL_VERSION));
        System.out.println("OpenGL Renderer: " + glGetString(GL_RENDERER));

        initialized = true;
    }

    /**
     * Makes this context current on the calling thread (useful for multi-threaded rendering where contexts must be
     * switched).
     */
    public void makeCurrent() {
        if (window != MemoryUtil.NULL) {
            glfwMakeContextCurrent(window);
        }
    }

    /**
     * Cleanup GLFW window and terminate the library.
     */
    public void cleanup() {
        if (!initialized) return;
        initialized = false;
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

    public double getGpuMaxMB() {
        int totalMemoryKB = glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_TOTAL_AVAILABLE_MEMORY_NVX);
        return totalMemoryKB / 1024.0; // Convert to MB
    }

    public double getGpuUsageMB() {
        int totalMemoryKB = glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_TOTAL_AVAILABLE_MEMORY_NVX);
        int availableMemoryKB = glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX);
        int usedMemoryKB = totalMemoryKB - availableMemoryKB;
        return usedMemoryKB / 1024.0; // Convert to MB
    }
}