package org.rawedit.unitseditor.petroglyph.files.meg;

import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Reads and writes MEG v1 archives, the format in which Empire at War and its mods bundle their files.
 * <p>
 * All values are little-endian and nothing is compressed:
 * <pre>
 * uint32 filenameCount, uint32 fileCount
 * filenameCount * { uint16 length, char name[length] }
 * fileCount     * { uint32 crc32, uint32 sortedIndex, uint32 size, uint32 offset, uint32 filenameIndex }
 * file data
 * </pre>
 * The file table is sorted by the CRC-32 of the names, because the game finds an entry by a binary search for its hash.
 * Only the tables are kept in memory, the data is read on demand.
 */
public final class MegArchive {

    private static final Charset NAMES = StandardCharsets.ISO_8859_1;
    private static final int RECORD_SIZE = 20;
    private static final int MAX_NAME = 0xFFFF;

    private final Path file;
    private final long modified;
    private final List<MegEntry> entries;
    private final Map<String, MegEntry> byKey = new LinkedHashMap<>();

    private MegArchive(Path file, long modified, List<MegEntry> entries) {
        this.modified = modified;
        this.file = file;
        this.entries = Collections.unmodifiableList(entries);
        for (MegEntry entry : entries) {
            // The first record of a name wins, as in the game's search
            byKey.putIfAbsent(key(entry.name()), entry);
        }
    }

    // ----------
    // Reading --
    // ----------

