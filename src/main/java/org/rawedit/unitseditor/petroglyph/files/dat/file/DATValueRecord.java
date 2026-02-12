package org.rawedit.unitseditor.petroglyph.files.dat.file;

import org.apache.commons.lang3.ArrayUtils;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public class DATValueRecord {

    public static final Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;

    public String value = "";
    public Charset charset = DEFAULT_CHARSET;

    public DATValueRecord(String value) {
        this.value = value;
    }

    public byte[] getBytes() {
        byte[] valueBytes = value.getBytes(charset);
        byte[] bytes = new byte[0];

        for (byte b : valueBytes) {
            bytes = ArrayUtils.add(bytes, b);
            bytes = ArrayUtils.add(bytes, (byte) 0x00);
        }

        return bytes;
    }

    @Override
    public String toString() {
        return "[ValueRecord: value=" + value + ", charset=" + charset + "]";
    }

}
