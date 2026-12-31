package org.rawedit.unitseditor.petroglyph.files.fx;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Direct3D 9 effect ({@code fx_2_0}): parameters, techniques with their passes, and the objects (strings, shader byte
 * code) they refer to.
 * <p>
 * The structure is the same whether the effect was read from a compiled {@code .fxo} ({@link #parse}) or compiled from
 * a {@code .fx} source, so everything that renders an effect does not need to know where it came from. An effect is not
 * changed after it was built and may be shared between threads.
 */
public final class FxEffect {

    /**
     * Parameter types, in the order of {@code D3DXPARAMETER_TYPE}.
     */
    public enum Type {
        VOID, BOOL, INT, FLOAT, STRING, TEXTURE, TEXTURE_1D, TEXTURE_2D, TEXTURE_3D, TEXTURE_CUBE, SAMPLER, SAMPLER_1D,
        SAMPLER_2D, SAMPLER_3D, SAMPLER_CUBE, PIXEL_SHADER, VERTEX_SHADER, PIXEL_FRAGMENT, VERTEX_FRAGMENT, UNSUPPORTED;

        private static final Type[] VALUES = values();

        static Type of(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : UNSUPPORTED;
        }

        public boolean isSampler() {
            return ordinal() >= SAMPLER.ordinal() && ordinal() <= SAMPLER_CUBE.ordinal();
        }

        public boolean isTexture() {
            return ordinal() >= TEXTURE.ordinal() && ordinal() <= TEXTURE_CUBE.ordinal();
        }

        public boolean isNumeric() {
            return this == BOOL || this == INT || this == FLOAT;
        }
    }

    /**
     * Parameter classes, in the order of {@code D3DXPARAMETER_CLASS}.
     */
    public enum Shape {
        SCALAR, VECTOR, MATRIX_ROWS, MATRIX_COLUMNS, OBJECT, STRUCT;

        private static final Shape[] VALUES = values();

        static Shape of(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : null;
        }
    }

    /**
     * How the value of a state assignment is given.
     */
    public enum ValueKind {
        /** A constant stored in the effect, or an object id ({@code VertexShader = <object>}). */
        CONSTANT,
        /** The value of another parameter ({@code Texture = (BaseTexture);}). */
        PARAMETER,
        /** A preshader evaluated on the CPU ({@code AlphaBlendEnable = (Diffuse.w < 1.0);}). */
        EXPRESSION,
        /** An element of a parameter array selected by a preshader ({@code VertexShader = (vsArray[i]);}). */
        ARRAY_SELECTOR,
        /** Shader byte code given inline for this state. */
        SHADER_CODE,
        /** An expression of an effect compiled from source, kept as a syntax tree. */
        SOURCE_EXPRESSION
    }

    /**
     * One state assignment of a pass or a sampler: {@code state[index] = value}.
     */
    public static final class StateAssignment {
        /** State identifier, see {@link FxState}. */
        public int state;
        /** Slot of indexed states (texture stage, sampler, light), otherwise 0. */
        public int index;
        public Type valueType = Type.VOID;
        public ValueKind kind = ValueKind.CONSTANT;
        /** The constant as raw 32-bit words, or object ids. */
        public int[] words = {};
        /** The referenced parameter of {@code PARAMETER} and {@code ARRAY_SELECTOR}. */
        public String parameter;
        /** The preshader or the shader byte code. */
        public int[] code = {};
        /** The syntax tree of a {@code SOURCE_EXPRESSION}. */
        public FxExpression source;
        private volatile FxPreshader decoded;

        /** The decoded preshader of an {@code EXPRESSION} or {@code ARRAY_SELECTOR}; decoded once. */
        FxPreshader preshader() throws FxException {
            FxPreshader result = decoded;
            if (result == null) {
                result = new FxPreshader(code);
                decoded = result;
            }
            return result;
        }
    }

    /**
     * A parameter or an annotation.
     */
    public static final class Parameter {
        public String name = "";
        public String semantic = "";
        public Type type = Type.VOID;
        public Shape shape = Shape.SCALAR;
        public int rows;
        public int columns;
        /** Array length, 0 if the parameter is not an array. */
        public int elements;
        public List<Parameter> members = List.of();
        public List<Parameter> annotations = List.of();
        /** Initial value as raw 32-bit words, or object ids; {@code null} if the effect gives none. */
        public int[] value;
        /** The {@code sampler_state} block of each element of a sampler parameter. */
        public List<List<StateAssignment>> samplerStates = List.of();

        /** Number of 32-bit words of a numeric value of this type. */
        long numericWords() {
            long words = 0;
            if (shape == Shape.STRUCT) {
                for (Parameter member : members) {
                    words += member.numericWords();
                }
            } else {
                words = (long) rows * columns;
            }
            return elements != 0 ? words * elements : words;
        }
    }

    /**
     * One pass of a technique.
     */
    public static final class Pass {
        public String name = "";
        public List<Parameter> annotations = List.of();
        public List<StateAssignment> states = new ArrayList<>();

        /**
         * Whether the pass only resets states for the following draw (annotation {@code bool AlamoCleanup = true}).
         * Drawing it would paint the mesh with default states.
         */
        public boolean isCleanup() {
            for (Parameter annotation : annotations) {
                if (annotation.name.equals("AlamoCleanup") && annotation.type == Type.BOOL && annotation.value != null
                        && annotation.value.length > 0 && annotation.value[0] != 0) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * One technique.
     */
    public static final class Technique {
        public String name = "";
        public List<Parameter> annotations = List.of();
        public List<Pass> passes = new ArrayList<>();
    }

    private final List<Parameter> parameters;
    private final List<Technique> techniques;
    private final List<byte[]> objects;
    private final Map<String, Integer> parameterIndices = new HashMap<>();

    /**
     * Creates an effect from its parts.
     *
     * @param objects data of the numbered objects: characters of strings, byte code of shaders, empty for the others.
     *                Object 0 means "no shader".
     */
    FxEffect(List<Parameter> parameters, List<Technique> techniques, List<byte[]> objects) {
        this.parameters = List.copyOf(parameters);
        this.techniques = List.copyOf(techniques);
        this.objects = List.copyOf(objects);
        for (int i = 0; i < parameters.size(); i++) {
            parameterIndices.putIfAbsent(parameters.get(i).name, i);
        }
    }

    /**
     * Reads a compiled effect.
     *
     * @param data       content of the {@code .fxo} file
     * @param sourceName name used in error messages
     *
     * @throws FxException if the data is not a well-formed {@code fx_2_0} effect
     */
    public static FxEffect parse(byte[] data, String sourceName) throws FxException {
        return new FxEffectReader(data, sourceName).read();
    }

    public List<Parameter> getParameters() {
        return parameters;
    }

    public List<Technique> getTechniques() {
        return techniques;
    }

    /**
     * Returns the data of an object, empty for unknown ids and for objects without data.
     */
    public byte[] getObject(int id) {
        return id >= 0 && id < objects.size() ? objects.get(id) : new byte[0];
    }

    public int getObjectCount() {
        return objects.size();
    }

    /**
     * Returns the index of the parameter with this name (case-sensitive like {@code GetParameterByName}), or -1.
     */
    public int indexOfParameter(String name) {
        return parameterIndices.getOrDefault(name, -1);
    }

    /**
     * Returns the parameter with this name or {@code null}.
     */
    public Parameter findParameter(String name) {
        int index = indexOfParameter(name);
        return index < 0 ? null : parameters.get(index);
    }

    /**
     * Returns the text of a string object, e.g. the value of the annotation {@code string LOD = "DX9"}.
     */
    public String getString(int id) {
        byte[] data = getObject(id);
        int length = data.length;
        while (length > 0 && data[length - 1] == 0) {
            length--;
        }
        return new String(data, 0, length, StandardCharsets.ISO_8859_1);
    }

    /**
     * Returns the text of a string annotation, or an empty string if there is none with this name.
     */
    public String getStringAnnotation(List<Parameter> annotations, String name) {
        for (Parameter annotation : annotations) {
            if (annotation.name.equals(name) && annotation.type == Type.STRING && annotation.value != null
                    && annotation.value.length > 0) {
                return getString(annotation.value[0]);
            }
        }
        return "";
    }
}
