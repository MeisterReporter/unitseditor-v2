package org.rawedit.unitseditor.petroglyph.files.tec;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TecTest {

    @Test
    void roundTripIsIdentical() throws Exception {
        List<GameData.Entry> files = GameData.find("tec");
        int keys = 0;
        for (GameData.Entry entry : files) {
            byte[] data = entry.read();
            TecFile file = TecFile.read(data);
            assertArrayEquals(data, file.write(), entry.toString());
            assertArrayEquals(data, file.copy().write(), entry.toString());
            assertFalse(file.keys(TecFile.Track.CAMERA).isEmpty());
            for (TecFile.Track track : TecFile.Track.values()) {
                keys += file.keys(track).size();
            }
            TecPath path = new TecPath(file);
            for (int time = 0; time <= file.duration(); time += 5) {
                assertTrue(Double.isFinite(path.camera(time)[0] + path.target(time)[2]));
            }
        }
        System.out.println("Camera paths: " + files.size() + " files, " + keys + " keys, all identical after writing");
    }

    @Test
    void editsSurviveARoundTrip() throws Exception {
        TecFile file = TecFile.read(GameData.find("tec").getFirst().read());
        TecKey key = TecFile.createKey(TecFile.Track.CAMERA, 33);
        key.setFloat(TecKey.POSITION, 1, 12.5f);
        file.keys(TecFile.Track.CAMERA).add(key);
        file.keys(TecFile.Track.ROLL).add(TecFile.createKey(TecFile.Track.ROLL, 7));
        file.sortByTime(TecFile.Track.CAMERA);
        TecFile again = TecFile.read(file.write());
        TecKey found = again.keys(TecFile.Track.CAMERA).stream().filter(k -> k.time() == 33).findFirst().orElseThrow();
        assertArrayEquals(new double[]{0, 12.5, 0}, found.point());
        assertEquals(1, again.keys(TecFile.Track.ROLL).stream().filter(k -> k.time() == 7).count());

        // A new key has the layout of the original files
        TecKey original = again.keys(TecFile.Track.CAMERA).stream().filter(k -> k.time() != 33).findFirst().orElseThrow();
        assertEquals(ids(original), ids(found));

        // Removing all keys of a track and reading again
        again.keys(TecFile.Track.ROLL).clear();
        assertTrue(TecFile.read(again.write()).keys(TecFile.Track.ROLL).isEmpty());
    }

    private static List<Integer> ids(TecKey key) {
        return java.util.stream.IntStream.range(0, key.fieldCount()).mapToObj(key::fieldId).toList();
    }

    @Test
    void damagedFilesAreRejected() throws Exception {
        byte[] data = GameData.find("tec").getFirst().read();
        assertThrows(IOException.class, () -> TecFile.read(Arrays.copyOf(data, data.length - 5)));
        assertThrows(IOException.class, () -> TecFile.read(new byte[0]));
        assertThrows(IOException.class, () -> TecFile.read("<xml>text</xml>".getBytes()));
    }
}
