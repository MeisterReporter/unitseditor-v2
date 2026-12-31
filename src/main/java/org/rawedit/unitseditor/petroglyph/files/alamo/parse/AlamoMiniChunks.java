package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The mini-chunks inside a data chunk: an 8-bit id, an 8-bit size and the payload, one after the other.
 */
public final class AlamoMiniChunks {

    /**
     * A single mini-chunk. Its payload is at most 255 bytes long.
     */
    public static final class Mini {

        private final int id;
        private byte[] data;

        public Mini(int id, byte[] data) {
            if (data.length > 0xFF) throw new IllegalArgumentException("A mini-chunk holds at most 255 bytes");
            this.id = id;
            this.data = data;
        }

        public int getId() {
            return id;
        }

        public byte[] getData() {
            return data;
        }

        public void setData(byte[] data) {
            if (data.length > 0xFF) throw new IllegalArgumentException("A mini-chunk holds at most 255 bytes");
            this.data = data;
        }

        /**
         * Reads an integer, 0 if the payload is too short.
         */
        public int getInt(int offset) {
            if (offset + 4 > data.length) return 0;
            return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(offset);
        }

        public float getFloat(int offset) {
            return Float.intBitsToFloat(getInt(offset));
        }

        public int getByte() {
            return data.length == 0 ? 0 : data[0] & 0xFF;
        }

        public String getString() {
            return AlamoChunk.decodeString(data);
        }

        public float[] getFloats() {
            float[] values = new float[data.length / 4];
            for (int i = 0; i < values.length; i++) {
                values[i] = getFloat(i * 4);
            }
            return values;
        }
    }

    private final List<Mini> minis = new ArrayList<>();
    private byte[] trailing = new byte[0];

    public static AlamoMiniChunks parse(byte[] bytes) {
        AlamoMiniChunks result = new AlamoMiniChunks();
        int offset = 0;
        while (bytes.length - offset >= 2) {
            int size = bytes[offset + 1] & 0xFF;
            if (bytes.length - offset - 2 < size) break;
            result.minis.add(new Mini(bytes[offset] & 0xFF,
                    Arrays.copyOfRange(bytes, offset + 2, offset + 2 + size)));
            offset += 2 + size;
        }
        result.trailing = Arrays.copyOfRange(bytes, offset, bytes.length);
        return result;
    }

    public byte[] toBytes() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Mini mini : minis) {
            out.write(mini.id);
            out.write(mini.data.length);
            out.writeBytes(mini.data);
        }
        out.writeBytes(trailing);
        return out.toByteArray();
    }

    public List<Mini> getMinis() {
        return minis;
    }

    /**
     * The mini-chunk with the given id, or null. The last one counts if there are several, because the game reads them
     * one after the other.
     */
    public Mini get(int id) {
        for (int i = minis.size() - 1; i >= 0; i--) {
            if (minis.get(i).id == id) return minis.get(i);
        }
        return null;
    }

    /**
     * Replaces the payload of a mini-chunk. A missing one is added in front of the first one with a higher id.
     */
    public void put(int id, byte[] data) {
        Mini mini = get(id);
        if (mini != null) {
            mini.setData(data);
            return;
        }
        int index = 0;
        while (index < minis.size() && minis.get(index).id < id) index++;
        minis.add(index, new Mini(id, data));
    }

    public static byte[] bytesOf(int value) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
    }

    public static byte[] bytesOf(float... values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float value : values) buffer.putFloat(value);
        return buffer.array();
    }

    public static byte[] bytesOf(boolean value) {
        return new byte[]{(byte) (value ? 1 : 0)};
    }

    /**
     * NUL-terminated string.
     */
    public static byte[] bytesOf(String text) {
        return AlamoChunk.encodeString(text);
    }
}
