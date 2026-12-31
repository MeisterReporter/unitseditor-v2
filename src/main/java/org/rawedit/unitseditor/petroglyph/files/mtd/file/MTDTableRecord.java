package org.rawedit.unitseditor.petroglyph.files.mtd.file;

/**
 * An image inside a texture atlas. Records are immutable.
 *
 * @param name      name of the image, at most {@link #NAME_LENGTH} - 1 characters
 * @param xPosition left edge in pixels
 * @param yPosition top edge in pixels
 * @param xExtend   width in pixels
 * @param yExtend   height in pixels
 * @param flag      1 if the image has an alpha channel; the byte is kept as it was read
 */
public record MTDTableRecord(String name, int xPosition, int yPosition, int xExtend, int yExtend, int flag) {

    /** Length of the name field, which ends with a zero byte. */
    public static final int NAME_LENGTH = 64;
    /** Size of a record in the file. */
    public static final int SIZE = 81;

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
        return flag != 0;
    }

    public MTDTableRecord withName(String name) {
        return new MTDTableRecord(name, xPosition, yPosition, xExtend, yExtend, flag);
    }

    /**
     * Whether a name can be stored: ASCII that fits into the field.
     */
    public static boolean isValidName(String name) {
        return !name.isBlank() && name.length() < NAME_LENGTH && name.chars().allMatch(c -> c >= 0x20 && c < 0x7F);
    }
}
