package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxConstant.RegisterSet;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Shape;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxPassState.TextureStage;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Attribute;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.util.Set;

/**
 * Generates shaders for the parts of the fixed-function pipeline that effects use: vertex lighting, texture coordinate
 * generation and transforms, and the texture stages.
 * <p>
 * The constants of the generated shaders carry the semantic of an engine value ({@link FxEngineParameter}) or one of
 * the {@code FF_...} names of {@link #valueOf}.
 */
final class FxFixedFunction {

    private static final int STAGES = 8;

    // D3DTOP values the generator treats specially
    private static final int DISABLE = 1;
    private static final int BLEND_TEXTURE_ALPHA = 13;
    private static final int BLEND_TEXTURE_ALPHA_PREMULTIPLIED = 15;
    private static final int MULTIPLY_ADD = 25;
    private static final int LERP = 26;

    private static final int GENERATE_NORMAL = 0x10000;
    private static final int GENERATE_POSITION = 0x20000;
    private static final int PROJECTED = 256;

    private FxFixedFunction() {
    }

    /**
     * Returns the value of an {@code FF_...} constant, or {@code null} for other names.
     */
    static float[] valueOf(FxPassState state, String name) {
        return switch (name) {
            case "FF_MATERIAL_DIFFUSE" -> state.materialDiffuse;
            case "FF_MATERIAL_AMBIENT" -> state.materialAmbient;
            case "FF_MATERIAL_EMISSIVE" -> state.materialEmissive;
            case "FF_AMBIENT" -> state.ambient;
            case "FF_TEXTURE_FACTOR" -> state.textureFactor;
            default -> name.startsWith("FF_TEXTURE_TRANSFORM_")
                    ? state.textureTransforms[name.charAt(name.length() - 1) - '0'] : null;
        };
    }

    /** Adds a constant and returns the index of its first register. */
    private static int constant(FxShader shader, String name, boolean matrix) {
        for (FxConstant constant : shader.constants) {
            if (constant.name().equals(name)) {
                return constant.register();
            }
        }
        int register = shader.floatRegisters;
        shader.constants.add(new FxConstant(name, RegisterSet.FLOAT4, register, matrix ? 4 : 1,
                matrix ? Shape.MATRIX_COLUMNS : Shape.VECTOR, Type.FLOAT, matrix ? 4 : 1, 4, 0));
        shader.floatRegisters += matrix ? 4 : 1;
        return register;
    }

    private static String vector(FxShader shader, String name) {
        return (shader.vertex ? "vs_c[" : "ps_c[") + constant(shader, name, false) + "]";
    }

    /** {@code mul(vector, matrix)}; the registers hold the columns of the matrix. */
    private static String transform(FxShader shader, String vector, String matrix) {
        int register = constant(shader, matrix, true);
        return "vec4(dot(%1$s, vs_c[%2$d]), dot(%1$s, vs_c[%3$d]), dot(%1$s, vs_c[%4$d]), dot(%1$s, vs_c[%5$d]))"
                .formatted(vector, register, register + 1, register + 2, register + 3);
    }

    private static int activeStages(FxPassState state) {
        int count = 0;
        while (count < STAGES && state.stages[count].colorOperation != DISABLE) {
            count++;
        }
        return count;
    }

    private static boolean samplesTexture(TextureStage stage) {
        return samplesTexture(stage.colorOperation, stage.colorArguments)
                || samplesTexture(stage.alphaOperation, stage.alphaArguments);
    }

    private static boolean samplesTexture(int operation, int[] arguments) {
        if (operation == DISABLE) {
            return false;
        }
        boolean three = operation == MULTIPLY_ADD || operation == LERP;
        return operation == BLEND_TEXTURE_ALPHA || operation == BLEND_TEXTURE_ALPHA_PREMULTIPLIED
                || (arguments[0] & 0xF) == 2 || (arguments[1] & 0xF) == 2 || three && (arguments[2] & 0xF) == 2;
    }

