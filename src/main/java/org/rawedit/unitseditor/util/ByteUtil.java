package org.rawedit.unitseditor.util;

public final class ByteUtil {

    public static int toUnsignedInt(long l) {
        return (int) (l & 0xffffffffL);
    }

}
