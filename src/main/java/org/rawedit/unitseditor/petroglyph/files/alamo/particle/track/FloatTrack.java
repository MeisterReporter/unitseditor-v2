package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;


/**
 * Track for floating-point properties (scale, texture index, rotation speed).
 */
public class FloatTrack extends Track<Float> {

    public FloatTrack() {
        super(0.0f, 0.0f, InterpolationType.LINEAR);
    }

    public FloatTrack(float firstKey, float lastKey, InterpolationType interpolation) {
        super(firstKey, lastKey, interpolation);
    }

    @Override
    protected Float lerp(Float a, Float b, float t) {
        return a + (b - a) * t;
    }

    @Override
    protected Float hermite(Float a, Float b, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        float h1 = 2 * t3 - 3 * t2 + 1;
        float h2 = -2 * t3 + 3 * t2;
        return h1 * a + h2 * b;
    }
}
