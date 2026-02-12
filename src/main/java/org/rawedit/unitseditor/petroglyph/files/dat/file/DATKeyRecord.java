package org.rawedit.unitseditor.petroglyph.files.dat.file;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public class DATKeyRecord {

    public static final Charset DEFAULT_CHARSET = StandardCharsets.US_ASCII;

    public String key = "";
    public Charset charset = DEFAULT_CHARSET;

    public DATKeyRecord(String key) {
        this.key = key;
    }

    public byte[] getBytes() {
        return key.getBytes(charset);
    }

    @Override
    public String toString() {
        return "[KeyRecord: key=" + key + ", charset=" + charset + "]";
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof DATKeyRecord || obj instanceof String) {
            if (obj instanceof String) {
                return key.equals(obj);
            } else {
                DATKeyRecord r = (DATKeyRecord) obj;
                return key.equals(r.key);
            }
        } else {
            return false;
        }
    }
}
