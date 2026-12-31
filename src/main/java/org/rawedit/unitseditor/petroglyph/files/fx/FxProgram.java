package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxConstant.RegisterSet;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Pass;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.StateAssignment;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Technique;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.ValueKind;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The technique of an effect the engine would draw with, translated to GLSL and ready to be uploaded.
 * <p>
 * Building a program touches no OpenGL state, so it can run on any thread. A built program is not changed and may be
 * shared.
 */
public final class FxProgram {

    /** Highest level of detail: all techniques are allowed. */
    public static final int LOD_DX9 = 3;

    /**
     * One pass: its shaders and which texture each sampler shows.
     */
    public static final class PassProgram {
        final Pass pass;
        final FxShader vertexShader;
        final FxShader pixelShader;
        final boolean fixedVertex;
        final boolean fixedPixel;
        /** Samplers of the pixel shader by register; those of a fixed-function pass come from the pass states. */
        final Map<Integer, FxPassState.Sampler> samplers = new TreeMap<>();

        PassProgram(Pass pass, FxShader vertexShader, FxShader pixelShader, boolean fixedVertex, boolean fixedPixel) {
            this.pass = pass;
            this.vertexShader = vertexShader;
            this.pixelShader = pixelShader;
            this.fixedVertex = fixedVertex;
            this.fixedPixel = fixedPixel;
        }

        public String getName() {
            return pass.name;
        }

        public FxShader getVertexShader() {
            return vertexShader;
        }

        public FxShader getPixelShader() {
            return pixelShader;
        }

        /** Whether the pass uses the fixed-function pipeline for both stages. */
        public boolean isFixedFunction() {
            return fixedVertex && fixedPixel;
        }

        public String getVertexSource() {
            return vertexShader.source(pixelShader);
        }

        public String getPixelSource() {
            return pixelShader.source(vertexShader);
        }

        /**
         * Evaluates the states of the pass for a draw.
         */
        public FxPassState evaluate(FxParameterValues values, FxEngineValues engine) throws FxException {
            return FxPassState.evaluate(pass, values, engine);
        }

        /**
         * Returns the texture and the filtering of a sampler register for a draw.
         *
         * @return never {@code null}; a register nothing is assigned to has no texture and Direct3D's defaults
         */
        public FxPassState.Sampler getSampler(int register, FxPassState state) {
            FxPassState.Sampler sampler = samplers.get(register);
            if (sampler == null) {
                sampler = state.samplers.get(register);
            }
            return sampler != null ? sampler : new FxPassState.Sampler();
        }

        /**
         * Computes the float constants of a stage.
         *
         * @param state the evaluated states, which hold the values of the fixed-function pipeline
         *
         * @return four floats per register
         */
        public float[] constants(boolean vertex, FxParameterValues values, FxEngineValues engine, FxPassState state)
                throws FxException {
            FxShader shader = vertex ? vertexShader : pixelShader;
            float[] registers = new float[shader.floatRegisters * 4];
            values.fillRegisters(shader.constants, engine, registers, constant -> {
                FxEngineParameter parameter = FxEngineParameter.ofSemantic(constant.name());
                float[] value = parameter != null ? engine.get(parameter)
                        : FxFixedFunction.valueOf(state, constant.name());
                if (value != null) {
                    constant.pack(value, constant.rows(), constant.columns(), registers);
                }
            });
            shader.definedConstants.forEach((register, value) -> {
                if (register * 4 + 4 <= registers.length) {
                    System.arraycopy(value, 0, registers, register * 4, 4);
                }
            });
            if (shader.preshader != null) {
                // The outputs are numbered as the registers of the shader: c4.x is output 16
                float[] outputs = values.run(shader.preshader, engine);
                int first = shader.preshader.getFirstRegister() * 4;
                int end = Math.min(first + shader.preshader.getRegisterCount() * 4,
                        Math.min(outputs.length, registers.length));
                if (first < end) {
                    System.arraycopy(outputs, first, registers, first, end - first);
                }
            }
            return registers;
        }

