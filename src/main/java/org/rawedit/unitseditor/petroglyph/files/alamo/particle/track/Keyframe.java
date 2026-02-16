package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

/**
 * Represents a keyframe in an animation track. Chunk ID: 0x00000001 (Track Data) Mini-chunks: 0x05 (time), 0x02
 * (value)
 *
 * @param <T> The value type
 */
public class Keyframe<T extends Number> implements Comparable<Keyframe<T>> {

    private float time;
    private T value;

    public Keyframe() {
    }

    public Keyframe(float time, T value) {
        this.time = time;
        this.value = value;
    }

    public float getTime() {
        return time;
    }

    public void setTime(float time) {
        this.time = time;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    @Override
    public int compareTo(Keyframe<T> other) {
        return Float.compare(this.time, other.time);
    }

    @Override
    public String toString() {
        return String.format("Keyframe[t=%.2f, v=%s]", time, value);
    }
}
