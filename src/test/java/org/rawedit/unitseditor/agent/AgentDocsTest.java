package org.rawedit.unitseditor.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentDocsTest {

    @Test
    void aTagIsFoundByItsName() {
        String text = AgentDocs.lookup("Max_Speed", "xml");
        assertTrue(text.contains("Max_Speed"), text);
        assertTrue(text.length() < 3000, "short enough for a small model: " + text.length());
    }

    @Test
    void aLuaFunctionIsNotATag() {
        String lua = AgentDocs.lookup("Find_Player", "lua");
        assertTrue(lua.contains("Find_Player"), lua);
        assertFalse(AgentDocs.lookup("Find_Player", "xml").startsWith("Find_Player"));
    }

    @Test
    void aQuestionFindsItsGuide() {
        String text = AgentDocs.lookup("How do I add a torpedo launcher?", "guide");
        assertTrue(text.startsWith("Guide: ") && text.contains("<HardPoint"), text);
        assertTrue(AgentDocs.lookup("emissive lights in EAW Advanced", "guide").contains("Emissive"));
    }

    @Test
    void onlyKnownTagsAreAccepted() {
        assertTrue(AgentDocs.isKnownTag("Max_Speed", "SpaceUnit"));
        assertTrue(AgentDocs.isKnownTag("Fire_Bone_A", "HardPoint"));
        assertFalse(AgentDocs.isKnownTag("Shield_Strength", "SpaceUnit"));
        assertTrue(AgentDocs.tagsOf("SpaceUnit").contains("Shield_Points"));
    }
}
