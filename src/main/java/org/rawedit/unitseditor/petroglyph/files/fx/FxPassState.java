package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Pass;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.StateAssignment;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.ValueKind;

import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

/**
 * The states of a pass for one draw: Direct3D's defaults overwritten by the assignments of the pass, with their
 * expressions evaluated for the current parameter values. Enumerations keep their Direct3D 9 numbers.
 */
public final class FxPassState {

    // ----------------
    // Output merger --
    // ----------------

    public boolean depthTest = true;
    public boolean depthWrite = true;
    /** Whether the pass sets {@code ZWriteEnable} itself. */
    public boolean depthWriteAssigned;
    /** {@code D3DCMPFUNC}: 1 never, 2 less, 3 equal, 4 less equal, 5 greater, 6 not equal, 7 greater equal, 8 always. */
    public int depthFunction = 4;
    public boolean blend;
    /** {@code D3DBLEND}. */
    public int sourceBlend = 2;
    public int destinationBlend = 1;
    /** {@code D3DBLENDOP}. */
    public int blendOperation = 1;
    /** {@code D3DCULL}: 1 none, 2 clockwise, 3 counter-clockwise. The engine's default is clockwise. */
    public int cull = 2;
    /** {@code D3DFILLMODE}: 1 points, 2 lines, 3 solid. */
    public int fill = 3;
    public boolean alphaTest;
    public int alphaFunction = 8;
    public int alphaReference;
    /** Bits 0-3: red, green, blue, alpha. */
    public int colorWriteMask = 0xF;
    public boolean stencil;
    public boolean twoSidedStencil;
    /** Fail, depth fail and pass operation ({@code D3DSTENCILOP}), and the comparison, of clockwise triangles. */
    public final int[] clockwiseStencil = {1, 1, 1, 8};
    /** The same for counter-clockwise triangles; only used with {@link #twoSidedStencil}. */
    public final int[] counterClockwiseStencil = {1, 1, 1, 8};
    public int stencilReference;
    public int stencilReadMask = 0xFFFFFFFF;
    public int stencilWriteMask = 0xFFFFFFFF;
    public float depthBias;
    public float slopeScaleDepthBias;

    // -----------------
    // Fixed function --
    // -----------------

    /**
     * One texture stage of the fixed-function pipeline. Arguments and operations are {@code D3DTA} and
     * {@code D3DTOP} values.
     */
    public static final class TextureStage {
        public int colorOperation = 1;
        /** Argument 1, 2 and 0. */
        public final int[] colorArguments = {1, 2, 1};
        public int alphaOperation = 1;
        public final int[] alphaArguments = {1, 2, 1};
        public int result = 1;
        public int texCoordIndex;
        public int transformFlags;
    }

    public final TextureStage[] stages = new TextureStage[8];
    public boolean lighting = true;
    public boolean colorVertex = true;
    /** {@code D3DMATERIALCOLORSOURCE}: 0 material, 1 vertex diffuse, 2 vertex specular. */
    public int diffuseSource = 1;
    public int ambientSource;
    public int emissiveSource;
    /** Enabled lights; the engine has three. */
    public int lightMask = 7;
    /** Whether the pass sets the ambient light itself instead of using the scene's. */
    public boolean ownAmbient;
    public boolean fog;
    public int vertexBlend;

    public float[] materialDiffuse = new float[4];
    public float[] materialAmbient = new float[4];
    public float[] materialEmissive = new float[4];
    public float[] ambient = new float[4];
    public float[] textureFactor = {1f, 1f, 1f, 1f};
    public final float[][] textureTransforms = new float[8][];
    /** Bump environment matrix (00, 01, 10, 11) of each stage; also read by {@code texbem}. */
    public final float[][] bumpMatrices = new float[8][4];
    /** Luminance scale and offset of each stage. */
    public final float[][] bumpLuminance = new float[8][2];

    // -----------
    // Samplers --
    // -----------

    /**
     * A texture unit: which texture parameter it shows and how it is filtered.
     */
    public static final class Sampler {
        /** Name of the texture parameter, or {@code null}. */
        public String texture;
        /** {@code D3DTEXTUREADDRESS} for u, v and w: 1 wrap, 2 mirror, 3 clamp, 4 border, 5 mirror once. */
        public final int[] address = {1, 1, 1};
        /** {@code D3DTEXTUREFILTERTYPE}: 0 none, 1 point, 2 linear, 3 anisotropic. The engine's default is linear. */
        public int magFilter = 2;
        public int minFilter = 2;
        public int mipFilter = 2;
        public int maxAnisotropy = 1;
        public float lodBias;
        public int maxMipLevel;
        public float[] borderColor = new float[4];

