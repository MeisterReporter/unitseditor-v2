package org.rawedit.unitseditor.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectToolsTest {

    @Test
    void calculatesRelativeValues() throws ToolException {
        assertEquals("5.5", ProjectTools.relative("*2", "2.75"));
        assertEquals("300", ProjectTools.relative("/2", "600"));
        assertEquals("330.0", ProjectTools.relative("+10%", "300.0"));
        assertEquals("540", ProjectTools.relative("- 10 %", " 600 "));
        assertEquals("-5", ProjectTools.relative("-5", "600"));
        assertEquals("a*2", ProjectTools.relative("a*2", "600"));
        assertThrows(ToolException.class, () -> ProjectTools.relative("*2", "Yes"));
    }

    @Test
    void findsPassagesThatAreNotCopiedExactly() throws ToolException {
        String text = "<A>\n\t<B>1</B>\n\t<C>2</C>\n</A>\n<D>\n\t<B>1</B>\n</D>";
        int[] exact = ProjectTools.locate(text, "<C>2</C>\n</A>");
        assertEquals("<C>2</C>\n</A>", text.substring(exact[0], exact[1]));
        int[] range = ProjectTools.locate(text, "<B>1</B>\n  <C>2</C>");
        assertEquals("<B>1</B>\n\t<C>2</C>", text.substring(range[0], range[1]));
        range = ProjectTools.locate(text, "2: \t<B>1</B>\n3: \t<C>2</C>");
        assertEquals("<B>1</B>\n\t<C>2</C>", text.substring(range[0], range[1]));
        assertThrows(ToolException.class, () -> ProjectTools.locate(text, "<B>1</B>"));
        assertThrows(ToolException.class, () -> ProjectTools.locate(text, "<E>"));
    }
}
