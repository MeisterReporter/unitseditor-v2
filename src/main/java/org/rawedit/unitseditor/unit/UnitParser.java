package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.file.TextFile;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class UnitParser {

    private static final Logger log = Logger.getClientInstance();

    private UnitParser() {
    }

    /** Whether one of the objects in an XML file is a unit. */
    public static boolean isUnitFile(File unitPath) {
        try {
            return !units(unitPath).isEmpty();
        } catch (Exception e) {
            log.error("Error while checking %s for units".formatted(unitPath.getName()));
            log.error(e);
        }
        return false;
    }

    private static List<Element> units(File file) throws Exception {
        Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(TextFile.xml(file))
                .getDocumentElement();
        List<Element> result = new ArrayList<>();
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && UnitType.isType(element.getTagName())) result.add(element);
        }
        return result;
    }
}
