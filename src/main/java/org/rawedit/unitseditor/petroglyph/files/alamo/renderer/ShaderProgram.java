package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL20.*;

/**
 * Small wrapper around OpenGL shader program creation and uniform setting.
 * <p>
 * This class compiles vertex and fragment shader sources from classpath resources, links them into a program and
 * exposes convenience methods for setting commonly-used uniform types (matrices, vectors, floats, ints).
 */
public class ShaderProgram {

    private static final String FOLDER = "/org/rawedit/unitseditor/assets/shader/";

    private final int programId;
    private int vertexShaderId;
    private int fragmentShaderId;

    /**
     * @param name           name used in error messages
     * @param vertexSource   GLSL source of the vertex shader
     * @param fragmentSource GLSL source of the fragment shader
     */
    public ShaderProgram(String name, String vertexSource, String fragmentSource) throws Exception {
        programId = glCreateProgram();
        if (programId == 0) {
            throw new Exception("Could not create Shader");
        }

        vertexShaderId = createShader(name, vertexSource, GL_VERTEX_SHADER);
        fragmentShaderId = createShader(name, fragmentSource, GL_FRAGMENT_SHADER);

        link();
    }

    /**
     * Whether there is a built-in shader with this name (lower case, without extension).
     */
    public static boolean exists(String name) {
        return ShaderProgram.class.getResource(FOLDER + "vertex/v_" + name + ".glsl") != null
                && ShaderProgram.class.getResource(FOLDER + "fragment/f_" + name + ".glsl") != null;
    }

    /**
     * Loads a built-in shader.
     */
    public static ShaderProgram load(String name) throws Exception {
        return new ShaderProgram(name, read("vertex/v_" + name + ".glsl"), read("fragment/f_" + name + ".glsl"));
    }

    /** The files lie inside a JAR in packaged builds, so they can only be read as a stream. */
    private static String read(String file) throws IOException {
        try (InputStream in = ShaderProgram.class.getResourceAsStream(FOLDER + file)) {
            if (in == null) {
                throw new FileNotFoundException(FOLDER + file);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private int createShader(String name, String shaderCode, int shaderType) throws Exception {
        int shaderId = glCreateShader(shaderType);
        if (shaderId == 0) {
            throw new Exception("Error creating shader. Type: " + shaderType);
        }

        glShaderSource(shaderId, shaderCode);
        glCompileShader(shaderId);

        if (glGetShaderi(shaderId, GL_COMPILE_STATUS) == 0) {
            throw new Exception(
                    "Error compiling Shader code (%s): ".formatted(name) + glGetShaderInfoLog(shaderId,
                            1024));
        }

        glAttachShader(programId, shaderId);

        return shaderId;
    }

    private void link() throws Exception {
        glLinkProgram(programId);
        if (glGetProgrami(programId, GL_LINK_STATUS) == 0) {
            throw new Exception("Error linking Shader code: " + glGetProgramInfoLog(programId, 1024));
        }

        if (vertexShaderId != 0) {
            glDetachShader(programId, vertexShaderId);
            glDeleteShader(vertexShaderId);
        }
        if (fragmentShaderId != 0) {
            glDetachShader(programId, fragmentShaderId);
            glDeleteShader(fragmentShaderId);
        }
    }

    public void bind() {
        glUseProgram(programId);
    }

    public void unbind() {
        glUseProgram(0);
    }

    public void cleanup() {
        unbind();
        if (programId != 0) {
            glDeleteProgram(programId);
        }
    }

    // Uniform Setters
    public void setUniform(String uniformName, Matrix4f value) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer fb = stack.mallocFloat(16);
            value.get(fb);
            glUniformMatrix4fv(getUniformLocation(uniformName), false, fb);
        }
    }

    public void setUniform(String uniformName, Vector3f value) {
        glUniform3f(getUniformLocation(uniformName), value.x, value.y, value.z);
    }

    public void setUniform(String uniformName, Vector4f value) {
        glUniform4f(getUniformLocation(uniformName), value.x, value.y, value.z, value.w);
    }

    public void setUniform(String uniformName, float value) {
        glUniform1f(getUniformLocation(uniformName), value);
    }

    public void setUniform(String uniformName, int value) {
        glUniform1i(getUniformLocation(uniformName), value);
    }

    public void setUniform(String uniformName, boolean value) {
        glUniform1i(getUniformLocation(uniformName), value ? 1 : 0);
    }

    private int getUniformLocation(String uniformName) {
        return glGetUniformLocation(programId, uniformName);
    }
}