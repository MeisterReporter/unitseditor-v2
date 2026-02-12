package org.rawedit.unitseditor.petroglyph.files.dat.file;

import org.apache.commons.lang3.ArrayUtils;
import org.rawedit.unitseditor.util.LanguageCharset;

import java.util.ArrayList;
import java.util.zip.CRC32;

public class DATFile {

    private DATHeader header;
    private ArrayList<DATIndexRecord> indexTable;
    private ArrayList<DATValueRecord> valueTable;
    private ArrayList<DATKeyRecord> keyTable;

    private String language;

    private boolean changed = false;

    public DATFile(DATHeader header, ArrayList<DATIndexRecord> indexTable, ArrayList<DATValueRecord> valueTable,
                   ArrayList<DATKeyRecord> keyTable) {
        this.header = header;
        this.indexTable = indexTable;
        this.valueTable = valueTable;
        this.keyTable = keyTable;
    }

    public int addEntry(String key, String value) {
        // Header Modification
        header.count++;
        // Index Record
        CRC32 crc32 = new CRC32();
        crc32.update(key.getBytes(DATKeyRecord.DEFAULT_CHARSET));
        DATIndexRecord indexRecord = new DATIndexRecord(
                crc32.getValue(),
                key.getBytes(DATKeyRecord.DEFAULT_CHARSET).length,
                value.getBytes(LanguageCharset.getCharset(language)).length);
        // Key Record
        DATKeyRecord keyRecord = new DATKeyRecord(key);
        // Value Record
        DATValueRecord valueRecord = new DATValueRecord(value);
        valueRecord.charset = LanguageCharset.getCharset(language);

        int indexToPut = -1;
        for (int i = (indexTable.size() - 1); i >= 0; i--) {
            long loopCRC32 = indexTable.get(i).crc32;
            if (loopCRC32 < crc32.getValue()) {
                indexToPut = i + 1;
                break;
            }
        }

        if (indexToPut > -1) {
            indexTable.add(indexToPut, indexRecord);
            keyTable.add(indexToPut, keyRecord);
            valueTable.add(indexToPut, valueRecord);

            changed = true;

            return keyTable.indexOf(keyRecord);
        }

        return -1;
    }

    public boolean removeEntry(String key) {
        int index = keyTable.indexOf(new DATKeyRecord(key));
        if (index != -1) {
            header.count--;

            indexTable.remove(index);
            keyTable.remove(index);
            valueTable.remove(index);

            changed = true;

            return true;
        } else {
            return false;
        }
    }

    @Override
    public String toString() {
        return "[DATFile: header=" + header + ", indexTable=" + indexTable + ", valueTable=" + valueTable + ", keyTable="
                + keyTable + "]";
    }

    public String getValue(int index) {
        if (valueTable != null) {
            return valueTable.get(index).value;
        } else {
            return null;
        }
    }

    public String getValue(String key) {
        int index = keyTable.indexOf(new DATKeyRecord(key));
        if (index != -1) {
            return valueTable.get(index).value;
        } else {
            return null;
        }
    }

    public void editValue(String key, String value) {
        int index = keyTable.indexOf(new DATKeyRecord(key));
        DATValueRecord vr = valueTable.get(index);
        changed = !vr.value.equals(value) || changed;
        vr.value = value;
        DATIndexRecord ir = indexTable.get(index);
        ir.valueLength = value.getBytes(vr.charset).length;
    }

    public String getKey(int index) {
        if (keyTable != null) {
            return keyTable.get(index).key;
        } else {
            return null;
        }
    }

    public int getTextItemCount() {
        if (header != null) {
            return header.count;
        } else {
            return 0;
        }
    }

    public DATHeader getHeader() {
        return header;
    }

    public ArrayList<DATIndexRecord> getIndexTable() {
        return indexTable;
    }

    public ArrayList<DATValueRecord> getValueTable() {
        return valueTable;
    }

    public ArrayList<DATKeyRecord> getKeyTable() {
        return keyTable;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String checkIntegrity() {
        String error = "";

        // Check Header
        int count = header.count;
        if (count != indexTable.size()) {
            error = "The count is unequal to the entry size: " + count + "!=" + indexTable.size();
            return error;
        }

        // Check Entries
        for (int i = 0; i < count; i++) {
            DATIndexRecord ir = indexTable.get(i);
            DATValueRecord vr = valueTable.get(i);
            DATKeyRecord kr = keyTable.get(i);

            int valLength = vr.value.getBytes(vr.charset).length;
            int keyLength = kr.key.getBytes(kr.charset).length;

            if (valLength != ir.valueLength) {
                error = "Lang: " + language + ", The Value length does not equal the length inside the index table: Index: " + i + " Key: " + kr.key + " Exp: " + ir.valueLength + " Act: " + valLength;
                return error;
            }

            if (keyLength != ir.keyLength) {
                error = "Lang: " + language + ", The Key length does not equal the length inside the index table: Index: " + i + " Key: " + kr.key + " Exp: " + ir.keyLength + " Act: " + keyLength;
                return error;
            }
        }

        return error;
    }

    public byte[] getBytes() {
        byte[] bytes = new byte[0];

        // Header
        bytes = ArrayUtils.addAll(bytes, header.getBytes());
        // Index Table
        // recalculateIndexTable();
        for (DATIndexRecord ir : indexTable) {
            bytes = ArrayUtils.addAll(bytes, ir.getBytes());
        }
        // Value Table
        for (DATValueRecord vr : valueTable) {
            bytes = ArrayUtils.addAll(bytes, vr.getBytes());
        }
        // Key Table
        for (DATKeyRecord kr : keyTable) {
            bytes = ArrayUtils.addAll(bytes, kr.getBytes());
        }

        return bytes;
    }

    public boolean isChanged() {
        return changed;
    }

    public void setChanged(boolean changed) {
        this.changed = changed;
    }
}
