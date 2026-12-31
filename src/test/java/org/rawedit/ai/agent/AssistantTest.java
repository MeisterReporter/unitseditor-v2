package org.rawedit.ai.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AssistantTest {

    @Test
    void recognisesTheLanguageOfARequest() {
        assertEquals("German", Assistant.languageOf("Setze Planet_Icon_Scale von Rebel auf 12.0"));
        assertEquals("German", Assistant.languageOf("Was bewirkt Tactical_Health?"));
        assertEquals("English", Assistant.languageOf("Set the speed of Hutt_IPV1_Craft to 4"));
        assertEquals("English", Assistant.languageOf("What does Tactical_Health do?"));
        assertEquals("English", Assistant.languageOf("What was the old name?"));
        assertEquals("the language of the request", Assistant.languageOf("Quelle est la vitesse ?"));
    }
}