        /** Identifies the filtering, without the texture. */
        public String key() {
            return Arrays.toString(address) + magFilter + ',' + minFilter + ',' + mipFilter + ',' + maxAnisotropy + ','
                    + lodBias + ',' + maxMipLevel + Arrays.toString(borderColor);
        }
    }

    /** Samplers the pass itself assigns, by slot. */
    public final TreeMap<Integer, Sampler> samplers = new TreeMap<>();

    private FxPassState() {
        for (int i = 0; i < stages.length; i++) {
            stages[i] = new TextureStage();
            stages[i].texCoordIndex = i;
            textureTransforms[i] = identity();
        }
        stages[0].colorOperation = 4;
        stages[0].alphaOperation = 2;
    }

    private static float[] identity() {
        float[] matrix = new float[16];
        matrix[0] = matrix[5] = matrix[10] = matrix[15] = 1f;
        return matrix;
    }

    // -------------
    // Evaluation --
    // -------------

    /** A value of a state, either as the words of the file or as computed floats. */
    private record Value(float[] floats, int[] words) {

        int integer() {
            if (floats != null) {
                return floats.length == 0 ? 0 : (int) (long) floats[0];
            }
            return words.length == 0 ? 0 : words[0];
        }

        /** Integer data for a float state is the bits of a float. */
        float real() {
            return floats != null ? floats.length == 0 ? 0f : floats[0]
                    : words.length == 0 ? 0f : Float.intBitsToFloat(words[0]);
        }

        float[] color() {
            if (floats != null && floats.length >= 3) {
                return new float[]{floats[0], floats[1], floats[2], floats.length >= 4 ? floats[3] : 1f};
            }
            int argb = integer();
            return new float[]{(argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f,
                    (argb >>> 24) / 255f};
        }

        float[] matrix() {
            return floats != null && floats.length >= 16 ? Arrays.copyOf(floats, 16) : identity();
        }
    }

    /**
     * Evaluates the states of a pass.
     *
     * @param values values of the material
     * @param engine values of the engine
     */
    public static FxPassState evaluate(Pass pass, FxParameterValues values, FxEngineValues engine)
            throws FxException {
        FxPassState result = new FxPassState();
        for (StateAssignment assignment : pass.states) {
            if (assignment.state != FxState.VERTEX_SHADER && assignment.state != FxState.PIXEL_SHADER) {
                result.apply(assignment, values, engine);
            }
        }
        return result;
    }

    /**
     * Reads a {@code sampler_state} block.
     */
    public static Sampler readSampler(FxEffect effect, List<StateAssignment> states) throws FxException {
        Sampler sampler = new Sampler();
        FxParameterValues values = new FxParameterValues(effect);
        FxEngineValues engine = new FxEngineValues();
        for (StateAssignment assignment : states) {
            if (assignment.state == FxState.TEXTURE) {
                sampler.texture = assignment.kind == ValueKind.PARAMETER ? assignment.parameter : null;
                continue;
            }
            Value value = read(assignment, values, engine);
            if (value != null) {
                applySampler(sampler, assignment.state, value);
            }
        }
        return sampler;
    }

    /** Returns {@code null} for values that are not numeric (textures, shaders). */
    private static Value read(StateAssignment assignment, FxParameterValues values, FxEngineValues engine)
            throws FxException {
        FxEffect effect = values.getEffect();
        return switch (assignment.kind) {
            case CONSTANT -> {
                if (!assignment.valueType.isNumeric()) {
                    yield null;
                }
                if (assignment.valueType != Type.FLOAT) {
                    yield new Value(null, assignment.words);
                }
                float[] floats = new float[assignment.words.length];
                for (int i = 0; i < floats.length; i++) {
                    floats[i] = Float.intBitsToFloat(assignment.words[i]);
                }
                yield new Value(floats, null);
            }
            case PARAMETER -> {
                int index = effect.indexOfParameter(assignment.parameter);
                if (index < 0) {
                    throw new FxException("the parameter '%s' does not exist".formatted(assignment.parameter));
                }
                float[] value = values.resolve(index, engine);
                yield value.length == 0 ? null : new Value(value, null);
            }
            case EXPRESSION -> {
                float[] outputs = values.run(assignment.preshader(), engine);
                if (outputs.length == 16) {
                    // Preshaders return matrices column by column
                    for (int row = 0; row < 4; row++) {
                        for (int column = row + 1; column < 4; column++) {
                            float swap = outputs[row * 4 + column];
                            outputs[row * 4 + column] = outputs[column * 4 + row];
                            outputs[column * 4 + row] = swap;
                        }
                    }
                }
                yield new Value(outputs, null);
            }
            case SOURCE_EXPRESSION -> new Value(assignment.source.evaluate(name -> {
                int index = effect.indexOfParameter(name);
                if (index < 0) {
                    return null;
                }
                Parameter parameter = effect.getParameters().get(index);
                return new FxExpression.Value(Math.max(parameter.rows, 1), Math.max(parameter.columns, 1),
                        values.resolve(index, engine));
            }).data(), null);
            default -> null;
        };
    }

