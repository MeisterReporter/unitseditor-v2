package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Problem;
import org.rawedit.unitseditor.docs.core.Completion;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.references.LuaReferences;
import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceIndex;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Names in XML and Lua: whether they exist, what they stand for and what is suggested.
 */
class ReferenceTest {

    @TempDir
    Path data;
    private ReferenceSource source;

    @BeforeEach
    void createGame() throws IOException {
        Path units = write("XML/SpaceUnits.xml", """
                <SpaceUnits>
                    <!-- A fast fighter -->
                    <SpaceUnit Name="X-Wing"><Text_ID>TEXT_XWING</Text_ID><Max_Speed>5.0</Max_Speed></SpaceUnit>
                    <SpaceUnit Name="Y-Wing"/>
                    <Projectile Name="Proj_Laser"/>
                </SpaceUnits>""");
        Path others = write("XML/Others.xml", """
                <Things><Faction Name="Rebel"/><HardPoint Name="HP_One"/><GroundVehicle Name="X-Tank"/></Things>""");
        write("Art/Models/RV_XWing.alo", "");
        write("Scripts/Library/PGBase.lua", "");
        DATFile texts = new DATFile(true);
        texts.addEntry("TEXT_XWING", "X-Wing Squadron");
        texts.addEntry("TEXT_NONSENSE", "A star of <death>");
        Files.createDirectories(data.resolve("Text"));
        Files.write(data.resolve("Text/MasterTextFile_English.dat"), texts.getBytes());
        ResourceIndex resources = ResourceIndex.build(List.of(new DataTier("Game", DataTier.Kind.FOC, data.toFile())),
                false);
        IdentifierIndex names = new IdentifierIndex(f -> List.of());
        names.indexBase(List.of(units.toFile(), others.toFile()));
        source = new ReferenceSource(resources, names, () -> null, () -> null);
    }

    private Path write(String path, String text) throws IOException {
        Files.createDirectories(data.resolve(path).getParent());
        return Files.writeString(data.resolve(path), text);
    }

    private static String unit(String tags) {
        return "<SpaceUnits>\n<SpaceUnit Name=\"New_Unit\">\n" + tags + "\n</SpaceUnit>\n</SpaceUnits>";
    }

    private List<Finding> check(String tags) {
        return new TagValidator(TagValidator.Target.ORIGINAL).withReferences(() -> source).validate(unit(tags)).stream()
                .filter(f -> f.problem() == Problem.MISSING_REFERENCE).toList();
    }

    @Test
    void marksOnlyWhatDoesNotExist() {
        assertTrue(check("<Text_ID>text_xwing</Text_ID><Space_Model_Name>rv_xwing.ALO</Space_Model_Name>"
                + "<Variant_Of_Existing_Type>x-wing</Variant_Of_Existing_Type><Affiliation>Rebel</Affiliation>").isEmpty());
        String tags = "<Variant_Of_Existing_Type>X-Wng</Variant_Of_Existing_Type>";
        Finding finding = check(tags).getFirst();
        assertEquals("X-Wing", finding.suggestion());
        assertEquals(RefKind.OBJECT, finding.reference());
        assertEquals("X-Wng", unit(tags).substring(finding.offset(), finding.offset() + finding.length()));
        assertTrue(check("<Variant_Of_Existing_Type>New_Unit</Variant_Of_Existing_Type>").isEmpty(),
                "a new object is known before it is saved");
    }

    @Test
    void findsPlacesInListsWithComments() {
        String tags = "<HardPoints>\n HP_One, <!-- HP_Old, -->\n HP_Two\n</HardPoints>";
        List<Finding> findings = check(tags);
        assertEquals(1, findings.size());
        Finding f = findings.getFirst();
        assertEquals("HP_Two", unit(tags).substring(f.offset(), f.offset() + f.length()));
    }

    @Test
    void describesTheContentOfAName() {
        XmlDocumentation xml = new XmlDocumentation(() -> source);
        String text = unit("<Text_ID>TEXT_NONSENSE</Text_ID><Variant_Of_Existing_Type>X-Wing</Variant_Of_Existing_Type>"
                + "<HardPoints>HP_Two</HardPoints>");
        String shown = xml.describe(text, text.indexOf("NONSENSE"), null).getFirst().doc();
        assertTrue(shown.contains("A star of &lt;death>"), shown);
        String object = xml.describe(text, text.indexOf("X-Wing"), null).getFirst().doc();
        assertTrue(object.contains("X-Wing Squadron") && object.contains("<Max_Speed>5.0</Max_Speed>"), object);
        assertEquals(1, xml.describe(text, text.indexOf("HP_Two"), null).size(), "says that it does not exist");
    }

    @Test
    void suggestsNamesOfTheRightKind() {
        XmlDocumentation xml = new XmlDocumentation(() -> source);
        assertEquals(List.of("X-Wing", "X-Tank"), labels(xml, "<Variant_Of_Existing_Type>x|</Variant_Of_Existing_Type>"),
                "the same type comes first");
        assertEquals(List.of("HP_One"), labels(xml, "<HardPoints>|</HardPoints>"));
        assertEquals(List.of("TEXT_XWING"), labels(xml, "<Text_ID>squad|</Text_ID>"), "texts are found by content");
        assertEquals(List.of("RV_XWing.alo"), labels(xml, "<Space_Model_Name>|</Space_Model_Name>"));
    }

    private static List<String> labels(XmlDocumentation xml, String tags) {
        String text = unit(tags);
        int caret = text.indexOf('|');
        return xml.complete(text.replace("|", ""), caret).stream().map(Completion::label).toList();
    }

    @Test
    void checksNamesInScripts() {
        String lua = """
                require("PGBase")
                -- Find_Player("Nobody")
                p = Find_Player("Rebel")
                SpawnList({"X-Wing", "Z-Wing"}, marker, p, true, true)
                Find_Object_Type("X-" .. name)
                Find_All_Objects_Of_Type("Fighter | Bomber")
                hero:Take_Damage(100, "HP_None")
                """;
        List<Finding> findings = new TagValidator(TagValidator.Target.ORIGINAL).withReferences(() -> source)
                .validateLua(lua);
        assertEquals(List.of("Z-Wing", "HP_None"), findings.stream().map(Finding::value).toList());
        assertEquals(lua.indexOf("Z-Wing"), findings.getFirst().offset());
        assertNull(LuaReferences.at(lua, lua.indexOf("Nobody")));
        LuaDocumentation docs = new LuaDocumentation(() -> source);
        assertFalse(docs.describe(lua, lua.indexOf("Rebel"), null).isEmpty());
        String open = "p = Find_Player(\"re";
        assertEquals("Rebel", docs.complete(open, open.length()).getFirst().label());
    }

    @Test
    void linksLeadToEntries() {
        DocsService docs = DocsService.getInstance();
        DocEntry thrust = docs.find("Max_Thrust", "GameObject").orElseThrow();
        String text = docs.toLinkedMarkdown(thrust, "GameObject");
        assertTrue(text.contains("[`OverrideAcceleration`](ue:doc/GameObject%2FOverrideAcceleration)"), text);
        assertEquals(new DocLinks.Target.Entry("GameObject/OverrideAcceleration"),
                DocLinks.parse("ue:doc/GameObject%2FOverrideAcceleration"));
        assertFalse(docs.toMarkdown(thrust, "GameObject").contains("ue:doc"), "models get no links");
    }
}
