package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for animation tracks that define how a property changes over a particle's lifetime. Chunk ID: 0x00000000
 * (Track Properties)
 *
 * @param <T> The value type (Byte for colors, Float for others)
 */
public abstract class Track<T extends Number> {

    private T firstKey;
    private T lastKey;
    private InterpolationType interpolation;
    private List<Keyframe<T>> keyframes;

    public Track() {
        this.interpolation = InterpolationType.LINEAR;
        this.keyframes = new ArrayList<>();
    }

    public Track(T firstKey, T lastKey, InterpolationType interpolation) {
        this.firstKey = firstKey;
        this.lastKey = lastKey;
        this.interpolation = interpolation;
        this.keyframes = new ArrayList<>();
    }

    public T getFirstKey() {
        return firstKey;
    }

    public void setFirstKey(T firstKey) {
        this.firstKey = firstKey;
    }

    public T getLastKey() {
        return lastKey;
    }

    public void setLastKey(T lastKey) {
        this.lastKey = lastKey;
    }

    public InterpolationType getInterpolation() {
        return interpolation;
    }

    public void setInterpolation(InterpolationType interpolation) {
        this.interpolation = interpolation;
    }

    public List<Keyframe<T>> getKeyframes() {
        return keyframes;
    }

    public void addKeyframe(Keyframe<T> keyframe) {
        this.keyframes.add(keyframe);
    }

    public void removeKeyframe(Keyframe<T> keyframe) {
        this.keyframes.remove(keyframe);
    }

    /**
     * Evaluates the track at a given normalized time (0 to 1). Uses the configured interpolation method. The keyframes
     * must be sorted by time.
     */
    public T evaluate(float normalizedTime) {
        if (normalizedTime <= 0.0f) return firstKey;
        if (normalizedTime >= 1.0f) return lastKey;

        // Find the segment around the time, the first and the last key are the outer borders
        float prevTime = 0.0f;
        T prevValue = firstKey;
        float nextTime = 1.0f;
        T nextValue = lastKey;
        for (Keyframe<T> keyframe : keyframes) {
            if (keyframe.getTime() > normalizedTime) {
                nextTime = keyframe.getTime();
                nextValue = keyframe.getValue();
                break;
            }
            prevTime = keyframe.getTime();
            prevValue = keyframe.getValue();
        }

        float length = nextTime - prevTime;
        float t = length <= 0.0f ? 0.0f : (normalizedTime - prevTime) / length;
        return switch (interpolation) {
            case LINEAR -> lerp(prevValue, nextValue, t);
            case SMOOTH -> hermite(prevValue, nextValue, t);
            case STEP -> prevValue;
        };
    }

    /**
     * Sorts the keyframes by time. Keyframes at the same time keep their order.
     */
    public void sortKeyframes() {
        Collections.sort(keyframes);
    }

    /**
     * Performs linear interpolation between two values.
     */
    protected abstract T lerp(T a, T b, float t);

    /**
     * Performs hermite interpolation between two values.
     */
    protected abstract T hermite(T a, T b, float t);

    @Override
    public String toString() {
        return "Track{" +
                "firstKey=" + firstKey +
                ", lastKey=" + lastKey +
                ", interpolation=" + interpolation +
                ", keyframes=" + keyframes +
                '}';
    }
}
