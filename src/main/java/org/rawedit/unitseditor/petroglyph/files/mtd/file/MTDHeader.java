package org.rawedit.unitseditor.petroglyph.files.mtd.file;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class MTDHeader {

    private int recordCount = 0;

    public MTDHeader(int recordCount) {
        this.recordCount = recordCount;
    }

    public MTDHeader() {
        this.recordCount = 0;
    }

    public int getRecordCount() {
        return recordCount;
    }

    public void setRecordCount(int recordCount) {
        this.recordCount = recordCount;
    }

    public byte[] getBytes() {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) (recordCount & 0xffffffffL)).array();
    }

    @Override
    public String toString() {
        return "[MTDHeader: recordCount=" + recordCount + "]";
    }

}
