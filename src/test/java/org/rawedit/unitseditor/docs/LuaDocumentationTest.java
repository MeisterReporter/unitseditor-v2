package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.docs.core.Completion;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuaDocumentationTest {

    private final LuaDocumentation lua = new LuaDocumentation();

    private String type(String text) {
        return new LuaTypes(DocsService.getInstance(), text).typeBefore(text.length() - 1);
    }

    private List<Completion> complete(String text) {
        int pos = text.indexOf('^');
        return lua.complete(text.replace("^", ""), pos);
    }

    private List<String> labels(String text) {
        return complete(text).stream().map(Completion::label).toList();
    }

    private String describe(String text) {
        int pos = text.indexOf('^');
        List<DocumentationEntry> entries = lua.describe(text.replace("^", ""), pos, null);
        return entries.isEmpty() ? null : entries.getFirst().name();
    }

    @Test
    void typesOfExpressions() {
        assertEquals("GameObject", type("Object."));
        assertEquals("PlayerObject", type("Find_Player(\"Empire\")."));
        assertEquals("PlayerObject", type("Object.Get_Owner()."));
        assertEquals("FogOfWar", type("FogOfWar."));
        assertEquals("GameObject", type("Spawn_Unit(a, b, c)[1]."));
        assertNull(type("something_unknown."));
        assertNull(type("."));
    }

    @Test
    void typesOfVariables() {
        assertEquals("PlayerObject", type("local p = Find_Player(\"Empire\")\nif p."));
        assertEquals("GameObject", type("units = Find_All_Objects_Of_Type(\"X\")\nfor i, u in pairs(units) do u."));
        assertEquals("GameObject", type("local a, b = Object.Get_Owner(), Object\nb."));
        assertEquals("GameObject", type("function f() return Object end\nx = f()\nx."));
        assertEquals("PlayerObject", type("a = Object\na = a.Get_Owner()\na."));
        assertEquals("GameObject", type("function MainForce_Unit_Damaged(tf, unit, attacker, deliberate)\nunit."));
        assertEquals("TaskForce", type("TaskForce = { { \"MainForce\", \"Fighter = 1\" } }\nMainForce."));
        assertEquals("boolean", type("a = Object.Get_Owner() == b\na."));
    }

    @Test
    void circularAssignmentsEnd() {
        assertNull(type("a = b\nb = a\na."));
        assertNull(type("function f() return g() end function g() return f() end x = f() x."));
    }

    @Test
    void completesMethods() {
        List<String> methods = labels("local p = Find_Player(\"Empire\")\np.Get_^");
        assertTrue(methods.contains("Get_Credits"));
        assertFalse(methods.contains("Get_Hull"));
        Completion completion = complete("Object.Get_Own^").getFirst();
        assertEquals("Get_Owner()", completion.insert());
        assertEquals("Get_Owner", complete("Object.Get_Own^()").getFirst().insert());
    }

    @Test
    void completesGlobalsAndOwnNames() {
        assertTrue(labels("Find_Pl^").contains("Find_Player"));
        assertEquals("my_unit", labels("local my_unit = Object\nmy_^").getFirst());
        assertTrue(labels("-- Find_Pl^").isEmpty());
        assertTrue(labels("x = \"Find_Pl^\"").isEmpty());
        assertTrue(labels("x = 12^").isEmpty());
    }

    @Test
    void describesFunctionsAndMethods() {
        assertEquals("Find_Player", describe("Find_Pl^ayer(\"Empire\")"));
        assertEquals("PlayerObject.Get_Credits", describe("Find_Player(\"Empire\").Get_Cr^edits()"));
        assertNull(describe("-- Find_Pl^ayer"));
        assertNull(describe("lo^cal x = 1"));
    }

    @Test
    void findsCommentsAboveDefinitions() {
        List<DocumentationEntry> entries = lua.indexText("""
                -------------------------
                -- Moves the fleet home.
                -------------------------
                function Go_Home(fleet)
                end

                -- How often it was called
                local count = 0
                --[[ Several
                lines ]]
                My.Table.func = function(a)
                --""", new File("a.lua"));
        assertEquals(List.of("Go_Home", "count", "My.Table.func"),
                entries.stream().map(DocumentationEntry::name).toList());
        assertEquals("Moves the fleet home.", entries.getFirst().doc());
        assertEquals("Several\n\nlines", entries.getLast().doc());
    }

    @Test
    void reindexingReplacesEntries() throws Exception {
        File file = File.createTempFile("docs", ".lua");
        try {
            java.nio.file.Files.writeString(file.toPath(), "-- One\nfunction A() end\n-- Two\nfunction B() end");
            lua.indexFiles(List.of(file));
            lua.indexFiles(List.of(file));
            assertEquals(2, lua.getIndexSize());
            java.nio.file.Files.writeString(file.toPath(), "-- Three\nfunction A() end");
            lua.indexFiles(List.of(file));
            assertEquals(1, lua.getIndexSize());
            assertEquals("Three", lua.find("A", LuaDocumentation.KEY_FUNCTION).getFirst().doc());
        } finally {
            file.delete();
        }
        lua.indexFiles(List.of(file));
        assertEquals(0, lua.getIndexSize(), "entries of deleted files disappear");
    }
}
