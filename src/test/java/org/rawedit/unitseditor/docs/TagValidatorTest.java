package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Problem;
import org.rawedit.unitseditor.docs.TagValidator.Target;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagValidatorTest {

    private static String unit(String content) {
        return "<SpaceUnits><SpaceUnit Name=\"A\">" + content + "</SpaceUnit></SpaceUnits>";
    }

    private static List<Finding> check(String content) {
        return new TagValidator(Target.ORIGINAL).validate(unit(content));
    }

    @Test
    void correctValuesPass() {
        assertEquals(List.of(), check("<Max_Speed>3.5f</Max_Speed><Victory_Relevant> yes </Victory_Relevant>"
                + "<SpaceBehavior>SHIELDED, POWERED</SpaceBehavior><Tactical_Health></Tactical_Health>"));
    }

    @Test
    void unknownTagHasSuggestion() {
        Finding finding = check("<Max_Sped>3</Max_Sped>").getFirst();
        assertEquals(Problem.UNKNOWN_TAG, finding.problem());
        assertEquals("Max_Speed", finding.suggestion());
        assertEquals(unit("<Max_Sped>3</Max_Sped>").indexOf("Max_Sped"), finding.offset());
    }

    @Test
    void wrongPlaceTypeAndValue() {
        assertEquals(Problem.OTHER_CONTEXT, check("<Fire_Bone_A>B</Fire_Bone_A>").getFirst().problem());
        assertEquals(Problem.WRONG_TYPE, check("<Max_Speed>fast</Max_Speed>").getFirst().problem());
        Finding value = check("<SpaceBehavior>POWERED, SHIELDD</SpaceBehavior>").getFirst();
        assertEquals(Problem.UNKNOWN_VALUE, value.problem());
        assertEquals("SHIELDD", value.value());
        assertEquals("SHIELDED", value.suggestion());
    }

    @Test
    void eawAdvancedTagsDependOnTheTarget() {
        String xml = unit("<Light_Source_Name>L</Light_Source_Name><SpaceBehavior>LIGHT_SOURCE</SpaceBehavior>");
        List<Finding> original = new TagValidator(Target.ORIGINAL).validate(xml);
        assertEquals(List.of(Problem.EAW_ADVANCED_ONLY, Problem.EAW_ADVANCED_ONLY),
                original.stream().map(Finding::problem).toList());
        assertEquals(List.of(), new TagValidator(Target.EAW_ADVANCED).validate(xml));
    }

    @Test
    void openEnumsNeedTheNamesOfTheProject() {
        String xml = unit("<CategoryMask>Frigatte</CategoryMask>");
        assertEquals(List.of(), new TagValidator(Target.ORIGINAL).validate(xml));
        String id = DocsService.getInstance().lookup("CategoryMask", "GameObject").orElseThrow()
                .enumId("GameObject");
        List<Finding> findings = new TagValidator(Target.ORIGINAL).withValues(id, List.of("Frigate", "Fighter"))
                .validate(xml);
        assertEquals(1, findings.size());
        assertEquals("frigate", findings.getFirst().suggestion().toLowerCase(Locale.ROOT));
    }

    @Test
    void parsedElementGivesTheSameFindings() throws Exception {
        String xml = unit("<Max_Sped>3</Max_Sped><Max_Speed>fast</Max_Speed>");
        var document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        TagValidator validator = new TagValidator(Target.ORIGINAL);
        assertEquals(validator.validate(xml).stream().map(Finding::problem).toList(),
                validator.validate(document.getDocumentElement()).stream().map(Finding::problem).toList());
        assertEquals(2, validator.validate((org.w3c.dom.Element) document.getDocumentElement().getFirstChild()).size());
    }

    @Test
    void messagesExistInBothLanguages() {
        for (Locale locale : List.of(Locale.US, Locale.GERMANY)) {
            ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs", locale);
            for (Finding finding : check("<Max_Sped>3</Max_Sped><Max_Speed>fast</Max_Speed><Fire_Bone_A>B</Fire_Bone_A>"
                    + "<SpaceBehavior>SHIELDD, LIGHT_SOURCE</SpaceBehavior>")) {
                String message = finding.message(bundle);
                assertTrue(message.contains(finding.value() == null ? finding.tag() : finding.value()), message);
                assertFalse(message.contains("%"), message);
            }
        }
    }
}
