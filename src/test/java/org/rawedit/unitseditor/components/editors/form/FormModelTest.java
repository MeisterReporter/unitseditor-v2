package org.rawedit.unitseditor.components.editors.form;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormModelTest {

    private static final String TEXT = """
            <?xml version="1.0"?>
            <Units>
            \t<SpaceUnit Name="Base">
            \t\t<Text_ID>TEXT_UNIT_BASE</Text_ID>
            \t\t<Max_Speed> 2.0 </Max_Speed>
            \t\t<Affiliation>Rebel, Empire</Affiliation>
            \t\t<Is_Escort>Yes</Is_Escort>
            \t\t<CategoryMask> Capital | AntiFrigate </CategoryMask>
            \t\t<Space_Model_Name>Ship.ALO</Space_Model_Name>
            \t\t<Icon_Name>i_ship.tga</Icon_Name>
            \t\t<Ship_Class>capital</Ship_Class>
            \t\t<Encyclopedia_Text>TEXT_A TEXT_B</Encyclopedia_Text>
            \t\t<Starting_Spawned_Units_Tech_0>A, 2</Starting_Spawned_Units_Tech_0>
            \t\t<Starting_Spawned_Units_Tech_0>B, 1</Starting_Spawned_Units_Tech_0>
            \t\t<My_Own_Tag>hello</My_Own_Tag>
            \t\t<Unit_Abilities_Data SubObjectList="Yes">
            \t\t\t<Unit_Ability>
            \t\t\t\t<Type>TRACTOR_BEAM</Type>
            \t\t\t</Unit_Ability>
            \t\t</Unit_Abilities_Data>
            \t</SpaceUnit>
            \t<SpaceUnit Name="Child">
            \t\t<Variant_Of_Existing_Type>base</Variant_Of_Existing_Type>
            \t\t<Max_Speed>3</Max_Speed>
            \t</SpaceUnit>
            </Units>
            """;

    private static final DocsService DOCS = DocsService.getInstance();

    private static List<Element> objects(String... names) {
        XmlOutline outline = XmlOutline.of(TEXT);
        return Arrays.stream(names).map(outline::object).toList();
    }

    private static FormModel model(Map<Place, String> added, String... names) {
        List<Element> objects = objects(names);
        XmlOutline outline = XmlOutline.of(TEXT);
        Map<String, Inheritance.Value> inherited = Inheritance.of(TEXT, objects.getFirst(), name -> {
            Element object = outline.object(name);
            return object == null ? null : new Inheritance.Source(TEXT, object);
        });
        return FormModel.of(DOCS, new FormModel.Input(TEXT, "Units", objects, inherited, false, added,
                new TagValidator(DOCS, TagValidator.Target.ORIGINAL).validate(TEXT)));
    }

    private static Field field(FormModel model, String tag, int index) {
        return model.fields().stream().filter(f -> f.place().equals(Place.OBJECT.child(tag, index))).findFirst()
                .orElseThrow();
    }

    private static Field field(FormModel model, String tag) {
        return field(model, tag, 0);
    }

    @Test
    void controlsFollowTheDocumentation() {
        FormModel model = model(Map.of(), "Base");
        assertEquals("GameObject", model.context());
        assertEquals(FieldKind.TEXT_KEY, field(model, "Text_ID").kind());
        assertEquals(FieldKind.NUMBER, field(model, "Max_Speed").kind());
        assertEquals("2.0", field(model, "Max_Speed").value());
        assertEquals(FieldKind.LIST, field(model, "Affiliation").kind());
        assertEquals(FieldKind.BOOL, field(model, "Is_Escort").kind());
        assertEquals(FieldKind.LIST, field(model, "CategoryMask").kind());
        assertEquals(FieldKind.MODEL, field(model, "Space_Model_Name").kind());
        assertEquals(FieldKind.TEXTURE, field(model, "Icon_Name").kind());
        assertEquals(FieldKind.CHOICE, field(model, "Ship_Class").kind());
        assertEquals(FieldKind.TEXT_KEYS, field(model, "Encyclopedia_Text").kind());
        assertEquals(FieldKind.TEXT, field(model, "Starting_Spawned_Units_Tech_0").kind());
        assertEquals(FieldKind.TEXT, field(model, "My_Own_Tag").kind());
        assertNull(field(model, "My_Own_Tag").doc());
        assertFalse(field(model, "My_Own_Tag").findings().isEmpty());
        assertTrue(field(model, "Max_Speed").findings().isEmpty());
    }

    @Test
    void nothingIsLeftOut() {
        FormModel model = model(Map.of(), "Base");
        assertEquals(13, model.fields().stream().filter(Field::set).count());
        assertEquals("B, 1", field(model, "Starting_Spawned_Units_Tech_0", 1).value());
        // Important tags are offered, and what the user asked for
        assertFalse(field(model, "Build_Cost_Credits").set());
        Place added = Place.OBJECT.child("Is_Named_Hero", 0);
        Field hero = field(model(Map.of(added, "Is_Named_Hero"), "Base"), "Is_Named_Hero");
        assertFalse(hero.set());
        assertEquals("Is_Named_Hero", hero.tag());
    }

    @Test
    void blocksHaveFieldsOfTheirOwn() {
        Field block = field(model(Map.of(), "Base"), "Unit_Abilities_Data");
        assertEquals(FieldKind.BLOCK, block.kind());
        Field ability = block.children().getFirst();
        Field type = ability.children().getFirst();
        assertEquals("TRACTOR_BEAM", type.value());
        assertEquals("AbilityType", type.values().id());
        assertEquals(TEXT.replace(">TRACTOR_BEAM<", ">DEPLOY<"), XmlEdits.apply(TEXT,
                FormModel.set(TEXT, objects("Base"), type.place(), type.tag(), "DEPLOY")));
        assertEquals(TEXT.replace("</Type>\n", "</Type>\n\t\t\t\t<Recharge_Seconds>5</Recharge_Seconds>\n"),
                XmlEdits.apply(TEXT, FormModel.set(TEXT, objects("Base"), ability.place()
                        .child("Recharge_Seconds", 0), "Recharge_Seconds", "5")));
    }

    @Test
    void variantsShowWhatTheyInherit() {
        FormModel model = model(Map.of(), "Child");
        assertEquals("base", model.base());
        assertEquals("3", field(model, "Max_Speed").value());
        assertEquals(new Inheritance.Value("Max_Speed", "2.0", "Base"), field(model, "Max_Speed").inherited());
        assertEquals("Rebel, Empire", field(model, "Affiliation").inherited().value());
        assertFalse(field(model, "Affiliation").set());
    }

    @Test
    void severalObjectsAreEditedTogether() {
        FormModel model = model(Map.of(), "Base", "Child");
        assertTrue(field(model, "Max_Speed").mixed());
        assertEquals("", field(model, "Max_Speed").value());
        assertEquals(TEXT.replace(" 2.0 ", " 4 ").replace(">3<", ">4<"), XmlEdits.apply(TEXT, FormModel.set(TEXT,
                objects("Base", "Child"), Place.OBJECT.child("Max_Speed", 0), "Max_Speed", "4")));
        assertEquals(TEXT.replace("\t\t<Max_Speed> 2.0 </Max_Speed>\n", "").replace("\t\t<Max_Speed>3</Max_Speed>\n", ""),
                XmlEdits.apply(TEXT, FormModel.remove(TEXT, objects("Base", "Child"), Place.OBJECT.child("max_speed", 0))));
    }

    @Test
    void theSameValueIsNoChange() {
        FormModel model = model(Map.of(), "Base");
        for (Field field : model.fields()) {
            if (!field.set() || field.kind() == FieldKind.BLOCK) continue;
            assertEquals(TEXT, XmlEdits.apply(TEXT,
                    FormModel.set(TEXT, objects("Base"), field.place(), field.tag(), field.value())));
            if (field.kind().isMultiple()) {
                assertEquals(TEXT, XmlEdits.apply(TEXT, FormModel.setItems(TEXT, objects("Base"), field.place(),
                        field.tag(), XmlEdits.items(field.value()), ", ")));
            }
        }
    }

    @Test
    void addsAnAbility() {
        List<Element> child = List.of(XmlOutline.of(TEXT).object("Child"));
        String text = XmlEdits.apply(TEXT, FormModel.addBlock(TEXT, child, Place.OBJECT, "Unit_Abilities_Data"));
        Element data = XmlOutline.of(text).object("Child").childrenNamed("Unit_Abilities_Data").getFirst();
        assertEquals(1, data.childrenNamed("Unit_Ability").size());
        String second = XmlEdits.apply(text, FormModel.addBlock(text, List.of(XmlOutline.of(text).object("Child")),
                Place.OBJECT.child("Unit_Abilities_Data", 0), "Unit_Ability"));
        data = XmlOutline.of(second).object("Child").childrenNamed("Unit_Abilities_Data").getFirst();
        assertEquals(2, data.childrenNamed("Unit_Ability").size());
        // The other unit is as before
        assertTrue(second.startsWith(TEXT.substring(0, TEXT.indexOf("<SpaceUnit Name=\"Child\">"))));
    }
}
