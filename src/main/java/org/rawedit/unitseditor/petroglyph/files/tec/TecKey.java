package org.rawedit.unitseditor.petroglyph.files.tec;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A key of a camera path: a list of fields, each with a number and its raw bytes. The order of the fields and those of
 * unknown use are kept, so an unchanged key is written exactly as it was read.
 */
public final class TecKey {

    /** Time in steps of 1/30 s (int). */
    public static final int TIME = 0;
    /** Position in the world (3 floats). */
    public static final int POSITION = 1;
    /** A second vector of unknown use (3 floats). */
    public static final int VECTOR = 2;
    /** Kind of movement up to the next key (int), see {@link Mode}. */
    public static final int MODE = 3;
    /** Slot of the object the key is bound to, -1 for none (int). */
    public static final int OBJECT = 4;
    /** Unknown, always 0 in the original files (int). */
    public static final int INDEX = 5;
    public static final int TENSION = 6;
    public static final int CONTINUITY = 7;
    public static final int BIAS = 8;
    /** Value of field of view and roll keys (float, degrees). */
    public static final int VALUE = 9;
    /** Offset from the bound object in its own axes (3 floats). */
    public static final int OFFSET = 10;
    public static final int EASE_OUT = 11;
    public static final int EASE_IN = 12;
    /** Shake events only: amplitude and frequency, the exact meaning is unknown. */
    public static final int SHAKE_A = 13;
    public static final int SHAKE_B = 14;
    public static final int SHAKE_C = 18;
    public static final int SHAKE_D = 19;
    /** Duration of a turn in steps (int). */
    public static final int ORBIT_PERIOD = 22;
    /** Direction of the turn (one byte). */
    public static final int ORBIT_REVERSE = 23;

    /**
     * How the camera moves from a key to the next one.
     */
    public enum Mode {
        SPLINE, ARC, HOLD, ORBIT
    }

    private static final class Field {
        final int id;
        byte[] data;

        Field(int id, byte[] data) {
            this.id = id;
            this.data = data;
        }
    }

    private final int chunk;
    private final List<Field> fields = new ArrayList<>();

    /**
     * @param chunk the chunk number: 4 for camera and look-at keys, 5 for values, 7 for shake events
     */
    TecKey(int chunk) {
        this.chunk = chunk;
    }

    public int chunk() {
        return chunk;
    }

    void add(int id, byte[] data) {
        fields.add(new Field(id, data));
    }

    int fieldCount() {
        return fields.size();
    }

    int fieldId(int index) {
        return fields.get(index).id;
    }

    byte[] fieldData(int index) {
        return fields.get(index).data;
    }

    public TecKey copy() {
        TecKey copy = new TecKey(chunk);
        for (Field field : fields) {
            copy.add(field.id, field.data.clone());
        }
        return copy;
    }

    private Field find(int id) {
        for (Field field : fields) {
            if (field.id == id) {
                return field;
            }
        }
        return null;
    }

    public boolean has(int id) {
        return find(id) != null;
    }

    private Field findOrAdd(int id, int size) {
        Field field = find(id);
        if (field == null) {
            field = new Field(id, new byte[size]);
            fields.add(field);
        } else if (field.data.length < size) {
            field.data = Arrays.copyOf(field.data, size);
        }
        return field;
    }

    private static ByteBuffer buffer(Field field) {
        return ByteBuffer.wrap(field.data).order(ByteOrder.LITTLE_ENDIAN);
    }

    public int getInt(int id) {
        Field field = find(id);
        return field == null || field.data.length < 4 ? 0 : buffer(field).getInt(0);
    }

    public void setInt(int id, int value) {
        buffer(findOrAdd(id, 4)).putInt(0, value);
    }

    public float getFloat(int id) {
        return getFloat(id, 0);
    }

    /**
     * A component of a vector (0-2) or a single float (component 0).
     */
    public float getFloat(int id, int component) {
        Field field = find(id);
        return field == null || field.data.length < component * 4 + 4 ? 0 : buffer(field).getFloat(component * 4);
    }

    public void setFloat(int id, int component, float value) {
        int size = id == POSITION || id == VECTOR || id == OFFSET ? 12 : 4;
        buffer(findOrAdd(id, size)).putFloat(component * 4, value);
    }

    public boolean getBoolean(int id) {
        Field field = find(id);
        return field != null && field.data.length > 0 && field.data[0] != 0;
    }

    public void setBoolean(int id, boolean value) {
        findOrAdd(id, 1).data[0] = (byte) (value ? 1 : 0);
    }

    public int time() {
        return getInt(TIME);
    }

    /**
     * The mode, {@link Mode#SPLINE} for unknown numbers.
     */
    public Mode mode() {
        int mode = getInt(MODE);
        return mode >= 0 && mode < Mode.values().length ? Mode.values()[mode] : Mode.SPLINE;
    }

    /**
     * The point the game uses: the offset if the key is bound to an object, otherwise the position in the world.
     */
    public double[] point() {
        int id = getInt(OBJECT) >= 0 && has(OFFSET) ? OFFSET : POSITION;
        return new double[]{getFloat(id, 0), getFloat(id, 1), getFloat(id, 2)};
    }
}