    private void apply(StateAssignment assignment, FxParameterValues values, FxEngineValues engine)
            throws FxException {
        int state = assignment.state;
        int index = assignment.index;
        if (state == FxState.TEXTURE || state == FxState.SAMPLER) {
            requireIndex(index, 16);
            if (state == FxState.TEXTURE) {
                samplers.computeIfAbsent(index, i -> new Sampler()).texture =
                        assignment.kind == ValueKind.PARAMETER ? assignment.parameter : null;
                return;
            }
            Parameter sampler = assignment.kind == ValueKind.PARAMETER
                    ? values.getEffect().findParameter(assignment.parameter) : null;
            if (sampler == null || sampler.samplerStates.isEmpty()) {
                throw new FxException("Sampler[%d] does not name a sampler parameter".formatted(index));
            }
            samplers.put(index, readSampler(values.getEffect(), sampler.samplerStates.get(0)));
            return;
        }

        Value value = read(assignment, values, engine);
        if (value == null) {
            throw new FxException("state %s has no numeric value".formatted(FxState.name(state)));
        }
        if (state >= FxState.ADDRESS_U && state <= FxState.ELEMENT_INDEX) {
            requireIndex(index, 16);
            applySampler(samplers.computeIfAbsent(index, i -> new Sampler()), state, value);
            return;
        }
        if (state >= FxState.COLOR_OP && state <= FxState.TEXTURE_TRANSFORM_FLAGS) {
            requireIndex(index, 8);
            applyStage(index, state, value);
            return;
        }

        int integer = value.integer();
        switch (state) {
            case FxState.ZENABLE -> depthTest = integer != 0;
            case FxState.FILL_MODE -> fill = integer;
            case FxState.ZWRITE_ENABLE -> {
                depthWrite = integer != 0;
                depthWriteAssigned = true;
            }
            case FxState.ZFUNC -> depthFunction = integer;
            case FxState.ALPHA_BLEND_ENABLE -> blend = integer != 0;
            case FxState.SRC_BLEND -> {
                // BOTHSRCALPHA and BOTHINVSRCALPHA set both factors
                sourceBlend = integer == 12 ? 5 : integer == 13 ? 6 : integer;
                if (integer == 12 || integer == 13) {
                    destinationBlend = integer == 12 ? 6 : 5;
                }
            }
            case FxState.DEST_BLEND -> destinationBlend = integer;
            case FxState.BLEND_OP -> blendOperation = integer;
            case FxState.CULL_MODE -> cull = integer;
            case FxState.ALPHA_TEST_ENABLE -> alphaTest = integer != 0;
            case FxState.ALPHA_FUNC -> alphaFunction = integer;
            case FxState.ALPHA_REF -> alphaReference = integer & 0xFF;
            case FxState.COLOR_WRITE_ENABLE -> colorWriteMask = integer & 0xF;
            case FxState.STENCIL_ENABLE -> stencil = integer != 0;
            case FxState.STENCIL_FAIL -> clockwiseStencil[0] = integer;
            case FxState.STENCIL_ZFAIL -> clockwiseStencil[1] = integer;
            case FxState.STENCIL_PASS -> clockwiseStencil[2] = integer;
            case FxState.STENCIL_FUNC -> clockwiseStencil[3] = integer;
            case FxState.STENCIL_REF -> stencilReference = integer;
            case FxState.STENCIL_MASK -> stencilReadMask = integer;
            case FxState.STENCIL_WRITE_MASK -> stencilWriteMask = integer;
            case FxState.TWO_SIDED_STENCIL_MODE -> twoSidedStencil = integer != 0;
            case FxState.CCW_STENCIL_FAIL -> counterClockwiseStencil[0] = integer;
            case FxState.CCW_STENCIL_ZFAIL -> counterClockwiseStencil[1] = integer;
            case FxState.CCW_STENCIL_PASS -> counterClockwiseStencil[2] = integer;
            case FxState.CCW_STENCIL_FUNC -> counterClockwiseStencil[3] = integer;
            case FxState.DEPTH_BIAS -> depthBias = value.real();
            case FxState.SLOPE_SCALE_DEPTH_BIAS -> slopeScaleDepthBias = value.real();
            case FxState.FOG_ENABLE -> fog = integer != 0;
            case FxState.TEXTURE_FACTOR -> textureFactor = value.color();
            case FxState.LIGHTING -> lighting = integer != 0;
            case FxState.AMBIENT -> {
                ambient = value.color();
                ownAmbient = true;
            }
            case FxState.COLOR_VERTEX -> colorVertex = integer != 0;
            case FxState.DIFFUSE_MATERIAL_SOURCE -> diffuseSource = integer;
            case FxState.AMBIENT_MATERIAL_SOURCE -> ambientSource = integer;
            case FxState.EMISSIVE_MATERIAL_SOURCE -> emissiveSource = integer;
            case FxState.VERTEX_BLEND -> vertexBlend = integer;
            case FxState.TEXTURE_TRANSFORM -> {
                requireIndex(index, 8);
                textureTransforms[index] = value.matrix();
            }
            case FxState.MATERIAL_DIFFUSE -> materialDiffuse = value.color();
            case FxState.MATERIAL_AMBIENT -> materialAmbient = value.color();
            case FxState.MATERIAL_EMISSIVE -> materialEmissive = value.color();
            case FxState.LIGHT_ENABLE -> {
                requireIndex(index, 8);
                lightMask = integer != 0 ? lightMask | 1 << index : lightMask & ~(1 << index);
            }
            default -> {
                // The others have no effect here: dithering, clipping, transforms the engine sets, wrap modes ...
            }
        }
    }

