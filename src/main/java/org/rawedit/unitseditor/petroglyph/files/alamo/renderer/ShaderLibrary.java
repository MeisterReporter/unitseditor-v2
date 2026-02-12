package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.logging.Logger;

import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/**
 * Manages shader programs used by the renderer.
 * <p>
 * Loads shader source files from classpath resources on demand and caches compiled ShaderProgram instances for reuse.
 */
public final class ShaderLibrary {

    private static final Logger log = Logger.getClientInstance();

    private static Map<String, ShaderProgram> shaders = new HashMap<>();
    private static ShaderProgram defaultShader;

    /**
     * Initializes built-in shaders (loads default shader at minimum).
     */
    public static void initialize() throws Exception {
        // Default Shader (Standard Material)
        defaultShader = loadShader("alDefault.fx");
    }

    /**
     * Loads a shader by name and registers it in the cache.
     */
    private static ShaderProgram loadShader(String name) throws Exception {
        URL vertexShader = ShaderLibrary.class.getClassLoader()
                .getResource("org/rawedit/unitseditor/assets/shader/vertex/v_%s.glsl"
                        .formatted(name.toLowerCase().replace(".fx", "")));
        URL fragmentShader = ShaderLibrary.class.getClassLoader()
                .getResource("org/rawedit/unitseditor/assets/shader/fragment/f_%s.glsl"
                        .formatted(name.toLowerCase().replace(".fx", "")));
        ShaderProgram shader = new ShaderProgram(vertexShader, fragmentShader);
        shaders.put(name.toLowerCase(), shader);
        return shader;
    }

    /**
     * Returns a ShaderProgram for the given material shader name. If the shader is not loaded it attempts to load it;
     * on failure the default shader is returned.
     */
    public static ShaderProgram getShader(String shaderName) {
        if (shaderName == null || shaderName.isEmpty()) {
            return defaultShader;
        }

        String key = shaderName.toLowerCase().replace(".fx", "");

        if (shaders.containsKey(key)) {
            return shaders.get(key);
        }
        try {
            return loadShader(shaderName);
        } catch (NullPointerException ne) {
            // Ignore NullPointerExceptions, if one occurs the shader could not be found.
            // This behavior is wanted and the user will be informed via a log message and visual clue.
        } catch (Exception e) {
            log.error(e);
        }

        log.warning("Shader not found: " + shaderName + ", using default");
        return defaultShader;
    }

    /**
     * Cleanup all loaded shader programs.
     */
    public static void cleanup() {
        for (ShaderProgram shader : shaders.values()) {
            shader.cleanup();
        }
        shaders.clear();
    }
}