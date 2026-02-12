package org.rawedit.unitseditor.petroglyph.files.dat.file;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.ByteUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class DATHeader {

    private static final Logger log = Logger.getClientInstance();

    public int count = 0;

    public DATHeader(int count) {
        this.count = count;
    }

    public byte[] getBytes() {
        byte[] bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(ByteUtil.toUnsignedInt(count))
                .array();

        // Check
        int check = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (count != check) log.message("The encoded int is incorrect - Enc: " + check + ", Orig: " + count);

        return bytes;
    }

    @Override
    public String toString() {
        return "[Header: count=" + count + "]";
    }

}
