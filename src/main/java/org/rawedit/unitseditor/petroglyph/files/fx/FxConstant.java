package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Shape;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * An entry of a shader's constant table (the {@code CTAB} comment): which registers a named constant occupies.
 *
 * @param rows    rows of the type as the shader declares it
 * @param columns columns of the type as the shader declares it
 */
public record FxConstant(String name, RegisterSet set, int register, int registerCount, Shape shape, Type type,
                         int rows, int columns, int elements) {

    public enum RegisterSet {
        BOOL, INT4, FLOAT4, SAMPLER
    }

    static final int TAG_CTAB = 0x42415443; // "CTAB"

    private static final int HEADER_SIZE = 28;
    private static final int ENTRY_SIZE = 20;
    private static final int TYPE_SIZE = 16;

    /**
     * Reads a constant table.
     *
     * @param table words of the comment after its tag; all offsets in it are relative to the first one
     */
    static List<FxConstant> parseTable(int[] table) throws FxException {
        int size = table.length * 4;
        if (size < HEADER_SIZE) {
            throw new FxException("constant table is shorter than its header");
        }
        int count = table[3];
        int entries = table[4];
        if (entries < 0 || count < 0 || (long) entries + (long) count * ENTRY_SIZE > size) {
            throw new FxException("constant entries do not fit into the table");
        }
        List<FxConstant> constants = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int entry = entries + i * ENTRY_SIZE;
            int setAndIndex = wordAt(table, entry + 4);
            int type = wordAt(table, entry + 12);
            if (type < 0 || type + TYPE_SIZE > size) {
                throw new FxException("type of a constant lies outside the table");
            }
            int classAndType = wordAt(table, type);
            int rowsAndColumns = wordAt(table, type + 4);
            int set = setAndIndex & 0xFFFF;
            Shape shape = Shape.of(classAndType & 0xFFFF);
            if (set >= RegisterSet.values().length || shape == null) {
                throw new FxException("malformed constant table entry");
            }
            constants.add(new FxConstant(textAt(table, wordAt(table, entry)), RegisterSet.values()[set],
                    setAndIndex >>> 16, wordAt(table, entry + 8) & 0xFFFF, shape, Type.of(classAndType >>> 16),
                    rowsAndColumns & 0xFFFF, rowsAndColumns >>> 16, wordAt(table, type + 8) & 0xFFFF));
        }
        return constants;
    }

    private static int wordAt(int[] words, int offset) throws FxException {
        if (offset < 0 || offset + 4 > words.length * 4) {
            throw new FxException("constant table offset out of range");
        }
        int shift = (offset & 3) * 8;
        int low = words[offset >> 2] >>> shift;
        return shift == 0 ? low : low | words[(offset >> 2) + 1] << (32 - shift);
    }

    private static String textAt(int[] words, int offset) {
        StringBuilder text = new StringBuilder();
        for (int i = offset; i >= 0 && i < words.length * 4; i++) {
            int c = words[i >> 2] >>> ((i & 3) * 8) & 0xFF;
            if (c == 0) {
                break;
            }
            text.append(new String(new byte[]{(byte) c}, StandardCharsets.ISO_8859_1));
        }
        return text.toString();
    }

    /**
     * Writes a parameter value into the registers of this constant.
     * <p>
     * Values are stored row by row; a column-major matrix takes one register per column. Only the registers the shader
     * really uses are written, e.g. three of four for a matrix whose last column is never read.
     *
     * @param value        value of the parameter, row by row, element after element
     * @param valueRows    rows of the parameter in the effect
     * @param valueColumns columns of the parameter in the effect
     * @param registers    register file, four floats each
     */
    void pack(float[] value, int valueRows, int valueColumns, float[] registers) {
        int sourceRows = Math.max(valueRows, 1);
        int sourceColumns = Math.max(valueColumns, 1);
        int elementSize = sourceRows * sourceColumns;
        boolean byColumns = shape == Shape.MATRIX_COLUMNS;
        boolean byRows = shape == Shape.MATRIX_ROWS;
        int registersPerElement = byColumns ? columns : byRows ? rows : 1;
        int componentsPerRegister = byColumns ? rows : columns;

        int written = 0;
        for (int element = 0; element < Math.max(elements, 1); element++) {
            for (int reg = 0; reg < registersPerElement; reg++) {
                int target = (register + written) * 4;
                if (written >= registerCount || target + 4 > registers.length) {
                    return;
                }
                for (int component = 0; component < 4; component++) {
                    int row = byColumns ? component : byRows ? reg : 0;
                    int column = byColumns ? reg : component;
                    float result = 0f;
                    if (component < componentsPerRegister && row < sourceRows && column < sourceColumns) {
                        int index = element * elementSize + row * sourceColumns + column;
                        result = index < value.length ? value[index] : 0f;
                    }
                    registers[target + component] = result;
                }
                written++;
            }
        }
    }
}
