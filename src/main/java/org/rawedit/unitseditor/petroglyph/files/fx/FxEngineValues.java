package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.Arrays;

/**
 * The current values of the {@link FxEngineParameter}s. A parameter that was not set keeps the initial value the
 * effect file gives it.
 */
public final class FxEngineValues {

    private final float[][] values = new float[FxEngineParameter.values().length][];
    private final boolean[] set = new boolean[values.length];

    /**
     * Sets a value; missing components become 0.
     */
    public void set(FxEngineParameter parameter, float... value) {
        int index = parameter.ordinal();
        if (values[index] == null) {
            values[index] = new float[parameter.size()];
        }
        int count = Math.min(value.length, parameter.size());
        System.arraycopy(value, 0, values[index], 0, count);
        Arrays.fill(values[index], count, parameter.size(), 0f);
        set[index] = true;
    }

    public void clear(FxEngineParameter parameter) {
        set[parameter.ordinal()] = false;
    }

    /**
     * Returns the value (not a copy), or {@code null} if it is not set.
     */
    public float[] get(FxEngineParameter parameter) {
        return parameter != null && set[parameter.ordinal()] ? values[parameter.ordinal()] : null;
    }
}
