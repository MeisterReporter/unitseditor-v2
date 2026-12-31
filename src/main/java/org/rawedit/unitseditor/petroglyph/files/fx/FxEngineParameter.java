package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The values the engine gives to effects, named by the semantic of the effect parameter ({@code AlamoEngine.fxh}).
 * Matrices are Direct3D row-vector matrices, stored row by row.
 */
public enum FxEngineParameter {
    PROJECTION(16),
    WORLD(16),
    WORLDVIEW(16),
    WORLDVIEWPROJECTION(16),
    VIEWPROJECTION(16),
    VIEW(16),
    WORLDINVERSE(16),
    VIEWINVERSE(16),
    WORLDVIEWINVERSE(16),
    EYE_POSITION(4),
    EYE_OBJ_POSITION(4),
    RESOLUTION_CONSTANTS(4),
    GLOBAL_AMBIENT(4),
    DIR_LIGHT_VEC_0(4),
    DIR_LIGHT_VEC_1(4),
    DIR_LIGHT_VEC_2(4),
    DIR_LIGHT_OBJ_VEC_0(4),
    DIR_LIGHT_OBJ_VEC_1(4),
    DIR_LIGHT_OBJ_VEC_2(4),
    DIR_LIGHT_DIFFUSE_0(4),
    DIR_LIGHT_DIFFUSE_1(4),
    DIR_LIGHT_DIFFUSE_2(4),
    DIR_LIGHT_SPECULAR_0(4),
    SPH_LIGHT_ALL(48),
    SPH_LIGHT_FILL(48),
    LIGHT_SCALE(4),
    FOG_VALS(4),
    DISTANCE_FADE_VALS(4),
    TIME(4),
    WIND_BEND_VECTOR(4),
    WIND_GRASS_PARAMS(4),
    FOW_TEX_U(4),
    FOW_TEX_V(4),
    CLOUD_TEX_U(4),
    CLOUD_TEX_V(4),
    SHADOW_EXTRUSION_DISTANCE(4),
    /** 24 bone matrices, float4x3. */
    SKINMATRIXARRAY(24 * 12),
    /** The team colour; the engine finds this parameter by its name {@code Colorization}, not by a semantic. */
    COLORIZATION(4);

    private static final Map<String, FxEngineParameter> BY_SEMANTIC = new HashMap<>();

    static {
        for (FxEngineParameter parameter : values()) {
            if (parameter != COLORIZATION) {
                BY_SEMANTIC.put(parameter.name(), parameter);
            }
        }
    }

    private final int size;

    FxEngineParameter(int size) {
        this.size = size;
    }

    /** Number of floats of the value. */
    public int size() {
        return size;
    }

    /**
     * Returns the engine value with this semantic (case-insensitive), or {@code null}.
     */
    public static FxEngineParameter ofSemantic(String semantic) {
        return BY_SEMANTIC.get(semantic.toUpperCase(Locale.ROOT));
    }

    /**
     * Returns the engine value that supplies an effect parameter, or {@code null} if the material supplies it.
     */
    public static FxEngineParameter of(FxEffect.Parameter parameter) {
        if (parameter.semantic.isEmpty()) {
            return parameter.name.equals("Colorization") ? COLORIZATION : null;
        }
        return ofSemantic(parameter.semantic);
    }
}
