package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.file.TextFile;

import org.rawedit.unitseditor.agent.XmlOutline;
import java.io.IOException;
import java.io.File;

public final class UnitParser {

    private static final Logger log = Logger.getClientInstance();

    private UnitParser() {
    }

    /** Whether one of the objects in an XML file is a unit. Also works if the file has mistakes. */
    public static boolean isUnitFile(File unitPath) {
        try {
            return XmlOutline.of(TextFile.read(unitPath).text()).objects().stream()
                    .anyMatch(object -> UnitType.isType(object.tag()));
        } catch (IOException e) {
            log.error("Error while checking %s for units".formatted(unitPath.getName()));
            log.error(e);
            return false;
        }
    }
}
