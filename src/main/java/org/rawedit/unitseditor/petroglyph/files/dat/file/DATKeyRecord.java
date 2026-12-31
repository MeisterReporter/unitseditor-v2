package org.rawedit.unitseditor.petroglyph.files.dat.file;

/**
 * The key of a text entry.
 */
public class DATKeyRecord {

    public final String key;

    public DATKeyRecord(String key) {
        this.key = key;
    }

    @Override
    public String toString() {
        return key;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof DATKeyRecord other && key.equals(other.key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }
}
