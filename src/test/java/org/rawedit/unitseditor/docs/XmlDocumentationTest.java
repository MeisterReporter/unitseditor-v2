package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.docs.core.Completion;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlDocumentationTest {

    private final XmlDocumentation xml = new XmlDocumentation();

    /**
     * Suggestions at the position of the {@code ^} character.
     */
    private List<Completion> complete(String text) {
        int pos = text.indexOf('^');
        return xml.complete(text.replace("^", ""), pos);
    }

    private List<String> labels(String text) {
        return complete(text).stream().map(Completion::label).toList();
    }

    private String describe(String text) {
        int pos = text.indexOf('^');
        List<DocumentationEntry> entries = xml.describe(text.replace("^", ""), pos, null);
        return entries.isEmpty() ? null : entries.getFirst().name() + "\n" + entries.getFirst().doc();
    }

    @Test
    void completesTagsOfTheContext() {
        List<String> names = labels("<SpaceUnits><SpaceUnit Name=\"A\"><Max_Sp^\n<Tactical_Health>5</Tactical_Health>"
                + "</SpaceUnit></SpaceUnits>");
        assertEquals("Max_Speed", names.getFirst());
        assertFalse(labels("<HardPoints><HardPoint Name=\"A\"><^").contains("Max_Speed"));
        assertTrue(labels("<HardPoints><HardPoint Name=\"A\"><^").contains("Fire_Bone_A"));
    }

    @Test
    void insertsTheEndTagAndKeepsAnExistingBracket() {
        Completion open = complete("<A><SpaceUnit Name=\"A\"><Max_Spe^\n").getFirst();
        assertEquals("Max_Speed></Max_Speed>", open.insert());
        assertEquals("Max_Speed>".length(), open.caret());
        assertEquals("Max_Speed", complete("<A><SpaceUnit Name=\"A\"><Max_Spe^>").getFirst().insert());
    }

    @Test
    void completesEndTag() {
        Completion end = complete("<A><SpaceUnit Name=\"A\"><Max_Speed>3</^").getFirst();
        assertEquals("Max_Speed>", end.insert());
    }

    @Test
    void completesValues() {
        assertEquals(List.of("Yes", "No"),
                labels("<A><SpaceUnit Name=\"A\"><Victory_Relevant>^</Victory_Relevant>"));
        assertTrue(labels("<HardPoints><HardPoint Name=\"A\"><Type>engine^</Type>").contains("HARD_POINT_ENGINE"));
        List<String> behaviors = labels(
                "<A><SpaceUnit Name=\"A\"><SpaceBehavior>SHIELDED, ^</SpaceBehavior></SpaceUnit>");
        assertTrue(behaviors.contains("POWERED"));
        assertFalse(behaviors.contains("SHIELDED"), "already in the list");
    }

    @Test
    void completesNamesOfTheProject() {
        xml.setProjectNames(tag -> List.of("X-Wing", "Y-Wing"));
        assertEquals(List.of("X-Wing"),
                labels("<A><SpaceUnit Name=\"A\"><Variant_Of_Existing_Type>x-^</Variant_Of_Existing_Type>"));
    }

    @Test
    void describesTagInItsContext() {
        assertTrue(describe("<HardPoints><HardPoint Name=\"A\"><Ty^pe>X</Type>").contains("hard point"));
        assertTrue(describe("<A><SpaceUnit Name=\"A\"><Max_Speed>3</Max^_Speed>").startsWith("Max_Speed"));
        assertTrue(describe("<HardPoints><HardPoint Name=\"A\"><Type>HARD_POINT_ENG^INE</Type>")
                .startsWith("HARD_POINT_ENGINE"));
        assertEquals(null, describe("<A><!-- Max^_Speed -->"));
        assertEquals(null, describe("^"));
    }

    @Test
    void findsCommentsAboveNamedElements() {
        List<DocumentationEntry> entries = xml.indexText("""
                <Units>
                    <!-- The best ship
                         of the fleet. -->
                    <SpaceUnit Name="Best_Ship">
                        <!-- not a name -->
                        <Max_Speed>3</Max_Speed>
                    </SpaceUnit>
                    <!-- ********** -->
                    <SpaceUnit Name="Other"/>
                </Units>""", new File("Units.xml"));
        assertEquals(1, entries.size());
        assertEquals("Best_Ship", entries.getFirst().name());
        assertEquals("The best ship\nof the fleet.", entries.getFirst().doc());
        assertEquals(4, entries.getFirst().line());
    }
}
