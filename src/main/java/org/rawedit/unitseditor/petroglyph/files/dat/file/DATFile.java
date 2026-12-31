package org.rawedit.unitseditor.petroglyph.files.dat.file;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A localisation file ({@code .dat}): keys and their texts in one language.
 * <p>
 * Layout: the number of entries, an index (checksum of the key, length of the text in characters, length of the key),
 * all texts in UTF-16 and all keys. The game searches a {@code MasterTextFile} by the checksums, therefore its entries
 * must be sorted by them; {@code CreditsText} files are shown from top to bottom and keep their own order.
 */
public class DATFile {

    private final List<DATEntry> entries = new ArrayList<>();
    private final boolean sorted;
    private String language = "";
    private boolean changed = false;

    /**
     * @param sorted whether the entries are kept in the order of their checksums
     */
    public DATFile(boolean sorted) {
        this.sorted = sorted;
    }

    /**
     * @throws IOException if the data is no text file of the game or damaged
     */
    public static DATFile read(byte[] data) throws IOException {
        if (data.length < 4) {
            throw new IOException("Not a DAT file: too short");
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int count = in.getInt();
        if (count < 0 || 4 + count * 12L > data.length) {
            throw new IOException("Not a DAT file: implausible number of entries");
        }
        long valueBytes = 0;
        long keyBytes = 0;
        long lastCrc = 0;
        boolean sorted = true;
        for (int i = 0; i < count; i++) {
            long crc = in.getInt() & 0xFFFFFFFFL;
            valueBytes += (in.getInt() & 0xFFFFFFFFL) * 2;
            keyBytes += in.getInt() & 0xFFFFFFFFL;
            sorted &= crc >= lastCrc;
            lastCrc = crc;
        }
        int valuePosition = 4 + count * 12;
        if (valuePosition + valueBytes + keyBytes > data.length) {
            throw new IOException("The DAT file is truncated");
        }
        int keyPosition = (int) (valuePosition + valueBytes);
        DATFile file = new DATFile(sorted);
        for (int i = 0; i < count; i++) {
            char[] value = new char[in.getInt(8 + i * 12)];
            for (int k = 0; k < value.length; k++, valuePosition += 2) {
                value[k] = in.getChar(valuePosition);
            }
            int keyLength = in.getInt(12 + i * 12);
            String key = new String(data, keyPosition, keyLength, DATEntry.KEY_CHARSET);
            keyPosition += keyLength;
            file.entries.add(new DATEntry(key, new String(value)));
        }
        return file;
    }

    public byte[] getBytes() {
        int size = 4;
        for (DATEntry entry : entries) {
            size += 12 + entry.value().length() * 2 + entry.key().length();
        }
        ByteBuffer out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(entries.size());
        for (DATEntry entry : entries) {
            out.putInt((int) entry.crc32());
            out.putInt(entry.value().length());
            out.putInt(entry.key().length());
        }
        for (DATEntry entry : entries) {
            for (int i = 0; i < entry.value().length(); i++) {
                out.putChar(entry.value().charAt(i));
            }
        }
        for (DATEntry entry : entries) {
            out.put(entry.key().getBytes(DATEntry.KEY_CHARSET));
        }
        return out.array();
    }

    /**
     * An independent copy, e.g. for editing.
     */
    public DATFile copy() {
        DATFile copy = new DATFile(sorted);
        copy.entries.addAll(entries);
        copy.language = language;
        copy.changed = changed;
        return copy;
    }

    /**
     * Whether a key can be stored: not empty and ASCII without control characters.
     */
    public static boolean isValidKey(String key) {
        return !key.isEmpty() && key.chars().allMatch(c -> c > 0x20 && c < 0x7F);
    }

    /**
     * Adds an entry: at the position given by its checksum, or at the end of an unsorted file.
     *
     * @return the index of the new entry
     */
    public synchronized int addEntry(String key, String value) {
        DATEntry entry = new DATEntry(key, value);
        int index = entries.size();
        if (sorted) {
            index = 0;
            int end = entries.size();
            long crc = entry.crc32();
            while (index < end) {
                int middle = (index + end) >>> 1;
                if (entries.get(middle).crc32() <= crc) {
                    index = middle + 1;
                } else {
                    end = middle;
                }
            }
        }
        entries.add(index, entry);
        changed = true;
        return index;
    }

    public synchronized void addEntry(int index, DATEntry entry) {
        entries.add(index, entry);
        changed = true;
    }

    public synchronized boolean removeEntry(String key) {
        int index = indexOf(key);
        if (index == -1) {
            return false;
        }
        removeEntry(index);
        return true;
    }

    public synchronized DATEntry removeEntry(int index) {
        changed = true;
        return entries.remove(index);
    }

    /**
     * Replaces the text of the first entry with the key.
     */
    public synchronized void editValue(String key, String value) {
        int index = indexOf(key);
        if (index != -1) {
            editValue(index, value);
        }
    }

    public synchronized void editValue(int index, String value) {
        DATEntry entry = entries.get(index);
        if (!entry.value().equals(value)) {
            entries.set(index, new DATEntry(entry.key(), value));
            changed = true;
        }
    }

    public int indexOf(String key) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).key().equals(key)) {
                return i;
            }
        }
        return -1;
    }

    public String getKey(int index) {
        return entries.get(index).key();
    }

    public String getValue(int index) {
        return entries.get(index).value();
    }

    /**
     * The text of a key, null if there is none.
     */
    public @Nullable String getValue(String key) {
        int index = indexOf(key);
        return index == -1 ? null : entries.get(index).value();
    }

    public int getTextItemCount() {
        return entries.size();
    }

    /**
     * Restores entries returned by {@link #getEntries()}, used for undo.
     */
    public synchronized void restore(List<DATEntry> entries) {
        List<DATEntry> restored = new ArrayList<>(entries);
        this.entries.clear();
        this.entries.addAll(restored);
        changed = true;
    }

    public List<DATEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * A read-only view of all keys.
     */
    public List<DATKeyRecord> getKeyTable() {
        return new AbstractList<>() {
            @Override
            public DATKeyRecord get(int index) {
                return new DATKeyRecord(entries.get(index).key());
            }

            @Override
            public int size() {
                return entries.size();
            }
        };
    }

    public boolean isSorted() {
        return sorted;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public boolean isChanged() {
        return changed;
    }

    public void setChanged(boolean changed) {
        this.changed = changed;
    }

    @Override
    public String toString() {
        return "[DATFile: language=%s, entries=%d, sorted=%s]".formatted(language, entries.size(), sorted);
    }
}