        /**
         * Computes the integer (four per register) or boolean (one per register) constants of a stage.
         */
        public int[] integerConstants(boolean vertex, boolean booleans, FxParameterValues values) {
            FxShader shader = vertex ? vertexShader : pixelShader;
            int width = booleans ? 1 : 4;
            int[] registers = new int[16 * width];
            for (FxConstant constant : shader.constants) {
                if (constant.set() != (booleans ? RegisterSet.BOOL : RegisterSet.INT4)) {
                    continue;
                }
                float[] value = values.get(values.getEffect().indexOfParameter(constant.name()));
                for (int i = 0; i < Math.min(constant.registerCount(), 16 - constant.register()); i++) {
                    for (int c = 0; c < width; c++) {
                        int source = booleans ? i : i * Math.max(constant.columns(), 1) + c;
                        if (source < value.length && (booleans || c < constant.columns())) {
                            registers[(constant.register() + i) * width + c] = (int) value[source];
                        }
                    }
                }
            }
            return registers;
        }
    }

    private final FxEffect effect;
    private final Technique technique;
    private final List<PassProgram> passes;

    private FxProgram(FxEffect effect, Technique technique, List<PassProgram> passes) {
        this.effect = effect;
        this.technique = technique;
        this.passes = List.copyOf(passes);
    }

    public FxEffect getEffect() {
        return effect;
    }

    public String getTechniqueName() {
        return technique.name;
    }

    public List<PassProgram> getPasses() {
        return passes;
    }

    /**
     * Builds the first technique, in the order of the file, that is allowed and can be translated.
     *
     * @param sourceName  name used in error messages
     * @param levelLimit  highest allowed level of detail, see {@link #levelOf}
     * @param vertexColor whether the vertices to draw have a colour (matters to fixed-function passes only)
     */
    public static FxProgram build(FxEffect effect, String sourceName, int levelLimit, boolean vertexColor)
            throws FxException {
        StringBuilder failures = new StringBuilder();
        for (Technique technique : effect.getTechniques()) {
            // max_viewport is the technique the exporter shows in 3ds Max
            if (technique.name.equalsIgnoreCase("max_viewport") || technique.passes.isEmpty()
                    || levelOf(effect, technique) > levelLimit) {
                continue;
            }
            try {
                return new FxProgram(effect, technique, buildTechnique(effect, technique, vertexColor));
            } catch (FxException e) {
                failures.append("\n  technique '").append(technique.name).append("': ").append(e.getMessage());
            }
        }
        throw new FxException("%s: no usable technique%s".formatted(sourceName, failures));
    }

    /**
     * Builds every pass of a technique.
     */
    public static List<PassProgram> buildTechnique(FxEffect effect, Technique technique, boolean vertexColor)
            throws FxException {
        List<PassProgram> passes = new ArrayList<>();
        for (Pass pass : technique.passes) {
            if (!pass.isCleanup()) {
                passes.add(buildPass(effect, pass, vertexColor));
            }
        }
        return passes;
    }

    /**
     * Returns the level of detail a technique needs, from its annotation {@code LOD}: 0 fixed function, 1 DX8, 2 DX8
     * on ATI cards, 3 DX9 or none.
     */
    public static int levelOf(FxEffect effect, Technique technique) {
        return switch (effect.getStringAnnotation(technique.annotations, "LOD").toUpperCase(java.util.Locale.ROOT)) {
            case "FIXEDFUNCTION", "FF" -> 0;
            case "DX8" -> 1;
            case "DX8ATI" -> 2;
            default -> LOD_DX9;
        };
    }