    /**
     * Opens an archive and checks its tables. A damaged archive is rejected as a whole.
     *
     * @throws IOException if the file cannot be read or is no MEG v1 archive
     */
    public static MegArchive open(File file) throws IOException {
        Path path = file.toPath();
        long modified = file.lastModified();
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            long length = channel.size();
            if (length < 8) throw new IOException(file.getName() + ": too small for a MEG archive");
            ByteBuffer header = read(channel, 0, 8);
            int nameCount = header.getInt();
            int fileCount = header.getInt();
            if (nameCount == 0xFFFFFFFF || nameCount == 0x8FFFFFFF) {
                throw new IOException(file.getName() + ": MEG version 2 or 3 is not used by Empire at War");
            }
            if (nameCount < 0 || nameCount != fileCount || (long) nameCount * (RECORD_SIZE + 2) > length - 8) {
                throw new IOException(file.getName() + ": malformed MEG header");
            }

            // The name table has no size field: read ahead generously, and again if that was not enough
            long tableSize = Math.min(length - 8, (long) nameCount * (RECORD_SIZE + 80) + 4096);
            while (true) {
                ByteBuffer tables = read(channel, 8, (int) tableSize);
                try {
                    return new MegArchive(path, modified, parseTables(tables, nameCount, length, file.getName()));
                } catch (java.nio.BufferUnderflowException e) {
                    if (tableSize == length - 8) throw new IOException(file.getName() + ": truncated MEG tables");
                    tableSize = Math.min(length - 8, tableSize * 4);
                }
            }
        }
    }

    private static List<MegEntry> parseTables(ByteBuffer in, int count, long length, String source) throws IOException {
        String[] names = new String[count];
        for (int i = 0; i < count; i++) {
            byte[] name = new byte[in.getShort() & 0xFFFF];
            in.get(name);
            names[i] = new String(name, NAMES);
        }
        List<MegEntry> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            in.getInt(); // CRC, only needed by the game's search
            in.getInt(); // Index in this table
            long size = in.getInt() & 0xFFFFFFFFL;
            long offset = in.getInt() & 0xFFFFFFFFL;
            int name = in.getInt();
            if (name < 0 || name >= count) throw new IOException(source + ": entry " + i + " has no name");
            if (offset + size > length || size > Integer.MAX_VALUE) {
                throw new IOException(source + ": data of " + names[name] + " lies outside of the archive");
            }
            result.add(new MegEntry(names[name], offset, (int) size));
        }
        return result;
    }

    private static ByteBuffer read(FileChannel channel, long position, int size) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        while (buffer.hasRemaining()) {
            int n = channel.read(buffer, position + buffer.position());
            if (n < 0) throw new EOFException("Unexpected end of file");
        }
        return buffer.flip();
    }

    /**
     * Reads the data of an entry of this archive.
     */
    public byte[] read(MegEntry entry) throws IOException {
        // The positions of the entries are only valid for the file that was opened
        if (file.toFile().lastModified() != modified) {
            throw new IOException(file.getFileName() + " was changed by another program, open it again");
        }
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            return read(channel, entry.offset(), entry.size()).array();
        }
    }

    /**
     * Finds an entry by its name, in any case and with any separator.
     *
     * @return the entry or {@code null}
     */
    public MegEntry find(String name) {
        return byKey.get(key(name));
    }

    public List<MegEntry> entries() {
        return entries;
    }

    public File file() {
        return file.toFile();
    }

    private static String key(String name) {
        return name.replace('\\', '/').toLowerCase(Locale.ROOT);
    }

    // ----------
    // Writing --
    // ----------

    /**
     * Where the bytes of a new archive's entry come from.
     */
    public interface Source {

        long size() throws IOException;

        void writeTo(OutputStream out) throws IOException;

        static Source of(byte[] bytes) {
            return new Source() {
                @Override
                public long size() {
                    return bytes.length;
                }

                @Override
                public void writeTo(OutputStream out) throws IOException {
                    out.write(bytes);
                }
            };
        }

        static Source of(File file) {
            return new Source() {
                @Override
                public long size() throws IOException {
                    return Files.size(file.toPath());
                }

                @Override
                public void writeTo(OutputStream out) throws IOException {
                    Files.copy(file.toPath(), out);
                }
            };
        }

        static Source of(MegArchive archive, MegEntry entry) {
            return new Source() {
                @Override
                public long size() {
                    return entry.size();
                }

                @Override
                public void writeTo(OutputStream out) throws IOException {
                    out.write(archive.read(entry));
                }
            };
        }
    }

    /**
     * The entries of this archive as sources, the starting point for a changed copy.
     */
    public Map<String, Source> sources() {
        Map<String, Source> result = new LinkedHashMap<>();
        for (MegEntry entry : byKey.values()) result.put(entry.name(), Source.of(this, entry));
        return result;
    }

    /**
     * Writes an archive. The target is only replaced after everything was written, so {@code content} may read from the
     * very archive that is replaced, and a failure leaves the old file intact.
     *
     * @param target  the archive to write
     * @param content the entry names, stored in upper case with backslashes as the game does, and their data
     */
    public static void write(File target, Map<String, Source> content) throws IOException {
        record Item(byte[] name, long crc, Source source, long size) {
        }
        List<Item> items = new ArrayList<>(content.size());
        long namesSize = 0;
        for (Map.Entry<String, Source> e : content.entrySet()) {
            byte[] name = e.getKey().replace('/', '\\').toUpperCase(Locale.ROOT).getBytes(NAMES);
            if (name.length == 0 || name.length > MAX_NAME) throw new IOException("Invalid name: " + e.getKey());
            CRC32 crc = new CRC32();
            crc.update(name);
            items.add(new Item(name, crc.getValue(), e.getValue(), e.getValue().size()));
            namesSize += 2 + name.length;
        }
        items.sort(Comparator.comparingLong(Item::crc));

        long offset = 8 + namesSize + (long) RECORD_SIZE * items.size();
        long total = offset + items.stream().mapToLong(Item::size).sum();
        if (total > 0xFFFFFFFFL) throw new IOException("A MEG archive cannot be larger than 4 GB");

        Path folder = target.getAbsoluteFile().getParentFile().toPath();
        Path temporary = Files.createTempFile(folder, target.getName(), ".tmp");
        try {
            try (OutputStream file = Files.newOutputStream(temporary);
                 DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(file, 1 << 16))) {
                int32(out, items.size());
                int32(out, items.size());
                for (Item item : items) {
                    out.writeShort(Short.reverseBytes((short) item.name.length));
                    out.write(item.name);
                }
                for (int i = 0; i < items.size(); i++) {
                    Item item = items.get(i);
                    int32(out, item.crc);
                    int32(out, i);
                    int32(out, item.size);
                    int32(out, offset);
                    int32(out, i);
                    offset += item.size;
                }
                for (Item item : items) {
                    int before = out.size();
                    item.source.writeTo(out);
                    // DataOutputStream counts in an int, so compare the difference in the same arithmetic
                    if (out.size() != Integer.MAX_VALUE && out.size() - before != (int) item.size) {
                        throw new IOException(new String(item.name, NAMES) + " changed while the archive was written");
                    }
                }
            }
            Files.move(temporary, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void int32(DataOutputStream out, long value) throws IOException {
        out.writeInt(Integer.reverseBytes((int) value));
    }
}
