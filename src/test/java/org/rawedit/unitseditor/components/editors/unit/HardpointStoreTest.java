package org.rawedit.unitseditor.components.editors.unit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.components.editors.FxTests;
import org.rawedit.unitseditor.components.editors.unit.HardpointStore.Origin;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardpointStoreTest {

    private static final File FILE = new File("Hardpoints.xml");
    private static final String A = "<HardPoint Name=\"HP_A\">\n    <Health>10</Health> <!-- odd -->\n</HardPoint>";
    private static final String B = "<Hardpoint Name=\"HP_B\"><Health>20</Health></Hardpoint>";

    private HardpointStore store;

    @BeforeAll
    static void start() throws Exception {
        FxTests.start();
    }

    private void replace(String from, String to) {
        int at = store.area().getText().indexOf(from);
        store.area().replaceText(at, at + from.length(), to);
    }

    @Test
    void onlyEditedOnesAreChanged() throws Exception {
        FxTests.run(() -> {
            store = new HardpointStore();
            assertTrue(store.add(List.of(new Origin(FILE, "HP_A", A), new Origin(FILE, "HP_B", B))));
            assertEquals(List.of(), store.changed(List.of()));
            assertFalse(store.area().isUndoAvailable());
            replace("20", "25");
            assertEquals(List.of(1), store.changed(List.of()));
            store.area().undo();
            assertEquals(List.of(), store.changed(List.of()));
        });
    }

    @Test
    void newStateFromTheFileDoesNotReplaceEdits() throws Exception {
        FxTests.run(() -> {
            store = new HardpointStore();
            store.add(List.of(new Origin(FILE, "HP_A", A), new Origin(FILE, "HP_B", B)));
            replace("20", "25");
            store.add(List.of(new Origin(FILE, "HP_A", A.replace("10", "11")), new Origin(FILE, "HP_B", B.replace("20", "21")),
                    new Origin(FILE, "HP_C", "<HardPoint Name=\"HP_C\"/>")));
            String text = store.area().getText();
            assertTrue(text.contains(A.replace("10", "11")));
            assertTrue(text.contains(B.replace("20", "25")));
            assertEquals(3, store.hardpoints().size());
            assertEquals(List.of(1), store.changed(List.of()));
        });
    }

    @Test
    void newOneCountsIfAUnitUsesIt() throws Exception {
        FxTests.run(() -> {
            store = new HardpointStore();
            store.create("HP_New", List.of(new XmlEdits.Tag("Type", "HARD_POINT_ENGINE")));
            assertEquals(List.of(), store.changed(List.of("HP_Other")));
            assertEquals(List.of(0), store.changed(List.of("hp_new")));
        });
    }

    @Test
    void putKeepsTheRestOfTheFile() throws IOException {
        String file = "<?xml version=\"1.0\"?>\r\n<HardPoints>\r\n\t" + A + "\r\n\r\n\t" + B + "\r\n</HardPoints>\r\n";
        assertEquals(file, HardpointStore.put(file, new Origin(FILE, "HP_A", A), A));
        String renamed = B.replace("HP_B", "HP_Z");
        assertEquals(file.replace(B, renamed), HardpointStore.put(file, new Origin(FILE, "hp_b", B), renamed));
        String added = HardpointStore.put(file, new Origin(null, "HP_N", ""), "<HardPoint Name=\"HP_N\"/>");
        assertEquals(file, added.replaceFirst("(?s)(\\r?\\n)?[ \\t]*\\r?\\n[ \\t]*<HardPoint Name=\"HP_N\"/>", ""));
        assertThrows(IOException.class, () -> HardpointStore.put("", new Origin(null, "HP_N", ""), "<HardPoint/>"));
    }
}
