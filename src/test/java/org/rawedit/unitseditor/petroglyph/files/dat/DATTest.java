package org.rawedit.unitseditor.petroglyph.files.dat;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATEntry;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;

import java.io.IOException;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class DATTest {

    private static void assertSorted(DATFile file) {
        List<DATEntry> entries = file.getEntries();
        for (int i = 1; i < entries.size(); i++) {
            assertTrue(entries.get(i - 1).crc32() <= entries.get(i).crc32());
        }
    }

    @Test
    void filesAreWrittenIdentically() throws IOException {
        var files = GameData.find("dat");
        assumeFalse(files.isEmpty());
        int read = 0;
        long entries = 0;
        for (GameData.Entry entry : files) {
            byte[] data = entry.read();
            DATFile file = DATFile.read(data);
            assertArrayEquals(data, file.getBytes(), entry.fileName());
            read++;
            entries += file.getTextItemCount();
            System.out.printf("%s: %d entries, sorted: %s, duplicate checksums: %d%n", entry.fileName(),
                    file.getTextItemCount(), file.isSorted(), file.getTextItemCount()
                            - file.getEntries().stream().mapToLong(DATEntry::crc32).distinct().count());
        }
        System.out.printf("%d DAT files with %d entries are identical%n", read, entries);
    }

    @Test
    void entriesStaySortedByChecksum() throws IOException {
        DATFile file = new DATFile(true);
        Random random = new Random(1);
        for (int i = 0; i < 2000; i++) {
            file.addEntry("TEXT_" + random.nextInt(1000), "Wert " + i);
        }
        assertSorted(file);
        DATFile read = DATFile.read(file.getBytes());
        assertTrue(read.isSorted());
        assertEquals(file.getEntries(), read.getEntries());
    }

    @Test
    void allCharactersSurvive() throws IOException {
        DATFile file = new DATFile(true);
        String text = "Ä ö ß … ’ ™ Звёздные войны 星球大战 \uD83D\uDE80\nline 2";
        file.addEntry("TEXT_UNICODE", text);
        file.addEntry("TEXT_EMPTY", "");
        DATFile read = DATFile.read(file.getBytes());
        assertEquals(text, read.getValue("TEXT_UNICODE"));
        assertEquals("", read.getValue("TEXT_EMPTY"));
        assertNull(read.getValue("TEXT_MISSING"));
    }

    @Test
    void entriesCanBeEditedAndRemoved() {
        DATFile file = new DATFile(true);
        file.addEntry("A", "1");
        file.addEntry("B", "2");
        file.setChanged(false);
        file.editValue("A", "1");
        assertEquals(false, file.isChanged());
        file.editValue("A", "3");
        assertEquals("3", file.getValue("A"));
        assertTrue(file.isChanged());
        assertTrue(file.removeEntry("B"));
        assertEquals(1, file.getTextItemCount());
    }

    @Test
    void damagedFilesAreRejected() {
        DATFile file = new DATFile(true);
        file.addEntry("KEY", "value");
        byte[] data = file.getBytes();
        for (int length = 1; length < data.length; length++) {
            byte[] cut = java.util.Arrays.copyOf(data, length);
            assertThrows(IOException.class, () -> DATFile.read(cut));
        }
        assertThrows(IOException.class, () -> DATFile.read(new byte[]{-1, -1, -1, -1, 0, 0, 0, 0}));
    }
}