    /**
     * Generates the vertex stage.
     *
     * @param vertexColor whether the vertices have a colour. Without one the unlit colour is white and a lit surface
     *                    takes its material colours, as in Direct3D
     * @param pixelShader the pixel shader that reads the result, or {@code null} for the fixed-function one
     */
    static FxShader vertexShader(FxPassState state, boolean vertexColor, FxShader pixelShader) throws FxException {
        if (state.vertexBlend != 0) {
            throw new FxException("fixed-function vertex blending is not supported");
        }
        FxShader shader = new FxShader(true);
        StringBuilder body = new StringBuilder();
        String position = Attribute.POSITION0.glsl();
        String normal = Attribute.NORMAL0.glsl();
        shader.attributes.add(Attribute.POSITION0);
        body.append("    o_pos = ").append(transform(shader, position, "WORLDVIEWPROJECTION")).append(";\n");

        shader.varyings.add("v_color0");
        if (state.lighting) {
            shader.attributes.add(Attribute.NORMAL0);
            boolean useColor = state.colorVertex && vertexColor;
            String diffuse = materialColor(shader, useColor && state.diffuseSource == 1, "FF_MATERIAL_DIFFUSE");
            String ambient = materialColor(shader, useColor && state.ambientSource == 1, "FF_MATERIAL_AMBIENT");
            String emissive = materialColor(shader, useColor && state.emissiveSource == 1, "FF_MATERIAL_EMISSIVE");
            body.append("    vec3 n = normalize(")
                    .append(transform(shader, "vec4(" + normal + ".xyz, 0.0)", "WORLD")).append(".xyz);\n");
            body.append("    vec3 light = ").append(emissive).append(".rgb + ")
                    .append(vector(shader, state.ownAmbient ? "FF_AMBIENT" : "GLOBAL_AMBIENT")).append(".rgb * ")
                    .append(ambient).append(".rgb;\n");
            for (int i = 0; i < 3; i++) {
                if ((state.lightMask & 1 << i) != 0) {
                    body.append("    light += max(0.0, dot(n, normalize(").append(vector(shader, "DIR_LIGHT_VEC_" + i))
                            .append(".xyz))) * ").append(vector(shader, "DIR_LIGHT_DIFFUSE_" + i)).append(".rgb * ")
                            .append(diffuse).append(".rgb;\n");
                }
            }
            body.append("    v_color0 = vec4(clamp(light, 0.0, 1.0), ").append(diffuse).append(".a);\n");
        } else if (vertexColor) {
            shader.attributes.add(Attribute.COLOR0);
            body.append("    v_color0 = ").append(Attribute.COLOR0.glsl()).append(";\n");
        } else {
            body.append("    v_color0 = vec4(1.0);\n");
        }

        int stages = pixelShader == null ? activeStages(state) : STAGES;
        for (int i = 0; i < stages; i++) {
            TextureStage stage = state.stages[i];
            String varying = "v_texcoord" + i;
            if (pixelShader == null ? !samplesTexture(stage) : !pixelShader.varyings.contains(varying)) {
                continue;
            }
            int set = stage.texCoordIndex & 0xFFFF;
            String coordinate = switch (stage.texCoordIndex & 0xFFFF0000) {
                case 0 -> {
                    if (set >= STAGES) {
                        throw new FxException("texture coordinate set %d does not exist".formatted(set));
                    }
                    Attribute attribute = Attribute.valueOf("TEXCOORD" + set);
                    shader.attributes.add(attribute);
                    yield "vec4(" + attribute.glsl() + ".xy, 1.0, 0.0)";
                }
                case GENERATE_POSITION -> "vec4(" + transform(shader, position, "WORLDVIEW") + ".xyz, 1.0)";
                case GENERATE_NORMAL -> {
                    shader.attributes.add(Attribute.NORMAL0);
                    yield "vec4(normalize(" + transform(shader, "vec4(" + normal + ".xyz, 0.0)", "WORLDVIEW")
                            + ".xyz), 1.0)";
                }
                default -> throw new FxException("texture coordinate generation 0x%x is not supported"
                        .formatted(stage.texCoordIndex));
            };
            body.append("    vec4 coordinate").append(i).append(" = ").append(coordinate).append(";\n");
            if ((stage.transformFlags & 0xFF) != 0) {
                coordinate = transform(shader, "coordinate" + i, "FF_TEXTURE_TRANSFORM_" + i);
            } else {
                coordinate = "coordinate" + i;
            }
            shader.varyings.add(varying);
            body.append("    ").append(varying).append(" = ").append(coordinate).append(";\n");
        }
        shader.code = "vec4 o_pos;\nvoid shader_main() {\n" + body + "}\n";
        return shader;
    }

    private static String materialColor(FxShader shader, boolean fromVertex, String constant) {
        if (fromVertex) {
            shader.attributes.add(Attribute.COLOR0);
            return Attribute.COLOR0.glsl();
        }
        return vector(shader, constant);
    }

