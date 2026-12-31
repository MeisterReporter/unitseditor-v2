package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The chunk tree of a whole ALO or ALA file. {@link #toBytes()} gives back exactly the bytes that were parsed as long as
 * nothing was changed, including bytes behind the last chunk.
 */
public final class AlamoChunkFile {

    private final List<AlamoChunk> roots = new ArrayList<>();
    private byte[] trailing = new byte[0];

    public AlamoChunkFile() {
    }

    public static AlamoChunkFile parse(byte[] bytes) {
        AlamoChunkFile file = new AlamoChunkFile();
        int end = AlamoChunk.parse(bytes, 0, bytes.length, file.roots);
        file.trailing = Arrays.copyOfRange(bytes, end, bytes.length);
        return file;
    }

    public byte[] toBytes() {
        int size = trailing.length;
        for (AlamoChunk root : roots) {
            size += AlamoChunk.HEADER_SIZE + root.getSize();
        }
        ByteBuffer out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        for (AlamoChunk root : roots) {
            root.write(out);
        }
        out.put(trailing);
        return out.array();
    }

    public AlamoChunkFile copy() {
        return copy(new IdentityHashMap<>());
    }

    /**
     * Copies the whole tree.
     *
     * @param copies receives the copy of every chunk, so that the counterpart of a known one can be found
     */
    public AlamoChunkFile copy(Map<AlamoChunk, AlamoChunk> copies) {
        AlamoChunkFile copy = new AlamoChunkFile();
        for (AlamoChunk root : roots) {
            copy.roots.add(root.copy(copies));
        }
        copy.trailing = trailing;
        return copy;
    }

    public List<AlamoChunk> getRoots() {
        return roots;
    }

    public AlamoChunk getRoot(int id) {
        for (AlamoChunk root : roots) {
            if (root.getId() == id) return root;
        }
        return null;
    }

    /**
     * Bytes behind the last chunk. Some files are padded there.
     */
    public byte[] getTrailing() {
        return trailing;
    }
}
