package org.rawedit.unitseditor.petroglyph.files.bink;

/**
 * Reads the bit stream of Bink 1 packets: little-endian and least significant bit first.
 * <p>
 * Reading past the end yields zero bits and marks the reader as overrun; the decoders check {@link #isOverrun()} at row
 * and plane boundaries.
 */
final class BinkBitReader {

    private final byte[] data;
    /** First byte of the packet inside {@link #data}. */
    private final int start;
    private final int size;
    private long position = 0;

    BinkBitReader(byte[] data, int start, int size) {
        this.data = data;
        this.start = start;
        this.size = size;
    }

    /**
     * The next {@code count} (0-32) bits without consuming them.
     */
    int peek(int count) {
        int index = (int) (position >>> 3);
        int shift = (int) (position & 7);
        long word = 0;
        int available = Math.min(5, size - index);
        for (int i = 0; i < available; i++) {
            word |= (data[start + index + i] & 0xFFL) << (i * 8);
        }
        return (int) ((word >>> shift) & ((1L << count) - 1));
    }

    int read(int count) {
        int value = peek(count);
        position += count;
        return value;
    }

    boolean readBit() {
        int index = (int) (position >>> 3);
        boolean value = index < size && ((data[start + index] >> (int) (position & 7)) & 1) != 0;
        position++;
        return value;
    }

    /**
     * Reads the sign bit of a non-zero magnitude (set = negative); zero has no sign bit.
     */
    int applySign(int magnitude) {
        if (magnitude == 0) {
            return 0;
        }
        return readBit() ? -magnitude : magnitude;
    }

    void skip(int count) {
        position += count;
    }

    /**
     * Planes and audio blocks start on 32-bit boundaries.
     */
    void alignTo32Bits() {
        position = (position + 31) & ~31L;
    }

    boolean isAtEnd() {
        return position >= size * 8L;
    }

    boolean isOverrun() {
        return position > size * 8L;
    }
}
