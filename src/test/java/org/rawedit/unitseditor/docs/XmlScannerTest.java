package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.data.XmlContext;
import org.rawedit.unitseditor.docs.XmlScanner.Place;
import org.rawedit.unitseditor.util.EditorUtil;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class XmlScannerTest {

    private static final String XML = "<!-- first -->\n<A><B Name=\"x > y\"><C>1, 2</C><D/></B><!-- <E> --></A>";

    private static Place place(String text) {
        int pos = text.indexOf('^');
        return XmlScanner.locate(text.replace("^", ""), pos).place();
    }

    @Test
    void scansElementsWithPathAndValue() {
        List<String> found = new ArrayList<>();
        XmlScanner.scan(XML, e -> found.add(String.join("/", e.path()) + "/" + e.name() + "=" + (e.hasChildren()
                ? "" : e.value())));
        found.sort(null);
        assertEquals(List.of("/A=", "A/B/C=1, 2", "A/B/D=", "A/B="), found);
    }

    @Test
    void locatesPositions() {
        assertEquals(Place.TAG_NAME, place("<A><Max_^Sp"));
        assertEquals(Place.TAG_NAME, place("<A><^"));
        assertEquals(Place.CLOSING_TAG, place("<A></^"));
        assertEquals(Place.ATTRIBUTE_NAME, place("<A Na^me=\"x\">"));
        assertEquals(Place.ATTRIBUTE_VALUE, place("<A Name=\"x^\">"));
        assertEquals(Place.TEXT, place("<A>va^lue</A>"));
        assertEquals(Place.COMMENT, place("<A><!-- va^lue --></A>"));
        for (int i = -1; i <= XML.length() + 1; i++) XmlScanner.locate(XML, i);
    }

    @Test
    void editorUtilFindsWordsAndTags() {
        int value = XML.indexOf("1, 2");
        assertEquals("2", EditorUtil.getXmlWordAtPosition(XML, value + 3));
        assertEquals("", EditorUtil.getXmlWordAtPosition("", 0));
        assertEquals("abc", EditorUtil.getLuaWordAtPosition("x.abc", 5));
        Object[] tag = EditorUtil.findOuterTag(XML, value);
        assertEquals("C", tag[0]);
        assertArrayEquals(new int[]{XML.indexOf("<C>"), XML.indexOf("</C>") + 4}, (int[]) tag[1]);
        assertEquals("B", EditorUtil.findOuterTag(XML, XML.indexOf("x >"))[0]);
        assertNull(EditorUtil.findOuterTag(XML, 3)[0]);
        assertEquals(XmlContext.ATTRIBUTE, EditorUtil.detectXMLContext(XML, XML.indexOf("x >") + 1));
        assertEquals(XmlContext.TAG, EditorUtil.detectXMLContext(XML, value));
        assertEquals(XmlContext.TEXT, EditorUtil.detectXMLContext(XML, XML.indexOf("Name")));
    }
}
