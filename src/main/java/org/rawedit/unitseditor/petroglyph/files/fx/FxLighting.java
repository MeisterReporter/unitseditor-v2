package org.rawedit.unitseditor.petroglyph.files.fx;

/**
 * The light of a scene as the engine gives it to effects: a sun, two fill lights and an ambient colour. The effects
 * read the sun directly and the rest as irradiance matrices (spherical harmonics after Ramamoorthi and Hanrahan, "An
 * Efficient Representation for Irradiance Environment Maps").
 * <p>
 * The effects double the result, so the maps of the game use intensities between 0.05 and 0.75. Directions point from
 * the scene to the light, in game space (Z up).
 */
public final class FxLighting {

    private static final float C1 = 0.429043f;
    private static final float C2 = 0.511664f;
    private static final float C3 = 0.743125f;
    private static final float C4 = 0.886227f;
    private static final float C5 = 0.247708f;

    private final float[][] directions = {{0.55f, -0.45f, 0.7f}, {-0.7f, 0.4f, 0.25f}, {0.1f, 0.8f, -0.55f}};
    private final float[][] colors = {{0.5f, 0.49f, 0.46f}, {0.1f, 0.12f, 0.16f}, {0.07f, 0.07f, 0.09f}};
    private float[] specular = {0.6f, 0.6f, 0.6f};
    private float[] ambient = {0.1f, 0.1f, 0.11f};

    /**
     * Sets a light.
     *
     * @param index     0 for the sun, 1 and 2 for the fill lights
     * @param direction vector towards the light, any length but 0
     * @param color     colour times intensity
     */
    public void setLight(int index, float[] direction, float[] color) {
        directions[index] = direction.clone();
        colors[index] = color.clone();
    }

    /** Sets the colour of the sun's highlights. */
    public void setSpecular(float r, float g, float b) {
        specular = new float[]{r, g, b};
    }

    public void setAmbient(float r, float g, float b) {
        ambient = new float[]{r, g, b};
    }

    /** Returns the normalized vector towards a light. */
    public float[] getDirection(int index) {
        return normalize(directions[index]);
    }

    public float[] getColor(int index) {
        return colors[index].clone();
    }

    /**
     * Gives the lights to the effects.
     */
    public void apply(FxEngineValues engine) {
        FxEngineParameter[] vectors = {FxEngineParameter.DIR_LIGHT_VEC_0, FxEngineParameter.DIR_LIGHT_VEC_1,
                FxEngineParameter.DIR_LIGHT_VEC_2};
        FxEngineParameter[] diffuse = {FxEngineParameter.DIR_LIGHT_DIFFUSE_0, FxEngineParameter.DIR_LIGHT_DIFFUSE_1,
                FxEngineParameter.DIR_LIGHT_DIFFUSE_2};
        for (int i = 0; i < 3; i++) {
            float[] d = normalize(directions[i]);
            engine.set(vectors[i], d[0], d[1], d[2], 1f);
            engine.set(diffuse[i], colors[i][0], colors[i][1], colors[i][2], 1f);
        }
        engine.set(FxEngineParameter.DIR_LIGHT_SPECULAR_0, specular[0], specular[1], specular[2], 0f);
        engine.set(FxEngineParameter.GLOBAL_AMBIENT, ambient[0], ambient[1], ambient[2], 1f);
        engine.set(FxEngineParameter.SPH_LIGHT_ALL, irradiance(0));
        engine.set(FxEngineParameter.SPH_LIGHT_FILL, irradiance(1));
    }

    /**
     * Computes the irradiance matrices of red, green and blue from the ambient colour and the lights from
     * {@code firstLight} on.
     */
    float[] irradiance(int firstLight) {
        float[] matrices = new float[48];
        for (int channel = 0; channel < 3; channel++) {
            // A directional light is a delta, so each coefficient is the basis function at its direction
            float[] l = new float[9];
            for (int light = firstLight; light < 3; light++) {
                float[] basis = basis(normalize(directions[light]));
                for (int i = 0; i < 9; i++) {
                    l[i] += colors[light][channel] * basis[i];
                }
            }
            l[0] += ambient[channel] / C4;
            float[] m = {
                    C1 * l[8], C1 * l[4], C1 * l[7], C2 * l[3],
                    C1 * l[4], -C1 * l[8], C1 * l[5], C2 * l[1],
                    C1 * l[7], C1 * l[5], C3 * l[6], C2 * l[2],
                    C2 * l[3], C2 * l[1], C2 * l[2], C4 * l[0] - C5 * l[6]
            };
            System.arraycopy(m, 0, matrices, channel * 16, 16);
        }
        return matrices;
    }

    private static float[] basis(float[] d) {
        return new float[]{
                0.282095f,
                0.488603f * d[1],
                0.488603f * d[2],
                0.488603f * d[0],
                1.092548f * d[0] * d[1],
                1.092548f * d[1] * d[2],
                0.315392f * (3f * d[2] * d[2] - 1f),
                1.092548f * d[0] * d[2],
                0.546274f * (d[0] * d[0] - d[1] * d[1])
        };
    }

    private static float[] normalize(float[] v) {
        float length = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return length == 0f ? new float[]{0f, 0f, 1f} : new float[]{v[0] / length, v[1] / length, v[2] / length};
    }
}
