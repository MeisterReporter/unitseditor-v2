package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.logging.Logger;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Manages the built-in shader programs, which stand in for effects that cannot be used.
 * <p>
 * Loads shader source files from classpath resources on demand and caches compiled ShaderProgram instances for reuse by
 * all viewers.
 */
public final class ShaderLibrary {

    private static final Logger log = Logger.getClientInstance();

    private static final String DEFAULT = "aldefault";

    private static final Map<String, ShaderProgram> shaders = new HashMap<>();

    private ShaderLibrary() {
    }

    /**
     * Initializes built-in shaders (loads default shader at minimum).
     */
    public static void initialize() throws Exception {
        if (!shaders.containsKey(DEFAULT)) {
            shaders.put(DEFAULT, ShaderProgram.load(DEFAULT));
        }
    }

    /**
     * Returns a ShaderProgram for the given material shader name. If the shader is not loaded it attempts to load it;
     * if there is none, the default shader is returned.
     */
    public static ShaderProgram getShader(String shaderName) {
        String key = shaderName == null ? DEFAULT : shaderName.toLowerCase(Locale.ROOT);
        if (key.lastIndexOf('.') > 0) {
            key = key.substring(0, key.lastIndexOf('.'));
        }
        if (key.startsWith("engine/")) {
            // Only particles use the effects of the engine here
            key = "particle";
        }
        ShaderProgram shader = shaders.get(key);
        if (shader != null) {
            return shader;
        }
        if (ShaderProgram.exists(key)) {
            try {
                shader = ShaderProgram.load(key);
            } catch (Exception e) {
                log.error(e);
            }
        } else {
            log.warning("No built-in shader for " + shaderName + ", using default");
        }
        if (shader == null) {
            shader = shaders.get(DEFAULT);
        }
        // The default is remembered as well, so that the warning appears once
        shaders.put(key, shader);
        return shader;
    }

    /**
     * Cleanup all loaded shader programs. Only for the end of the program: the viewers share them.
     */
    public static void cleanup() {
        shaders.values().stream().distinct().forEach(ShaderProgram::cleanup);
        shaders.clear();
    }
}