    private static void requireIndex(int index, int limit) throws FxException {
        if (index < 0 || index >= limit) {
            throw new FxException("state index %d is out of range".formatted(index));
        }
    }

    private void applyStage(int index, int state, Value value) {
        TextureStage stage = stages[index];
        int integer = value.integer();
        switch (state) {
            case FxState.COLOR_OP -> stage.colorOperation = integer;
            case FxState.COLOR_ARG0 -> stage.colorArguments[2] = integer & 0xFF;
            case FxState.COLOR_ARG1 -> stage.colorArguments[0] = integer & 0xFF;
            case FxState.COLOR_ARG2 -> stage.colorArguments[1] = integer & 0xFF;
            case FxState.ALPHA_OP -> stage.alphaOperation = integer;
            case FxState.ALPHA_ARG0 -> stage.alphaArguments[2] = integer & 0xFF;
            case FxState.ALPHA_ARG1 -> stage.alphaArguments[0] = integer & 0xFF;
            case FxState.ALPHA_ARG2 -> stage.alphaArguments[1] = integer & 0xFF;
            case FxState.RESULT_ARG -> stage.result = integer & 0xFF;
            case FxState.TEX_COORD_INDEX -> stage.texCoordIndex = integer;
            case FxState.TEXTURE_TRANSFORM_FLAGS -> stage.transformFlags = integer;
            case FxState.BUMP_ENV_LSCALE -> bumpLuminance[index][0] = value.real();
            case FxState.BUMP_ENV_LOFFSET -> bumpLuminance[index][1] = value.real();
            default -> bumpMatrices[index][state - FxState.BUMP_ENV_MAT00] = value.real();
        }
    }

    private static void applySampler(Sampler sampler, int state, Value value) {
        int integer = value.integer();
        switch (state) {
            case FxState.ADDRESS_U -> sampler.address[0] = integer;
            case FxState.ADDRESS_V -> sampler.address[1] = integer;
            case FxState.ADDRESS_W -> sampler.address[2] = integer;
            case FxState.BORDER_COLOR -> sampler.borderColor = value.color();
            case FxState.MAG_FILTER -> sampler.magFilter = integer;
            case FxState.MIN_FILTER -> sampler.minFilter = integer;
            case FxState.MIP_FILTER -> sampler.mipFilter = integer;
            case FxState.MIP_MAP_LOD_BIAS -> sampler.lodBias = value.real();
            case FxState.MAX_MIP_LEVEL -> sampler.maxMipLevel = integer;
            case FxState.MAX_ANISOTROPY -> sampler.maxAnisotropy = Math.max(integer, 1);
            default -> {
                // SRGBTexture and ElementIndex: not used by effects of the game
            }
        }
    }
}
