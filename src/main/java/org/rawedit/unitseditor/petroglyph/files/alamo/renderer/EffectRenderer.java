package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEngineValues;
import org.rawedit.unitseditor.petroglyph.files.fx.FxException;
import org.rawedit.unitseditor.petroglyph.files.fx.FxParameterValues;
import org.rawedit.unitseditor.petroglyph.files.fx.FxPassState;
import org.rawedit.unitseditor.petroglyph.files.fx.FxProgram;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL33.*;

/**
 * Draws with a translated effect: one OpenGL program per pass. Used on the thread of the context only.
 */
final class EffectRenderer {

    /**
     * Supplies the texture of a sampler.
     */
    interface TextureSource {
        /**
         * @param register  sampler register of the pixel shader
         * @param parameter name of the texture parameter, or {@code null} if the effect assigns none
         *
         * @return an OpenGL texture of the wanted kind
         */
        int textureOf(int register, String parameter, Dimension dimension);
    }

    private static final class Pass {
        FxProgram.PassProgram source;
        int program;
        int vertexFloats;
        int pixelFloats;
        int vertexIntegers;
        int pixelIntegers;
        int vertexBooleans;
        int pixelBooleans;
        int halfPixel;
        int alphaTest;
        int bump;
        int bumpLuminance;
    }

    private final FxProgram program;
    private final List<Pass> passes = new ArrayList<>();

    EffectRenderer(FxProgram program) throws FxException {
        this.program = program;
        try {
            for (FxProgram.PassProgram source : program.getPasses()) {
                passes.add(link(source));
            }
        } catch (FxException e) {
            delete();
            throw e;
        }
    }

    FxProgram getProgram() {
        return program;
    }

    private static Pass link(FxProgram.PassProgram source) throws FxException {
        Pass pass = new Pass();
        pass.source = source;
        int vertex = compile(GL_VERTEX_SHADER, source.getVertexSource());
        int pixel;
        try {
            pixel = compile(GL_FRAGMENT_SHADER, source.getPixelSource());
        } catch (FxException e) {
            glDeleteShader(vertex);
            throw e;
        }
        int id = glCreateProgram();
        glAttachShader(id, vertex);
        glAttachShader(id, pixel);
        glLinkProgram(id);
        glDeleteShader(vertex);
        glDeleteShader(pixel);
        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) {
            String message = glGetProgramInfoLog(id);
            glDeleteProgram(id);
            throw new FxException("linking failed: " + message);
        }
        pass.program = id;
        pass.vertexFloats = glGetUniformLocation(id, "vs_c");
        pass.pixelFloats = glGetUniformLocation(id, "ps_c");
        pass.vertexIntegers = glGetUniformLocation(id, "vs_i");
        pass.pixelIntegers = glGetUniformLocation(id, "ps_i");
        pass.vertexBooleans = glGetUniformLocation(id, "vs_b");
        pass.pixelBooleans = glGetUniformLocation(id, "ps_b");
        pass.halfPixel = glGetUniformLocation(id, "u_halfPixel");
        pass.alphaTest = glGetUniformLocation(id, "u_alphaTest");
        pass.bump = glGetUniformLocation(id, "u_bump");
        pass.bumpLuminance = glGetUniformLocation(id, "u_bumpLuminance");
        glUseProgram(id);
        for (int register : source.getPixelShader().getSamplers().keySet()) {
            glUniform1i(glGetUniformLocation(id, "ps_s" + register), register);
        }
        glUseProgram(0);
        return pass;
    }

    private static int compile(int type, String source) throws FxException {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            String message = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new FxException("compiling failed: " + message);
        }
        return shader;
    }

    /**
     * Whether the first pass blends with the picture behind it.
     */
    boolean isBlended(FxParameterValues values, FxEngineValues engine) throws FxException {
        return !passes.isEmpty() && passes.getFirst().source.evaluate(values, engine).blend;
    }

    /**
     * Draws something with every pass. The vertex array has to be bound; the states are left as the last pass set
     * them, see {@link RenderStates#reset()}.
     *
     * @param width          size of the viewport in pixels
     * @param blendedNoDepth keeps passes that blend from writing depth unless they ask for it
     * @param draw           issues the draw call
     */
    void draw(FxParameterValues values, FxEngineValues engine, TextureSource textures, int width, int height,
              boolean blendedNoDepth, Runnable draw) throws FxException {
        for (Pass pass : passes) {
            FxProgram.PassProgram source = pass.source;
            FxPassState state = source.evaluate(values, engine);
            glUseProgram(pass.program);
            glUniform2f(pass.halfPixel, 1f / width, -1f / height);
            glUniform2i(pass.alphaTest, state.alphaTest ? state.alphaFunction : 8, state.alphaReference);
            uploadFloats(pass.vertexFloats, source.constants(true, values, engine, state));
            uploadFloats(pass.pixelFloats, source.constants(false, values, engine, state));
            uploadIntegers(source.getVertexShader(), source, values, true, pass.vertexIntegers, pass.vertexBooleans);
            uploadIntegers(source.getPixelShader(), source, values, false, pass.pixelIntegers, pass.pixelBooleans);
            if (pass.bump >= 0) {
                glUniform4fv(pass.bump, flatten(state.bumpMatrices, 4));
            }
            if (pass.bumpLuminance >= 0) {
                glUniform2fv(pass.bumpLuminance, flatten(state.bumpLuminance, 2));
            }
            for (Map.Entry<Integer, Dimension> entry : source.getPixelShader().getSamplers().entrySet()) {
                int register = entry.getKey();
                FxPassState.Sampler sampler = source.getSampler(register, state);
                glActiveTexture(GL_TEXTURE0 + register);
                glBindTexture(TextureData.targetOf(entry.getValue()),
                        textures.textureOf(register, sampler.texture, entry.getValue()));
                glBindSampler(register, RenderStates.samplerOf(sampler));
            }
            RenderStates.apply(state, blendedNoDepth);
            draw.run();
        }
    }

    private static float[] flatten(float[][] stages, int components) {
        float[] result = new float[stages.length * components];
        for (int i = 0; i < stages.length; i++) {
            System.arraycopy(stages[i], 0, result, i * components, components);
        }
        return result;
    }

    private static void uploadFloats(int location, float[] registers) {
        if (location >= 0 && registers.length > 0) {
            glUniform4fv(location, registers);
        }
    }

    private static void uploadIntegers(FxShader shader, FxProgram.PassProgram source, FxParameterValues values,
                                       boolean vertex, int integers, int booleans) {
        if (shader.usesIntegers() && integers >= 0) {
            glUniform4iv(integers, source.integerConstants(vertex, false, values));
        }
        if (shader.usesBooleans() && booleans >= 0) {
            glUniform1iv(booleans, source.integerConstants(vertex, true, values));
        }
    }

    void delete() {
        passes.forEach(pass -> glDeleteProgram(pass.program));
        passes.clear();
    }
}
