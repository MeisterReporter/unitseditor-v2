package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

import java.util.Arrays;

/**
 * A named value a material hands to its shader.
 */
public class MaterialParameter {

    /**
     * The kinds of values, with the id of the chunk they are stored in.
     */
    public enum Type {
        INT(0x10102, 1),
        FLOAT(0x10103, 1),
        FLOAT3(0x10104, 3),
        TEXTURE(0x10105, 0),
        FLOAT4(0x10106, 4);

        private final int chunkId;
        private final int components;

        Type(int chunkId, int components) {
            this.chunkId = chunkId;
            this.components = components;
        }

        public int getChunkId() {
            return chunkId;
        }

        /**
         * Count of numbers, 0 for a texture.
         */
        public int getComponents() {
            return components;
        }

        /**
         * The type stored in chunks with the given id, or null if they hold something else.
         */
        public static Type fromChunkId(int id) {
            for (Type type : values()) {
                if (type.chunkId == id) return type;
            }
            return null;
        }

        public Object defaultValue() {
            return switch (this) {
                case INT -> 0;
                case FLOAT -> 0.0f;
                case FLOAT3 -> new float[3];
                case FLOAT4 -> new float[4];
                case TEXTURE -> "None";
            };
        }
    }

    private final AlamoChunk chunk;
    private final String name;
    private final Type type;
    private Object value;

    /**
     * @param chunk the chunk the parameter was read from, or null for a new one
     * @param value an Integer, a Float, a float[] or, for a texture, a String
     */
    public MaterialParameter(AlamoChunk chunk, String name, Type type, Object value) {
        this.chunk = chunk;
        this.name = name;
        this.type = type;
        this.value = value;
    }

    public AlamoChunk getChunk() {
        return chunk;
    }

    public String getName() {
        return name;
    }

    public Type getType() {
        return type;
    }

    public Object getValue() {
        return value;
    }

    void setValue(Object value) {
        this.value = value;
    }

    /**
     * Compares two parameter values. Arrays are compared by their numbers.
     */
    public static boolean sameValue(Object a, Object b) {
        if (a instanceof float[] x && b instanceof float[] y) return Arrays.equals(x, y);
        return a.equals(b);
    }

    @Override
    public String toString() {
        return name + "=" + (value instanceof float[] floats ? Arrays.toString(floats) : value);
    }
}
