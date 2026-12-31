package org.rawedit.unitseditor.petroglyph.files.dat.file;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * A text entry. Entries are immutable, an edit replaces them.
 *
 * @param key   the identifier used in the XML files
 * @param value the text, any Unicode characters
 */
public record DATEntry(String key, String value) {

    /** Keys are ASCII in all original files; this charset keeps any other byte as well. */
    public static final Charset KEY_CHARSET = StandardCharsets.ISO_8859_1;

    /**
     * The checksum of the key, by which the game finds the entry (unsigned).
     */
    public long crc32() {
        CRC32 crc32 = new CRC32();
        crc32.update(key.getBytes(KEY_CHARSET));
        return crc32.getValue();
    }
}
