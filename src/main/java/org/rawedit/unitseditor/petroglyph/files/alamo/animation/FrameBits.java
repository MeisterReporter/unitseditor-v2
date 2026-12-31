package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import java.util.Arrays;

/**
 * A yes or no per frame. Frame F is bit F % 8 of byte F / 8.
 */
public final class FrameBits {

    private final boolean fallback;
    private byte[] bits;

    /**
     * @param bits     the bits, or null if the file has none
     * @param fallback the answer for all frames if there are no bits
     */
    public FrameBits(byte[] bits, boolean fallback) {
        this.bits = bits;
        this.fallback = fallback;
    }

    /**
     * Whether the file says something about the frames.
     */
    public boolean isPresent() {
        return bits != null;
    }

    public boolean get(int frame) {
        if (bits == null || frame < 0) return fallback;
        return frame / 8 < bits.length && (bits[frame / 8] >> (frame % 8) & 1) != 0;
    }

    /**
     * Changes a frame. The bits are created if there were none.
     */
    public void set(int frame, boolean value, int frameCount) {
        byte[] changed = Arrays.copyOf(bits != null ? bits : new byte[0], Math.max((frameCount + 7) / 8,
                bits != null ? bits.length : 0));
        if (bits == null && fallback) {
            for (int i = 0; i < frameCount; i++) changed[i / 8] |= (byte) (1 << i % 8);
        }
        int mask = 1 << frame % 8;
        changed[frame / 8] = (byte) (value ? changed[frame / 8] | mask : changed[frame / 8] & ~mask);
        bits = changed;
    }

    /**
     * Removes the bits, so that the fallback applies to all frames.
     */
    public void clear() {
        bits = null;
    }

    byte[] getBits() {
        return bits;
    }

    public FrameBits copy() {
        // The array is never modified, only replaced
        return new FrameBits(bits, fallback);
    }

    public void restore(FrameBits other) {
        this.bits = other.bits;
    }
}
