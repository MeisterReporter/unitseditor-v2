package org.rawedit.unitseditor.petroglyph.files.dat.file;

import org.apache.commons.lang3.ArrayUtils;
import org.rawedit.unitseditor.util.ByteUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class DATIndexRecord {

    public long crc32 = 0;
    public int keyLength = 0;
    public int valueLength = 0;

    public DATIndexRecord(long crc32, int keyLength, int valueLength) {
        this.crc32 = crc32;
        this.keyLength = keyLength;
        this.valueLength = valueLength;
    }

    public byte[] getBytes() {
        byte[] bytes = new byte[0];

        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ByteUtil.toUnsignedInt(crc32)).array());
        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ByteUtil.toUnsignedInt(valueLength))
                        .array());
        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ByteUtil.toUnsignedInt(keyLength))
                        .array());

        return bytes;
    }

    @Override
    public String toString() {
        return "[IndexRecord: crc32=" + crc32 + ", keyLength=" + keyLength + ", valueLength=" + valueLength + "]";
    }

}
