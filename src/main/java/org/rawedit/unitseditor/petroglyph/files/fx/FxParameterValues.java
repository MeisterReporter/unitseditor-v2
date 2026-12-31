package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Shape;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * The values one material gives to the parameters of an effect. They start with the initial values of the effect file.
 */
public final class FxParameterValues {

    private static final float[] EMPTY = {};

    private final FxEffect effect;
    private final float[][] values;

    public FxParameterValues(FxEffect effect) {
        this.effect = effect;
        List<Parameter> parameters = effect.getParameters();
        values = new float[parameters.size()][];
        for (int i = 0; i < values.length; i++) {
            Parameter parameter = parameters.get(i);
            if (!parameter.type.isNumeric() || parameter.shape == Shape.STRUCT || parameter.shape == Shape.OBJECT) {
                values[i] = EMPTY;
                continue;
            }
            values[i] = new float[Math.max(parameter.elements, 1) * Math.max(parameter.rows, 1)
                    * Math.max(parameter.columns, 1)];
            int[] words = parameter.value == null ? new int[0] : parameter.value;
            for (int w = 0; w < Math.min(words.length, values[i].length); w++) {
                values[i][w] = parameter.type == Type.FLOAT ? Float.intBitsToFloat(words[w])
                        : parameter.type == Type.INT ? words[w] : words[w] != 0 ? 1f : 0f;
            }
        }
    }

    public FxEffect getEffect() {
        return effect;
    }

    /**
     * Returns the value of the parameter with this index (not a copy), empty for textures and other objects.
     */
    public float[] get(int index) {
        return index >= 0 && index < values.length ? values[index] : EMPTY;
    }

    /**
     * Sets a numeric parameter; missing components become 0.
     *
     * @return {@code false} if the effect has no numeric parameter with this name
     */
    public boolean set(String name, float... value) {
        int index = effect.indexOfParameter(name);
        if (index < 0 || values[index].length == 0) {
            return false;
        }
        int count = Math.min(value.length, values[index].length);
        System.arraycopy(value, 0, values[index], 0, count);
        Arrays.fill(values[index], count, values[index].length, 0f);
        return true;
    }

    /**
     * Returns the value a parameter has for the next draw: the engine's, the material's or the initial one.
     */
    float[] resolve(int index, FxEngineValues engine) {
        float[] engineValue = engine.get(FxEngineParameter.of(effect.getParameters().get(index)));
        return engineValue != null ? engineValue : values[index];
    }

    /**
     * Fills the registers of the float constants. Constants that belong to no parameter are left as they are.
     *
     * @param missing receives the names of constants the effect has no parameter for, may be {@code null}
     */
    void fillRegisters(List<FxConstant> constants, FxEngineValues engine, float[] registers,
                       Consumer<FxConstant> missing) {
        for (FxConstant constant : constants) {
            if (constant.set() != FxConstant.RegisterSet.FLOAT4) {
                continue;
            }
            int index = effect.indexOfParameter(constant.name());
            if (index < 0) {
                if (missing != null) {
                    missing.accept(constant);
                }
                continue;
            }
            Parameter parameter = effect.getParameters().get(index);
            constant.pack(resolve(index, engine), parameter.rows, parameter.columns, registers);
        }
    }

    /**
     * Runs a preshader with the current values.
     */
    float[] run(FxPreshader preshader, FxEngineValues engine) throws FxException {
        float[] inputs = new float[preshader.getInputFloats()];
        fillRegisters(preshader.getConstants(), engine, inputs, null);
        return preshader.evaluate(inputs);
    }
}
