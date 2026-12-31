package org.rawedit.unitseditor.unit;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.unit.XmlEdits.Edit;
import org.rawedit.unitseditor.unit.XmlEdits.Tag;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class XmlEditsTest {

    private static final String TEXT = """
            <?xml version="1.0"?>
            <Units>
            \t<!-- the first one -->
            \t<SpaceUnit Name="A">
            \t\t<Max_Speed> 2.0 </Max_Speed> <!-- slow -->
            \t\t<Empty/>
            \t\t<Fire>x, 1</Fire>
            \t\t<Fire>y, 2</Fire>
            \t\t<Note>a <!-- why --></Note>
            \t\t<HardPoints>
            \t\t\tHP_1,
            \t\t\tHP_2, <!-- left -->
            \t\t\tHP_3
            \t\t</HardPoints>
            \t</SpaceUnit>
            \t<SpaceUnit name = 'B' />
            </Units>
            """;

    private static Element tag(String name, int index) {
        return object("A").childrenNamed(name).get(index);
    }

    private static Element object(String name) {
        return XmlOutline.of(TEXT).object(name);
    }

    private static String with(Edit edit) {
        return XmlEdits.apply(TEXT, List.of(edit));
    }

    @Test
    void onlyTheValueChanges() {
        assertEquals(TEXT.replace(" 2.0 ", " 3 "), with(XmlEdits.setValue(TEXT, tag("MAX_SPEED", 0), "3")));
        assertEquals(TEXT.replace("<Empty/>", "<Empty>a &amp; b</Empty>"),
                with(XmlEdits.setValue(TEXT, tag("Empty", 0), "a & b")));
        assertEquals(TEXT.replace("y, 2", ""), with(XmlEdits.setValue(TEXT, tag("Fire", 1), "")));
        assertEquals(TEXT.replace("a <!--", "b <!--"), with(XmlEdits.setValue(TEXT, tag("Note", 0), "b")));
    }

    @Test
    void namesInListsKeepTheirLines() {
        Element list = tag("HardPoints", 0);
        assertEquals(List.of("HP_1", "HP_2", "HP_3"), XmlEdits.items(XmlEdits.valueOf(TEXT, list)));
        assertEquals(TEXT, with(XmlEdits.setItems(TEXT, list, List.of("HP_1", "HP_2", "HP_3"), ", ")));
        assertEquals(TEXT.replace("HP_3", "HP_3,\n\t\t\tHP_4"),
                with(XmlEdits.setItems(TEXT, list, List.of("HP_1", "HP_2", "HP_3", "HP_4"), ", ")));
        assertEquals(TEXT.replace("HP_1,\n\t\t\t", ""),
                with(XmlEdits.setItems(TEXT, list, List.of("HP_2", "HP_3"), ", ")));
        assertEquals(TEXT.replace("HP_1,", "HP_1,\n\t\t\tHP_X,"),
                with(XmlEdits.setItems(TEXT, list, List.of("HP_1", "HP_X", "HP_2", "HP_3"), ", ")));
        assertEquals(TEXT.replace("HP_2", "HP_Y"),
                with(XmlEdits.setItems(TEXT, list, List.of("HP_1", "HP_Y", "HP_3"), ", ")));
        assertEquals(TEXT.replace("<Empty/>", "<Empty>a | b</Empty>"),
                with(XmlEdits.setItems(TEXT, tag("Empty", 0), List.of("a", "b"), " | ")));
    }

    @Test
    void theSeparatorOfAListStays() {
        String text = "<A>\n<B Name=\"b\"><M> Capital | AntiFrigate </M><S>One</S></B>\n</A>";
        Element object = XmlOutline.of(text).object("b");
        assertEquals(text.replace("Frigate", "Frigate | Bomber"), XmlEdits.apply(text, List.of(XmlEdits.setItems(text,
                object.childrenNamed("M").getFirst(), List.of("Capital", "AntiFrigate", "Bomber"), ", "))));
        assertEquals(text.replace("Capital | ", ""), XmlEdits.apply(text, List.of(XmlEdits.setItems(text,
                object.childrenNamed("M").getFirst(), List.of("AntiFrigate"), ", "))));
        assertEquals(text.replace(" | AntiFrigate", ""), XmlEdits.apply(text, List.of(XmlEdits.setItems(text,
                object.childrenNamed("M").getFirst(), List.of("Capital"), ", "))));
        assertEquals(text.replace("One", "One, Two"), XmlEdits.apply(text, List.of(XmlEdits.setItems(text,
                object.childrenNamed("S").getFirst(), List.of("One", "Two"), ", "))));
    }

    @Test
    void tagsAreAddedAndRemoved() {
        assertEquals(TEXT.replace("\t\t</HardPoints>\n", "\t\t</HardPoints>\n\t\t<Is_Hero>Yes</Is_Hero>\n")
                        .replace("y, 2</Fire>\n", "y, 2</Fire>\n\t\t<Fire>z, 3</Fire>\n"),
                XmlEdits.apply(TEXT, XmlEdits.addTags(TEXT, object("A"),
                        List.of(new Tag("Is_Hero", "Yes"), new Tag("Fire", "z, 3")))));
        assertEquals(TEXT.replace("\t\t<Fire>y, 2</Fire>\n", ""), with(XmlEdits.remove(TEXT, tag("Fire", 1))));
        // A comment behind the tag must not move to the line before
        assertEquals(TEXT.replace("<Max_Speed> 2.0 </Max_Speed>", ""), with(XmlEdits.remove(TEXT, tag("Max_Speed", 0))));
        assertEquals(TEXT.replace("'B' />", "'B' >\n\t\t<Mass>1</Mass>\n\t</SpaceUnit>"),
                XmlEdits.apply(TEXT, XmlEdits.addTags(TEXT, object("B"), List.of(new Tag("Mass", "1")))));
    }

    @Test
    void namesAndTypesChange() {
        assertEquals(TEXT.replace("'B'", "'C'"), with(XmlEdits.rename(TEXT, object("B"), "C")));
        assertEquals(TEXT.replace("<SpaceUnit Name=\"A\">", "<GroundVehicle Name=\"A\">")
                .replace("\t</SpaceUnit>", "\t</GroundVehicle>"),
                XmlEdits.apply(TEXT, XmlEdits.changeTag(TEXT, object("A"), "GroundVehicle")));
    }

    @Test
    void objectsAreAppended() {
        assertEquals(TEXT.replace("</Units>", "\n\t<HardPoint Name=\"H\">\n\t\t<Type>X</Type>\n\t</HardPoint>\n</Units>"),
                with(XmlEdits.addObject(TEXT, XmlEdits.object("HardPoint", "H", List.of(new Tag("Type", "X")), "\t"))));
    }
}
