package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * One shader stage in GLSL 330, translated from Direct3D byte code ({@link FxShaderTranslator}) or generated for a
 * fixed-function pass ({@link FxFixedFunction}).
 * <p>
 * The generated code uses these uniforms:
 * <ul>
 *     <li>{@code vec4 vs_c[]} / {@code vec4 ps_c[]}: the float constant registers,</li>
 *     <li>{@code ivec4 vs_i[16]} / {@code ps_i[16]} and {@code int vs_b[16]} / {@code ps_b[16]}: the integer and
 *     boolean registers,</li>
 *     <li>{@code ps_s0} ... {@code ps_s15}: the samplers,</li>
 *     <li>{@code vec2 u_halfPixel}: moves the picture by the half pixel Direct3D 9 differs from OpenGL,</li>
 *     <li>{@code ivec2 u_alphaTest}: comparison function and reference of the alpha test,</li>
 *     <li>{@code vec4 u_bump[8]} and {@code vec2 u_bumpLuminance[8]}: bump environment of the texture stages.</li>
 * </ul>
 */
public final class FxShader {

    /** Dimension of a texture a sampler reads. */
    public enum Dimension {
        TEXTURE_2D("sampler2D"), CUBE("samplerCube"), VOLUME("sampler3D");

        final String glsl;

        Dimension(String glsl) {
            this.glsl = glsl;
        }
    }

    /**
     * Vertex attributes by Direct3D semantic; the ordinal is the attribute location.
     */
    public enum Attribute {
        POSITION0, NORMAL0, TEXCOORD0, TEXCOORD1, TEXCOORD2, TEXCOORD3, TANGENT0, BINORMAL0, COLOR0, COLOR1,
        BLENDWEIGHT0, BLENDINDICES0, TEXCOORD4, TEXCOORD5, TEXCOORD6, TEXCOORD7;

        String glsl() {
            return "a_" + name().toLowerCase(Locale.ROOT);
        }
    }

    final boolean vertex;
    /** Everything of the source but the version, the varyings, the uniforms and {@code main}. */
    String code = "";
    /** Copies between varyings and registers around the translated code. */
    String prologue = "";
    String epilogue = "";
    /** Varyings the stage writes (vertex) or reads (pixel). */
    final Set<String> varyings = new TreeSet<>();
    final Set<Attribute> attributes = new TreeSet<>();
    final TreeMap<Integer, Dimension> samplers = new TreeMap<>();
    /** Constants of the shader, from its constant table. */
    List<FxConstant> constants = new ArrayList<>();
    /** Constants the shader defines itself ({@code def}), by register. */
    final Map<Integer, float[]> definedConstants = new TreeMap<>();
    int floatRegisters;
    boolean usesIntegers;
    boolean usesBooleans;
    boolean usesBump;
    boolean usesScreenPosition;
    /** Computes further constant registers on the CPU, may be {@code null}. */
    FxPreshader preshader;

    FxShader(boolean vertex) {
        this.vertex = vertex;
    }

    public boolean isVertexShader() {
        return vertex;
    }

    /** The samplers the shader reads, by register. */
    public Map<Integer, Dimension> getSamplers() {
        return samplers;
    }

    public Set<Attribute> getAttributes() {
        return attributes;
    }

    /** Size of the float register file. */
    public int getFloatRegisters() {
        return floatRegisters;
    }

    public boolean usesIntegers() {
        return usesIntegers;
    }

    public boolean usesBooleans() {
        return usesBooleans;
    }

    public boolean usesBump() {
        return usesBump;
    }

    public List<FxConstant> getConstants() {
        return constants;
    }

    /**
     * Builds the complete source.
     *
     * @param other the other stage of the program. A varying only the pixel shader knows is still written by the vertex
     *              shader (as 0), because OpenGL refuses to link the program otherwise.
     */
    public String source(FxShader other) {
        StringBuilder source = new StringBuilder("#version 330 core\n");
        String prefix = vertex ? "vs" : "ps";
        if (floatRegisters > 0) {
            source.append("uniform vec4 ").append(prefix).append("_c[").append(floatRegisters).append("];\n");
        }
        if (usesIntegers) {
            source.append("uniform ivec4 ").append(prefix).append("_i[16];\n");
        }
        if (usesBooleans) {
            source.append("uniform int ").append(prefix).append("_b[16];\n");
        }
        samplers.forEach((register, dimension) -> source.append("uniform ").append(dimension.glsl).append(' ')
                .append(prefix).append("_s").append(register).append(";\n"));
        if (usesBump) {
            source.append("uniform vec4 u_bump[8];\nuniform vec2 u_bumpLuminance[8];\n");
        }

        Set<String> interfaceNames = new TreeSet<>(varyings);
        if (vertex) {
            interfaceNames.addAll(other.varyings);
            source.append("uniform vec2 u_halfPixel;\n");
            for (Attribute attribute : attributes) {
                source.append("layout(location = ").append(attribute.ordinal()).append(") in vec4 ")
                        .append(attribute.glsl()).append(";\n");
            }
        } else {
            source.append("uniform ivec2 u_alphaTest;\nout vec4 fragColor;\n");
            if (usesScreenPosition) {
                source.append("layout(origin_upper_left) in vec4 gl_FragCoord;\n");
            }
        }
        for (String name : interfaceNames) {
            source.append(vertex ? "out" : "in").append(" vec4 ").append(name).append(";\n");
        }
        source.append(code);

        source.append("void main() {\n");
        if (vertex) {
            for (String name : interfaceNames) {
                if (!varyings.contains(name)) {
                    source.append("    ").append(name).append(" = vec4(0.0);\n");
                }
            }
        }
        source.append(prologue).append("    shader_main();\n").append(epilogue);
        if (vertex) {
            // Clip space: Direct3D's depth is 0..w, and its pixels lie half a pixel further up and left
            source.append("""
                        gl_Position = vec4(o_pos.xy + u_halfPixel * o_pos.w, 2.0 * o_pos.z - o_pos.w, o_pos.w);
                    }
                    """);
        } else {
            source.append("""
                        if (u_alphaTest.x != 8) {
                            int alpha = int(floor(clamp(o_color.a, 0.0, 1.0) * 255.0 + 0.5));
                            int reference = u_alphaTest.y;
                            bool passed = u_alphaTest.x == 2 ? alpha < reference
                                    : u_alphaTest.x == 3 ? alpha == reference
                                    : u_alphaTest.x == 4 ? alpha <= reference
                                    : u_alphaTest.x == 5 ? alpha > reference
                                    : u_alphaTest.x == 6 ? alpha != reference
                                    : u_alphaTest.x == 7 ? alpha >= reference : false;
                            if (!passed) {
                                discard;
                            }
                        }
                        fragColor = o_color;
                    }
                    """);
        }
        return source.toString();
    }
}
