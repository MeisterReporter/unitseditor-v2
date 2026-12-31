package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A chunk of an Alamo file (ALO, ALA): a 32-bit id, a 32-bit size and the payload. Bit 31 of the size marks a container,
 * whose payload consists of further chunks.
 * <p>
 * A chunk keeps everything it was read from, so writing an unchanged chunk gives exactly the bytes it came from. Chunks
 * nobody knows the meaning of survive for the same reason.
 */
public final class AlamoChunk {

    /**
     * Charset of all strings inside the files. It maps every byte to one character, so no name gets damaged.
     */
    public static final Charset CHARSET = StandardCharsets.ISO_8859_1;

    static final int CONTAINER_BIT = 0x80000000;
    static final int HEADER_SIZE = 8;

    private final int id;
    private final boolean container;

    /**
     * Payload of a data chunk, or the bytes behind the last child of a container (usually empty).
     */
    private byte[] data;
    private final List<AlamoChunk> children;

    private AlamoChunk(int id, boolean container, byte[] data) {
        this.id = id;
        this.container = container;
        this.data = data;
        this.children = new ArrayList<>();
    }

    public static AlamoChunk ofData(int id, byte[] data) {
        return new AlamoChunk(id, false, data);
    }

    public static AlamoChunk ofString(int id, String text) {
        return new AlamoChunk(id, false, encodeString(text));
    }

    public static AlamoChunk ofContainer(int id, AlamoChunk... children) {
        AlamoChunk chunk = new AlamoChunk(id, true, new byte[0]);
        chunk.children.addAll(Arrays.asList(children));
        return chunk;
    }

    // ----------
    // Reading --
    // ----------

    /**
     * Reads the chunks of a range.
     *
     * @param target receives the chunks
     *
     * @return the offset behind the last complete chunk. Anything from there on is not a chunk.
     */
    static int parse(byte[] bytes, int start, int end, List<AlamoChunk> target) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int offset = start;
        while (end - offset >= HEADER_SIZE) {
            int id = buffer.getInt(offset);
            int rawSize = buffer.getInt(offset + 4);
            int size = rawSize & ~CONTAINER_BIT;
            if (end - offset - HEADER_SIZE < size) break;

            int payload = offset + HEADER_SIZE;
            AlamoChunk chunk = new AlamoChunk(id, (rawSize & CONTAINER_BIT) != 0, null);
            if (chunk.container) {
                int rest = parse(bytes, payload, payload + size, chunk.children);
                chunk.data = Arrays.copyOfRange(bytes, rest, payload + size);
            } else {
                chunk.data = Arrays.copyOfRange(bytes, payload, payload + size);
            }
            target.add(chunk);
            offset = payload + size;
        }
        return offset;
    }

    // ----------
    // Writing --
    // ----------

    /**
     * Size of the payload in bytes, without the header.
     */
    public int getSize() {
        int size = data.length;
        for (AlamoChunk child : children) {
            size += HEADER_SIZE + child.getSize();
        }
        return size;
    }

    void write(ByteBuffer out) {
        out.putInt(id);
        out.putInt(getSize() | (container ? CONTAINER_BIT : 0));
        for (AlamoChunk child : children) {
            child.write(out);
        }
        out.put(data);
    }

    /**
     * Copies the chunk and its children. The payloads are shared, because they are only ever replaced as a whole.
     */
    public AlamoChunk copy() {
        return copy(new IdentityHashMap<>());
    }

    /**
     * Copies the chunk and its children.
     *
     * @param copies receives the copy of every chunk, so that the counterpart of a known one can be found
     */
    AlamoChunk copy(Map<AlamoChunk, AlamoChunk> copies) {
        AlamoChunk copy = new AlamoChunk(id, container, data);
        for (AlamoChunk child : children) {
            copy.children.add(child.copy(copies));
        }
        copies.put(this, copy);
        return copy;
    }

    // ------------------
    // Getter & Setter --
    // ------------------

    public int getId() {
        return id;
    }

    public boolean isContainer() {
        return container;
    }

    public List<AlamoChunk> getChildren() {
        return children;
    }

    /**
     * The first child with the given id, or null.
     */
    public AlamoChunk getChild(int id) {
        for (AlamoChunk child : children) {
            if (child.id == id) return child;
        }
        return null;
    }

    public List<AlamoChunk> getChildren(int id) {
        return children.stream().filter(child -> child.id == id).toList();
    }

    /**
     * The payload of a data chunk. The array must not be modified, use {@link #setData(byte[])}.
     */
    public byte[] getData() {
        return data;
    }

    public void setData(byte[] data) {
        this.data = data;
    }

    /**
     * A little-endian view of the payload.
     */
    public ByteBuffer buffer() {
        return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    }

    /**
     * Reads an integer of the payload, 0 if the payload is too short.
     */
    public int getInt(int offset) {
        return offset + 4 <= data.length ? buffer().getInt(offset) : 0;
    }

    public float getFloat(int offset) {
        return Float.intBitsToFloat(getInt(offset));
    }

    /**
     * Overwrites an integer of the payload. The payload grows if it is too short.
     */
    public void setInt(int offset, int value) {
        byte[] copy = Arrays.copyOf(data, Math.max(data.length, offset + 4));
        ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN).putInt(offset, value);
        data = copy;
    }

    public void setFloat(int offset, float value) {
        setInt(offset, Float.floatToRawIntBits(value));
    }

    public String getString() {
        return decodeString(data);
    }

    /**
     * Changes the text of a string chunk. Nothing happens if the text stays the same, so a chunk that is longer than
     * its text keeps its bytes.
     */
    public void setString(String text) {
        if (!getString().equals(text)) data = encodeString(text);
    }

    /**
     * Decodes a NUL-terminated string.
     */
    public static String decodeString(byte[] data) {
        int length = 0;
        while (length < data.length && data[length] != 0) length++;
        return new String(data, 0, length, CHARSET);
    }

    public static byte[] encodeString(String text) {
        byte[] bytes = (text == null ? "" : text).getBytes(CHARSET);
        return Arrays.copyOf(bytes, bytes.length + 1);
    }

    @Override
    public String toString() {
        return "Chunk[0x%X, %d bytes, %d children]".formatted(id, getSize(), children.size());
    }
}
