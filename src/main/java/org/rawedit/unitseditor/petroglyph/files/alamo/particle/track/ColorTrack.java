package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

import java.util.Collections;
import java.util.List;

/**
 * Track for color channels (red, green, blue, alpha). Values are stored as unsigned bytes (0-255).
 */
public class ColorTrack extends Track<Integer> {

    public ColorTrack() {
        super();
    }

    public ColorTrack(int firstKey, int lastKey, InterpolationType interpolation) {
        super(firstKey, lastKey, interpolation);
    }

    @Override
    public Integer evaluate(float normalizedTime) {
        if (normalizedTime <= 0.0f) return getFirstKey();
        if (normalizedTime >= 1.0f) return getLastKey();

        List<Keyframe<Integer>> keyframes = getKeyframes();
        if (keyframes.isEmpty()) {
            return switch (getInterpolation()) {
                case LINEAR -> lerp(getFirstKey(), getLastKey(), normalizedTime);
                case SMOOTH -> hermite(getFirstKey(), getLastKey(), normalizedTime);
                case STEP -> getFirstKey();
            };
        }

        Collections.sort(keyframes);

        Keyframe<Integer> prev = null;
        Keyframe<Integer> next = null;

        for (Keyframe<Integer> keyframe : keyframes) {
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
    protected Integer lerp(Integer a, Integer b, float t) {
        int aVal = a;
        int bVal = b;
        int result = (int) (aVal + (bVal - aVal) * t);
        return Math.clamp(result, 0, 255);
    }

    @Override
    protected Integer hermite(Integer a, Integer b, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        float h1 = 2 * t3 - 3 * t2 + 1;
        float h2 = -2 * t3 + 3 * t2;

        int aVal = a;
        int bVal = b;
        int result = (int) (h1 * aVal + h2 * bVal);
        return Math.clamp(result, 0, 255);
    }
}
