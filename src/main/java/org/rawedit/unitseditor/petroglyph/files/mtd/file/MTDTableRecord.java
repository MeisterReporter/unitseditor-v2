package org.rawedit.unitseditor.petroglyph.files.mtd.file;

import org.apache.commons.lang3.ArrayUtils;
import org.rawedit.logging.Logger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public class MTDTableRecord {

    private static final Logger log = Logger.getClientInstance();

    public static final int C_BNAME_MAX_LENGTH = 64;
    public static final int SIZE = 81;

    private String name = "";
    private int xPosition = 0;
    private int yPosition = 0;
    private int xExtend = 0;
    private int yExtend = 0;
    private boolean alpha = false;

    public MTDTableRecord(String name, int xPosition, int yPosition, int xExtend, int yExtend, boolean alpha) {
        this.name = name;
        this.xPosition = xPosition;
        this.yPosition = yPosition;
        this.xExtend = xExtend;
        this.yExtend = yExtend;
        this.alpha = alpha;
    }

    public byte[] getBytes() {
        byte[] bytes = new byte[0];

        bytes = ArrayUtils.addAll(bytes, getNameBytes());

        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) (xPosition & 0xffffffffL)).array());
        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) (yPosition & 0xffffffffL)).array());
        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) (xExtend & 0xffffffffL)).array());
        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((int) (yExtend & 0xffffffffL)).array());

        bytes = ArrayUtils.addAll(bytes,
                ByteBuffer.allocate(1).order(ByteOrder.LITTLE_ENDIAN).put((byte) (alpha ? 1 : 0)).array());

        return bytes;
    }

    public byte[] getNameBytes() {
        byte[] bytes = new byte[C_BNAME_MAX_LENGTH];
        // Zero Initialize byte array
        for (int i = 0; i < C_BNAME_MAX_LENGTH; i++) {
            bytes[i] = 0;
        }

        byte[] unpaddedName = name.getBytes(StandardCharsets.US_ASCII);
        if (unpaddedName.length > C_BNAME_MAX_LENGTH) {
            log.warning("The MTD-Element's name may only be " + C_BNAME_MAX_LENGTH +
                    " bytes long. The Element " + name + " is " + unpaddedName.length + " bytes long and exceeds the limit by " +
                    (unpaddedName.length - C_BNAME_MAX_LENGTH) + " bytes.");
        }

        // Write to Byte Array
        for (int i = 0; i < unpaddedName.length && i < C_BNAME_MAX_LENGTH; i++) {
            bytes[i] = unpaddedName[i];
        }

        return bytes;
    }

    public String getName() {
        return name;
    }

    public int getXPosition() {
        return xPosition;
    }

    public int getYPosition() {
        return yPosition;
    }

    public int getXExtend() {
        return xExtend;
    }

    public int getYExtend() {
        return yExtend;
    }

    public boolean isAlpha() {
        return alpha;
    }

    public void setXPosition(int xPosition) {
        this.xPosition = xPosition;
    }

    public void setYPosition(int yPosition) {
        this.yPosition = yPosition;
    }

    @Override
    public String toString() {
        return "[MTDTableRecord: name=" + name + ", xPosition=" + xPosition + ", yPosition=" + yPosition + ", xExtend="
                + xExtend + ", yExtend=" + yExtend + ", alpha=" + alpha + "]";
    }

}
