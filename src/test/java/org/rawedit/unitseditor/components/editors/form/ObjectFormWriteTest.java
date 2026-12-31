package org.rawedit.unitseditor.components.editors.form;

import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.components.editors.FxTests;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.unit.XmlEdits;
import org.rawedit.unitseditor.unit.XmlEdits.Edit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Writes edits into the real text control. */
class ObjectFormWriteTest {

    private static final String TEXT = """
            <HardPoints>
            \t<HardPoint Name="A">
            \t\t<Attachment_Bone/>
            \t\t<Health>10</Health>
            \t</HardPoint>
            \t<HardPoint Name="B">
            \t\t<Attachment_Bone>HP_00_BONE</Attachment_Bone>
            \t</HardPoint>
            \t<HardPoint Name="C">
            \t\t<Health>30</Health>
            \t</HardPoint>
            </HardPoints>
            """;

    private CodeArea area;

    @BeforeAll
    static void start() throws Exception {
        FxTests.start();
    }

    @Test
    void severalObjectsAreChangedInOneStep() throws Exception {
        FxTests.run(() -> {
            area = new CodeArea(TEXT);
            area.getUndoManager().forgetHistory();
            List<Edit> edits = FormModel.set(TEXT, XmlOutline.of(TEXT).objects(),
                    Place.OBJECT.child("Attachment_Bone", 0), "Attachment_Bone", "HP_SHARED_BONE");
            String expected = XmlEdits.apply(TEXT, edits);
            XmlOutline.of(expected).objects().forEach(object -> assertEquals("HP_SHARED_BONE",
                    XmlEdits.valueOf(expected, object.childrenNamed("Attachment_Bone").getFirst())));

            ObjectForm.write(area, edits, false);
            assertEquals(expected, area.getText());
            area.undo();
            assertEquals(TEXT, area.getText());
            area.redo();
            assertEquals(expected, area.getText());
        });
    }

    @Test
    void editsAtTheSamePlaceAndInAnyOrder() throws Exception {
        FxTests.run(() -> {
            area = new CodeArea(TEXT);
            int at = TEXT.indexOf("<Health>10"), behind = TEXT.indexOf("30");
            List<Edit> edits = List.of(new Edit(behind, behind + 2, "4000"), new Edit(at, at, "<X/>"),
                    new Edit(at, at + 19, "<Health>7</Health>"));
            ObjectForm.write(area, edits, false);
            assertEquals(TEXT.replace("<Health>10</Health>", "<X/><Health>7</Health>").replace("30", "4000"),
                    area.getText());
            assertEquals(XmlEdits.apply(TEXT, edits), area.getText());
        });
    }

    @Test
    void typingIsOneStepOfUndo() throws Exception {
        FxTests.run(() -> {
            area = new CodeArea(TEXT);
            area.getUndoManager().forgetHistory();
            String text = "";
            for (char c : "HP_X".toCharArray()) {
                text += c;
                String now = area.getText();
                ObjectForm.write(area, FormModel.set(now, List.of(XmlOutline.of(now).objects().get(1)),
                        Place.OBJECT.child("Attachment_Bone", 0), "Attachment_Bone", "HP_00_BONE" + text), text.length() > 1);
            }
            assertEquals(TEXT.replace("HP_00_BONE", "HP_00_BONEHP_X"), area.getText());
            area.undo();
            assertEquals(TEXT, area.getText());
        });
    }

    @Test
    void nothingToChange() throws Exception {
        FxTests.run(() -> {
            area = new CodeArea(TEXT);
            area.getUndoManager().forgetHistory();
            ObjectForm.write(area, List.of(new Edit(0, TEXT.length(), TEXT)), false);
            assertEquals(TEXT, area.getText());
            assertEquals(false, area.isUndoAvailable());
        });
    }
}