    private static PassProgram buildPass(FxEffect effect, Pass pass, boolean vertexColor) throws FxException {
        byte[] vertexCode = null;
        byte[] pixelCode = null;
        for (StateAssignment assignment : pass.states) {
            if (assignment.state == FxState.VERTEX_SHADER) {
                vertexCode = shaderCode(effect, assignment);
            } else if (assignment.state == FxState.PIXEL_SHADER) {
                pixelCode = shaderCode(effect, assignment);
            }
        }

        FxPassState defaults = null;
        if (vertexCode == null || pixelCode == null) {
            // Which operations the texture stages use does not depend on parameters, so any values will do
            defaults = FxPassState.evaluate(pass, new FxParameterValues(effect), new FxEngineValues());
        }
        FxShader pixelShader = pixelCode != null ? FxShaderTranslator.translate(pixelCode, pass.name)
                : FxFixedFunction.pixelShader(defaults);
        FxShader vertexShader = vertexCode != null ? FxShaderTranslator.translate(vertexCode, pass.name)
                : FxFixedFunction.vertexShader(defaults, vertexColor, pixelCode != null ? pixelShader : null);
        if (!vertexShader.vertex || pixelShader.vertex) {
            throw new FxException("pass '%s' has a shader of the wrong stage".formatted(pass.name));
        }
        if (!vertexShader.samplers.isEmpty()) {
            throw new FxException("pass '%s' reads textures in its vertex shader".formatted(pass.name));
        }

        PassProgram program = new PassProgram(pass, vertexShader, pixelShader, vertexCode == null, pixelCode == null);
        for (int register : pixelShader.samplers.keySet()) {
            for (FxConstant constant : pixelShader.constants) {
                int element = register - constant.register();
                if (constant.set() != RegisterSet.SAMPLER || element < 0
                        || element >= Math.max(constant.registerCount(), 1)) {
                    continue;
                }
                Parameter parameter = effect.findParameter(constant.name());
                if (parameter != null && !parameter.samplerStates.isEmpty()) {
                    program.samplers.put(register, FxPassState.readSampler(effect, parameter.samplerStates
                            .get(Math.min(element, parameter.samplerStates.size() - 1))));
                }
            }
        }
        return program;
    }

    /** Returns the byte code a shader state selects, {@code null} for the fixed-function pipeline. */
    private static byte[] shaderCode(FxEffect effect, StateAssignment assignment) throws FxException {
        int object;
        if (assignment.kind == ValueKind.SHADER_CODE) {
            byte[] code = new byte[assignment.code.length * 4];
            for (int i = 0; i < code.length; i++) {
                code[i] = (byte) (assignment.code[i >> 2] >>> (i & 3) * 8);
            }
            return code;
        } else if (assignment.kind == ValueKind.CONSTANT) {
            object = assignment.words.length == 0 ? 0 : assignment.words[0];
        } else if (assignment.kind == ValueKind.PARAMETER || assignment.kind == ValueKind.ARRAY_SELECTOR) {
            Parameter parameter = effect.findParameter(assignment.parameter);
            if (parameter == null || parameter.value == null || parameter.value.length == 0
                    || parameter.type != Type.VERTEX_SHADER && parameter.type != Type.PIXEL_SHADER) {
                throw new FxException("the shader '%s' does not exist".formatted(assignment.parameter));
            }
            int element = 0;
            if (assignment.kind == ValueKind.ARRAY_SELECTOR) {
                // The engine never changes these selectors, so the initial values choose the shader
                float[] selected = new FxParameterValues(effect).run(assignment.preshader(), new FxEngineValues());
                element = selected.length == 0 ? 0 : (int) selected[0];
            }
            object = parameter.value[Math.clamp(element, 0, parameter.value.length - 1)];
        } else {
            throw new FxException("shader selected by an unsupported expression");
        }
        if (object == 0) {
            return null;
        }
        byte[] code = effect.getObject(object);
        if (code.length == 0) {
            throw new FxException("shader object %d is empty".formatted(object));
        }
        return code;
    }

    @Override
    public String toString() {
        return technique.name + Arrays.toString(passes.stream().map(PassProgram::getName).toArray());
    }
}
