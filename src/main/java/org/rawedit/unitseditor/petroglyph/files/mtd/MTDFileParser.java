package org.rawedit.unitseditor.petroglyph.files.mtd;

import org.apache.commons.io.FileUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDHeader;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

@SuppressWarnings("unused")
public class MTDFileParser {

    private final static int HEADER_STARTING_OFFSET = 0;
    private final static int IMAGE_TABLE_STARTING_OFFSET = 4;

    private static final Logger log = Logger.getClientInstance();

    private long position = 0;
    private long size = 0;
    private byte[] buffer = null;
    private boolean debug = Globals.DEBUG;

    public MTDFile parseFile(File f) {
        try {
            if (f != null) {
                size = f.length();
                buffer = FileUtils.readFileToByteArray(f);

                // Read Header
                MTDHeader header = parseHeader();
                if (Globals.DEBUG) log.message(header.toString());

                // Read Image Table
                ArrayList<MTDTableRecord> imageTable = parseImageTable(header.getRecordCount());
                if (Globals.DEBUG) log.message(imageTable.toString());

                MTDFile mtd = new MTDFile(header, imageTable);
                if (Globals.DEBUG) log.message(mtd.toString());

                return mtd;
            }
        } catch (Exception e) {
            log.warning("Parsing File failed: " + f != null ? f.getName() : "File is empty");
            log.error(e);
        }

        return null;
    }

    // Part Parse Methods

    private MTDHeader parseHeader() throws IOException {
        position = HEADER_STARTING_OFFSET;
        return new MTDHeader(readUInt());
    }

    private ArrayList<MTDTableRecord> parseImageTable(int recordCount) throws IOException {
        position = IMAGE_TABLE_STARTING_OFFSET;
        ArrayList<MTDTableRecord> imageTable = new ArrayList<>();

        for (int i = 0; i < recordCount; i++) {
            imageTable.add(parseTableRecord());
        }

        return imageTable;
    }

    private MTDTableRecord parseTableRecord() throws IOException {
        String paddedName = new String(readByteArray(64), StandardCharsets.US_ASCII);
        // Unpad Name
        StringBuilder name = new StringBuilder();
        for (char c : paddedName.toCharArray()) {
            if (c != '\0') {
                name.append(c);
            }
        }

        int xPosition = readUInt();
        int yPosition = readUInt();
        int xExtend = readUInt();
        int yExtend = readUInt();

        boolean alpha = readByteArray(1)[0] == 1;

        return new MTDTableRecord(name.toString(), xPosition, yPosition, xExtend, yExtend, alpha);
    }

    // Read Methods

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private int readUInt() throws IOException {
        return (int) (readInt() & 0xffffffffL);
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private int readInt() throws IOException {
        return ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private String readByteString(int length) throws IOException {
        StringBuilder byte4String = new StringBuilder();
        byte[] byteArray = readByteArray(length);
        for (byte byt : byteArray) {
            byte4String.append(byt);
        }
        return byte4String.toString();
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private byte[] readByteArray(int length, int offset) throws IOException {
        byte[] byte4String = new byte[length];
        for (int i = 0; i < length; i++) {
            byte4String[i] = readByteArray(1)[0];
            position += offset;
        }
        return byte4String;
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private byte[] readByteArray(int length) throws IOException {
        byte[] byte4String = new byte[length];
        for (long i = position; i < position + length; i++) {
            if (i >= size) {
                log.error("End of File is reached, so aborting. Position: " + position + "/" + size);
                position += length;

                return byte4String;
            }
            byte4String[(int) (i - position)] = buffer[(int) i];
        }
        position += length;
        return byte4String;
    }
}
