package org.rawedit.unitseditor.docs;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DocsServiceTest {

    private final DocsService docs = DocsService.getInstance();

    private String first(String query) {
        List<DocEntry> found = docs.search(query, 5);
        return found.isEmpty() ? null : found.getFirst().qualifiedName();
    }

    @Test
    void contextIsFoundFromThePath() {
        assertEquals("GameObject", docs.contextOf(List.of("SpaceUnits", "SpaceUnit")).id());
        assertEquals("GameObject", docs.contextOf(List.of("Anything", "MyOwnUnit")).id());
        assertEquals("HardPoint", docs.contextOf(List.of("HardPoints", "HardPoint")).id());
        assertEquals("GameConstants", docs.contextOf(List.of("GameConstants")).id());
        assertEquals("UnitAbility",
                docs.contextOf(List.of("SpaceUnits", "SpaceUnit", "Unit_Abilities_Data", "Unit_Ability")).id());
    }

    @Test
    void sameNameMeansDifferentThingsInDifferentContexts() {
        DocEntry hardPoint = docs.lookup("Type", "HardPoint").orElseThrow();
        assertEquals("HardPointType", docs.enumOf(hardPoint, "HardPoint").id());
        DocEntry ability = docs.lookup("Type", "UnitAbility").orElseThrow();
        assertNotEquals("HardPointType", docs.enumOf(ability, "UnitAbility").id());
    }

    @Test
    void namesAreNotCaseSensitive() {
        assertEquals("Max_Speed", docs.lookup("max_speed", "GameObject").orElseThrow().name());
        assertEquals("Max_Speed", docs.get("maxspeed", null).orElseThrow().name());
    }

    @Test
    void enumValuesAreOffered() {
        assertTrue(docs.enumValues("Type", "HardPoint").contains("HARD_POINT_WEAPON_LASER"));
        assertTrue(docs.enumValues("BehaviorType").contains("SHIELDED"));
        assertTrue(docs.enumValues("Max_Speed", "GameObject").isEmpty());
    }

    @Test
    void searchRanksExactThenPrefixThenFuzzyThenDescription() {
        assertEquals("Max_Speed", first("Max_Speed"));
        assertEquals("Max_Speed", first("maxspeed"));
        assertEquals("Max_Speed", first("max sped"));
        assertEquals("Tactical_Health", first("Tactical_Helth"));
        assertEquals("Max_Speed", first("how do I change the speed of a ship"));
        assertEquals("GameObject.Move_To", first("GameObject.Move_To"));
        assertEquals("XML/GameObjectFiles.xml", first("GameObjectFiles.xml"));
        assertTrue(docs.search("", 5).isEmpty());
        assertTrue(docs.search("qzxwvkjq", 5).isEmpty());
        assertEquals(3, docs.search("speed", 3).size());
    }

    @Test
    void eawAdvancedEntriesAreMarked() {
        DocEntry entry = docs.get("Light_Source_Name", null).orElseThrow();
        assertTrue(entry.isEawAdvancedOnly());
        assertTrue(docs.toCompactText(entry).contains("EAW Advanced only"));
        assertTrue(docs.toMarkdown(entry, null).contains("EAW Advanced only"));
        assertFalse(docs.get("Max_Speed", null).orElseThrow().isEawAdvancedOnly());
    }

    @Test
    void luaMethodsBelongToTheirClass() {
        assertEquals("number", docs.lookupMethod("PlayerObject", "Get_Credits").orElseThrow().returns());
        assertTrue(docs.lookupMethod("GameObject", "Get_Credits").isEmpty());
        // An event is written with the name of the task force
        assertEquals("Unit_Damaged", docs.lookupLua("MainForce_Unit_Damaged").orElseThrow().name());
    }

    @Test
    void compactTextIsShort() {
        for (DocEntry entry : docs.entries()) {
            String text = docs.toCompactText(entry);
            assertFalse(text.isBlank(), entry::toString);
            assertTrue(text.length() <= 700, () -> entry + ": " + text.length());
        }
        double average = docs.entries().stream().mapToInt(e -> docs.toCompactText(e).length()).average().orElseThrow();
        assertTrue(average < 460, "Average length " + average);
    }

    @Test
    void everyEntryHasMarkdownAndCertainty() {
        for (DocEntry entry : docs.entries()) {
            assertFalse(docs.toMarkdown(entry, entry.mainContext()).isBlank());
            assertTrue(entry.certainty() != null, entry::toString);
        }
    }

    @Test
    void textsContainNoInternalRemarks() throws IOException {
        // The rules are not published, see tools/docs/README.md
        Path rules = Path.of("tools", "docs", "private", "source-rules.json");
        assumeTrue(Files.exists(rules), "The rules of the generator are missing");
        Pattern forbidden = Pattern.compile(JsonParser.parseString(Files.readString(rules)).getAsJsonObject()
                .get("forbidden").getAsString(), Pattern.CASE_INSENSITIVE);
        for (String name : List.of("xml-tags.json", "enums.json", "contexts.json", "lua-api.json", "files.json")) {
            try (InputStream in = DocsService.class.getResourceAsStream("/org/rawedit/unitseditor/docs/" + name)) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                var matcher = forbidden.matcher(text);
                assertFalse(matcher.find(), () -> name + ": " + text.substring(Math.max(0, matcher.start() - 60),
                        matcher.end() + 20));
            }
        }
    }

    @Test
    void loadsQuickly() {
        // The first run also loads the classes, so the best of several is what the files cost
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            long start = System.nanoTime();
            assertFalse(DocsLoader.load().tags().isEmpty());
            best = Math.min(best, System.nanoTime() - start);
        }
        assertTrue(best < 200_000_000L, "Loading took " + best / 1_000_000 + " ms");
    }
}
