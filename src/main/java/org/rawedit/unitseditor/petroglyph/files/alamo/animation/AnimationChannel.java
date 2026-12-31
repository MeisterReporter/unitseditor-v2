package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import java.util.Arrays;

/**
 * The values of one kind (translation, rotation or scale) a bone has over time: one per frame, or a single one if the
 * value never changes.
 */
public final class AnimationChannel {

    private final int components;
    private final int frameCount;
    private float[] values;
    private boolean animated;

    /**
     * @param components numbers per value: 3, or 4 for a rotation (x, y, z, w)
     * @param frameCount frames of the animation
     * @param values     the values of all frames one after the other, or a single one
     * @param animated   whether there is a value per frame
     */
    public AnimationChannel(int components, int frameCount, float[] values, boolean animated) {
        this.components = components;
        this.frameCount = frameCount;
        this.values = values;
        this.animated = animated;
    }

    public int getComponents() {
        return components;
    }

    public boolean isAnimated() {
        return animated;
    }

    /**
     * Gives every frame a value of its own, or keeps only the value of the first frame.
     */
    public void setAnimated(boolean animated) {
        if (this.animated == animated) return;
        float[] first = Arrays.copyOf(values, components);
        if (animated) {
            values = new float[frameCount * components];
            for (int i = 0; i < frameCount; i++) {
                System.arraycopy(first, 0, values, i * components, components);
            }
        } else {
            values = first;
        }
        this.animated = animated;
    }

    /**
     * A copy of the value in the given frame.
     */
    public float[] get(int frame) {
        int start = offsetOf(frame);
        return Arrays.copyOfRange(values, start, start + components);
    }

    float get(int frame, int component) {
        return values[offsetOf(frame) + component];
    }

    /**
     * Changes the value of a frame, or the only value if the channel is not animated.
     */
    public void set(int frame, float... value) {
        if (value.length != components) throw new IllegalArgumentException("Expected " + components + " numbers");
        System.arraycopy(value, 0, values, offsetOf(frame), components);
    }

    private int offsetOf(int frame) {
        return animated ? Math.clamp(frame, 0, frameCount - 1) * components : 0;
    }

    public AnimationChannel copy() {
        return new AnimationChannel(components, frameCount, values.clone(), animated);
    }

    /**
     * Takes over the values of another channel of the same animation.
     */
    public void restore(AnimationChannel other) {
        this.values = other.values.clone();
        this.animated = other.animated;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof AnimationChannel channel && channel.animated == animated
                && Arrays.equals(channel.values, values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }
}
