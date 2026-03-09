package org.rawedit.unitseditor.petroglyph.files.mtd.file;

import org.apache.commons.lang3.ArrayUtils;
import org.rawedit.logging.Logger;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

public class MTDFile {

    private static final Logger log = Logger.getClientInstance();

    private MTDHeader header;
    private ArrayList<MTDTableRecord> imageTable;

    public MTDFile(MTDHeader header, ArrayList<MTDTableRecord> imageTable) {
        this.header = header;
        this.imageTable = imageTable;
    }

    public byte[] getBytes() {
        byte[] bytes = new byte[0];

        if (header == null || (imageTable == null || imageTable.size() <= 0)) return bytes;

        bytes = ArrayUtils.addAll(bytes, header.getBytes());
        for (MTDTableRecord r : imageTable) {
            bytes = ArrayUtils.addAll(bytes, r.getBytes());
        }

        return bytes;
    }

    public MTDTableRecord getRecord(String key) {
        for (MTDTableRecord r : imageTable) {
            if (r.getName().equalsIgnoreCase(key)) {
                return r;
            }
        }

        log.message("Cannot find record with name " + key);

        return null;
    }

    public void addRecord(MTDTableRecord record) {
        imageTable.add(record);
        header.setRecordCount(header.getRecordCount() + 1);
    }

    public void removeRecord(int index) {
        imageTable.remove(index);
        header.setRecordCount(header.getRecordCount() - 1);
    }

    public boolean isInsideRecords(int x, int y, int width, int height) {
        for (int i = 0; i < imageTable.size(); i++) {
            if (isInsideRecord(i, x, y, width, height)) {
                return true;
            }
        }

        return false;
    }

    public boolean isInsideRecord(int index, int x, int y, int width, int height) {
        MTDTableRecord record = imageTable.get(index);

        Rectangle r1 = new Rectangle(x, y, width, height);
        Rectangle r2 = new Rectangle(record.getXPosition(), record.getYPosition(), record.getXExtend(),
                record.getYExtend());

        return r2.intersects(r1);
    }

    public ArrayList<String> getKeys() {
        ArrayList<String> keys = new ArrayList<>();

        for (MTDTableRecord r : imageTable) {
            keys.add(r.getName());
        }

        return keys;
    }

    public List<MTDTableRecord> getRecords() {
        return new ArrayList<>(imageTable);
    }

    @Override
    public String toString() {
        return "[MTDFile: header=" + header + ", imageTable=" + imageTable + "]";
    }

}