    /**
     * Generates the pixel stage from the texture stages.
     */
    static FxShader pixelShader(FxPassState state) throws FxException {
        if (state.fog) {
            throw new FxException("fixed-function fog is not supported");
        }
        FxShader shader = new FxShader(false);
        shader.varyings.add("v_color0");
        StringBuilder body = new StringBuilder("""
                    vec4 diffuse = v_color0;
                    vec4 current = diffuse;
                    vec4 temp = vec4(0.0);
                    vec4 specular = vec4(0.0);
                """);
        for (int i = 0; i < activeStages(state); i++) {
            TextureStage stage = state.stages[i];
            if (samplesTexture(stage)) {
                String varying = "v_texcoord" + i;
                shader.varyings.add(varying);
                shader.samplers.put(i, Dimension.TEXTURE_2D);
                int count = stage.transformFlags & 0xFF;
                String divisor = (stage.transformFlags & PROJECTED) == 0 ? ""
                        : " / " + varying + (count == 3 ? ".z" : ".w");
                body.append("    vec4 texture").append(i).append(" = texture(ps_s").append(i).append(", ")
                        .append(varying).append(".xy").append(divisor).append(");\n");
            }
            String color = operation(shader, stage.colorOperation, stage.colorArguments, i, false);
            String alpha = stage.alphaOperation == DISABLE ? "current.a"
                    : operation(shader, stage.alphaOperation, stage.alphaArguments, i, true);
            body.append("    ").append((stage.result & 0xF) == 5 ? "temp" : "current").append(" = clamp(vec4(")
                    .append(color).append(", ").append(alpha).append("), 0.0, 1.0);\n");
        }
        shader.code = "vec4 o_color;\nvoid shader_main() {\n" + body + "    o_color = current;\n}\n";
        return shader;
    }

    /** An argument ({@code D3DTA}) as an expression that can take a swizzle. */
    private static String argument(FxShader shader, int argument, int stage) throws FxException {
        String value = switch (argument & 0xF) {
            case 0 -> "diffuse";
            case 1 -> "current";
            case 2 -> "texture" + stage;
            case 3 -> vector(shader, "FF_TEXTURE_FACTOR");
            case 4 -> "specular";
            case 5 -> "temp";
            default -> throw new FxException("texture stage argument 0x%x is not supported".formatted(argument));
        };
        if ((argument & 0x20) != 0) {
            value += ".aaaa";
        }
        return (argument & 0x10) != 0 ? "(1.0 - " + value + ")" : value;
    }

    private static String operation(FxShader shader, int operation, int[] arguments, int stage, boolean alpha)
            throws FxException {
        String part = alpha ? ".a" : ".rgb";
        String full1 = argument(shader, arguments[0], stage);
        String a = full1 + part;
        String b = argument(shader, arguments[1], stage) + part;
        String blend = "mix(" + b + ", " + a + ", %s.a)";
        String expression = switch (operation) {
            case 2 -> a;
            case 3 -> b;
            case 4 -> a + " * " + b;
            case 5 -> a + " * " + b + " * 2.0";
            case 6 -> a + " * " + b + " * 4.0";
            case 7 -> a + " + " + b;
            case 8 -> a + " + " + b + " - 0.5";
            case 9 -> "(" + a + " + " + b + " - 0.5) * 2.0";
            case 10 -> a + " - " + b;
            case 11 -> a + " + " + b + " - " + a + " * " + b;
            case 12 -> blend.formatted("diffuse");
            case BLEND_TEXTURE_ALPHA -> blend.formatted("texture" + stage);
            case 14 -> blend.formatted(vector(shader, "FF_TEXTURE_FACTOR"));
            case BLEND_TEXTURE_ALPHA_PREMULTIPLIED -> a + " + " + b + " * (1.0 - texture" + stage + ".a)";
            case 16 -> blend.formatted("current");
            case 18 -> a + " + " + full1 + ".a * " + b;
            case 19 -> a + " * " + b + " + " + full1 + ".a";
            case 20 -> "(1.0 - " + full1 + ".a) * " + b + " + " + a;
            case 21 -> "(1.0 - " + a + ") * " + b + " + " + full1 + ".a";
            case 24 -> alpha
                    ? "dot(vec3(" + a + " - 0.5), vec3(" + b + " - 0.5)) * 4.0"
                    : "vec3(dot(" + a + " - 0.5, " + b + " - 0.5) * 4.0)";
            case MULTIPLY_ADD -> argument(shader, arguments[2], stage) + part + " + " + a + " * " + b;
            case LERP -> "mix(" + b + ", " + a + ", " + argument(shader, arguments[2], stage) + part + ")";
            default -> throw new FxException("texture stage operation %d is not supported".formatted(operation));
        };
        if (alpha && Set.of(18, 19, 20, 21).contains(operation)) {
            throw new FxException("texture stage operation %d is not supported for alpha".formatted(operation));
        }
        return expression;
    }
}
