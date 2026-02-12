package org.rawedit.unitseditor.petroglyph.files.dat;

import org.apache.commons.io.FileUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATHeader;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATIndexRecord;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATValueRecord;
import org.rawedit.unitseditor.util.LanguageCharset;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

@SuppressWarnings("unused")
public class DATFileParser {

    private static final int HEADER_STARTING_OFFSET = 0;
    private static final int INDEX_TABLE_STARTING_OFFSET = 4;

    private static final Logger log = Logger.getClientInstance();

    private long position = 0;
    private long size = 0;
    private byte[] buffer = null;
    private String language = "";

    public DATFile parseFile(File f) {
        try {
            if (f != null) {
                size = f.length();
                buffer = FileUtils.readFileToByteArray(f);
                language = f.getName().toLowerCase().replace("mastertextfile_", "").replace(".dat", "");

                // Read Header
                DATHeader header = parseHeader();
                if (Globals.DEBUG) log.message(header.toString());

                // Read Index Table
                ArrayList<DATIndexRecord> indexTable = parseIndexTable(header.count);
                if (Globals.DEBUG) log.message(indexTable.toString());

                // Read Value Table
                ArrayList<DATValueRecord> valueTable = parseValueTable(indexTable, header.count);
                if (Globals.DEBUG) log.message(valueTable.toString());

                // Read Key Table
                ArrayList<DATKeyRecord> keyTable = parseKeyTable(indexTable, header.count);
                if (Globals.DEBUG) log.message(keyTable.toString());

                DATFile dat = new DATFile(header, indexTable, valueTable, keyTable);
                dat.setLanguage(language);
                if (Globals.DEBUG) log.message(dat.toString());

                return dat;
            } else {
                log.warning("File is null");
            }
        } catch (Exception e) {
            log.error(e);
        }

        return null;
    }

    // Part Parse Methods

    private DATHeader parseHeader() throws IOException {
        position = HEADER_STARTING_OFFSET;
        return new DATHeader(readUInt());
    }

    private ArrayList<DATIndexRecord> parseIndexTable(int keyCount) throws IOException {
        ArrayList<DATIndexRecord> indexTable = new ArrayList<>();
        position = INDEX_TABLE_STARTING_OFFSET;

        for (int i = 0; i < keyCount; i++) {
            long crc32 = readUIntL();
            int valueLength = readUInt();
            int keyLength = readUInt();

            DATIndexRecord record = new DATIndexRecord(crc32, keyLength, valueLength);
            indexTable.add(record);
        }

        return indexTable;
    }

    private ArrayList<DATValueRecord> parseValueTable(ArrayList<DATIndexRecord> indexTable, int valueCount)
            throws IOException {
        ArrayList<DATValueRecord> valueTable = new ArrayList<>();

        for (int i = 0; i < valueCount; i++) {
            long valueLength = indexTable.get(i).valueLength;

            String value = new String(readByteArray((int) (valueLength), 1), LanguageCharset.getCharset(language));
            DATValueRecord r = new DATValueRecord(value);
            r.charset = LanguageCharset.getCharset(language);

            valueTable.add(r);
        }

        return valueTable;
    }

    private ArrayList<DATKeyRecord> parseKeyTable(ArrayList<DATIndexRecord> indexTable, int valueCount)
            throws IOException {
        ArrayList<DATKeyRecord> keyTable = new ArrayList<>();

        for (int i = 0; i < valueCount; i++) {
            long keyLength = indexTable.get(i).keyLength;

            String key = new String(readByteArray((int) (keyLength)), DATKeyRecord.DEFAULT_CHARSET);

            keyTable.add(new DATKeyRecord(key));
        }

        return keyTable;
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
    private long readUIntL() throws IOException {
        return (readInt() & 0xffffffffL);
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
                log.message("End of File is reached, so aborting. Position: " + position + "/" + size);
                position += length;

                return byte4String;
            }
            byte4String[(int) (i - position)] = buffer[(int) i];
        }
        position += length;
        return byte4String;
    }
}
