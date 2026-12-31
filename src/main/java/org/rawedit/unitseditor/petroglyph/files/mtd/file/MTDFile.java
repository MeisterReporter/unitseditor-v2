package org.rawedit.unitseditor.petroglyph.files.mtd.file;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The table of a texture atlas ({@code .mtd}): the name and position of every image in the texture of the same name.
 */
public class MTDFile {

    private static final Charset NAME_CHARSET = StandardCharsets.ISO_8859_1;

    private final List<MTDTableRecord> records = new ArrayList<>();
    /** Contents of the name fields with anything behind the terminating zero, kept for unchanged records. */
    private final Map<MTDTableRecord, byte[]> rawNames = new IdentityHashMap<>();

    public static MTDFile read(byte[] data) throws IOException {
        if (data.length < 4) {
            throw new IOException("Not an MTD file: too short");
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int count = in.getInt();
        if (count < 0 || 4 + (long) count * MTDTableRecord.SIZE > data.length) {
            throw new IOException("Not an MTD file: implausible number of images");
        }
        MTDFile file = new MTDFile();
        for (int i = 0; i < count; i++) {
            byte[] name = new byte[MTDTableRecord.NAME_LENGTH];
            in.get(name);
            int length = 0;
            while (length < name.length && name[length] != 0) {
                length++;
            }
            MTDTableRecord record = new MTDTableRecord(new String(name, 0, length, NAME_CHARSET),
                    in.getInt(), in.getInt(), in.getInt(), in.getInt(), in.get() & 0xFF);
            file.records.add(record);
            for (int k = length; k < name.length; k++) {
                if (name[k] != 0) {
                    file.rawNames.put(record, name);
                    break;
                }
            }
        }
        return file;
    }

    public byte[] getBytes() {
        ByteBuffer out = ByteBuffer.allocate(4 + records.size() * MTDTableRecord.SIZE).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(records.size());
        for (MTDTableRecord record : records) {
            byte[] name = rawNames.get(record);
            out.put(name != null ? name
                    : Arrays.copyOf(record.name().getBytes(NAME_CHARSET), MTDTableRecord.NAME_LENGTH));
            out.putInt(record.xPosition()).putInt(record.yPosition());
            out.putInt(record.xExtend()).putInt(record.yExtend());
            out.put((byte) record.flag());
        }
        return out.array();
    }

    /**
     * Finds an image like the game: upper and lower case and the extension do not matter, and of several images with the
     * same name the last one counts.
     */
    public @Nullable MTDTableRecord getRecord(@Nullable String key) {
        if (key == null) {
            return null;
        }
        String wanted = normalize(key);
        for (int i = records.size() - 1; i >= 0; i--) {
            if (normalize(records.get(i).name()).equals(wanted)) {
                return records.get(i);
            }
        }
        return null;
    }

    private static String normalize(String name) {
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).trim().toLowerCase(Locale.ROOT);
    }

    public void addRecord(MTDTableRecord record) {
        records.add(record);
    }

    public void removeRecord(MTDTableRecord record) {
        records.remove(record);
    }

    /**
     * Replaces a record at the same position of the table.
     */
    public void replaceRecord(MTDTableRecord old, MTDTableRecord record) {
        records.set(records.indexOf(old), record);
    }

    /**
     * Restores a list returned by {@link #getRecords()}, used for undo.
     */
    public void restore(List<MTDTableRecord> records) {
        this.records.clear();
        this.records.addAll(records);
    }

    public ArrayList<String> getKeys() {
        ArrayList<String> keys = new ArrayList<>();
        for (MTDTableRecord record : records) {
            keys.add(record.name());
        }
        return keys;
    }

    /**
     * A copy of the table.
     */
    public List<MTDTableRecord> getRecords() {
        return new ArrayList<>(records);
    }

    @Override
    public String toString() {
        return "[MTDFile: %d images]".formatted(records.size());
    }
}
