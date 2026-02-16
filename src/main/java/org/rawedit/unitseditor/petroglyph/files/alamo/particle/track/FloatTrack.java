package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

import java.util.Collections;
import java.util.List;

/**
 * Track for floating-point properties (scale, texture index, rotation speed).
 */
public class FloatTrack extends Track<Float> {

    public FloatTrack() {
        super();
    }

    public FloatTrack(float firstKey, float lastKey, InterpolationType interpolation) {
        super(firstKey, lastKey, interpolation);
    }

    @Override
    public Float evaluate(float normalizedTime) {
        if (normalizedTime <= 0.0f) return getFirstKey();
        if (normalizedTime >= 1.0f) return getLastKey();

        List<Keyframe<Float>> keyframes = getKeyframes();
        if (keyframes.isEmpty()) {
            return switch (getInterpolation()) {
                case LINEAR -> lerp(getFirstKey(), getLastKey(), normalizedTime);
                case SMOOTH -> hermite(getFirstKey(), getLastKey(), normalizedTime);
                case STEP -> getFirstKey();
            };
        }

        Collections.sort(keyframes);

        Keyframe<Float> prev = null;
        Keyframe<Float> next = null;

        for (Keyframe<Float> keyframe : keyframes) {
            if (keyframe.getTime() <= normalizedTime) {
                prev = keyframe;
            }
            if (keyframe.getTime() >= normalizedTime) {
                next = keyframe;
                break;
            }
        }

        if (prev == null) return lerp(getFirstKey(), next.getValue(),
                normalizedTime / next.getTime());
        if (next == null) return lerp(prev.getValue(), getLastKey(),
                (normalizedTime - prev.getTime()) / (1.0f - prev.getTime()));

        float segmentT = (normalizedTime - prev.getTime()) / (next.getTime() - prev.getTime());

        return switch (getInterpolation()) {
            case LINEAR -> lerp(prev.getValue(), next.getValue(), segmentT);
            case SMOOTH -> hermite(prev.getValue(), next.getValue(), segmentT);
            case STEP -> segmentT >= 1.0f ? next.getValue() : prev.getValue();
        };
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
