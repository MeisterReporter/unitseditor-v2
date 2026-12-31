package org.rawedit.unitseditor.agent;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XmlOutlineTest {

    private static final String TEXT = """
            <?xml version="1.0"?>
            <Units> <!-- <SpaceUnit Name="Commented"> -->
                <SpaceUnit Name="A">
                    <Max_Speed> 2.5 </Max_Speed>
                    <HardPoints>
                        HP_1, <!-- old -->
                        HP_2
                    </HardPoints>
                    <Empty/>
                    <Unclosed>5
                </SpaceUnit>
                <SpaceUnit name = 'B' Note="a > b"><Max_Speed>1</Max_Speed></SpaceUnit>
            </Units>
            """;

    @Test
    void findsObjectsAndTags() {
        XmlOutline outline = XmlOutline.of(TEXT);
        assertEquals(List.of("A", "B"), outline.objects().stream().map(XmlOutline.Element::name).toList());
        XmlOutline.Element a = outline.object("a");
        assertEquals("2.5", a.childrenNamed("max_speed").getFirst().value(TEXT));
        assertEquals("HP_1, HP_2", a.childrenNamed("HardPoints").getFirst().value(TEXT).replaceAll("\\s+", " "));
        assertTrue(a.childrenNamed("Empty").getFirst().selfClosing(TEXT));
        assertEquals("5", a.childrenNamed("Unclosed").getFirst().value(TEXT));
        assertTrue(TEXT.substring(a.start(), a.end()).endsWith("</SpaceUnit>"));
        assertNull(outline.object("Commented"));
        assertEquals(3, XmlOutline.lineOf(TEXT, a.start()));
    }

    @Test
    void matchesNames() {
        List<String> names = List.of("Rebel_X-Wing_Squadron", "Y-Wing_Squadron", "A_Wing", "TIE_Fighter_Squadron",
                "Star_Destroyer", "Star_Destroyer_Hero");
        assertEquals("Rebel_X-Wing_Squadron", NameMatcher.match("x-wing squadron", names).match());
        assertEquals("Star_Destroyer", NameMatcher.match("star destroyer", names).match());
        assertEquals("TIE_Fighter_Squadron", NameMatcher.match("TieFighterSquadron", names).match());
        assertNull(NameMatcher.match("wing", names).match());
        assertTrue(NameMatcher.match("death star", names).suggestions().contains("Star_Destroyer"));
    }

    @Test
    void repairsArguments() throws Exception {
        AgentTool tool = new AgentTool("t", AgentTool.Effect.READ, "").required("path", AgentTool.Type.STRING, "file")
                .optional("line", AgentTool.Type.INTEGER, 1, "").optional("kind", AgentTool.Type.STRING, "any", "",
                        "any", "Unit");
        AgentTool.Arguments a = tool.prepare(new JSONObject().put("Path", "x").put("line", "12").put("kind", "unit"));
        assertEquals("x 12 Unit", a.text("path") + " " + a.number("line") + " " + a.text("kind"));
        assertEquals("y", tool.prepare(new JSONObject().put("file_name", "y")).text("path"));
        assertThrows(ToolException.class, () -> tool.prepare(new JSONObject()));
    }
}
