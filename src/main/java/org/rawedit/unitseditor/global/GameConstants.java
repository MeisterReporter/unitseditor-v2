package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;

public class GameConstants {

    private static final Logger log = Logger.getClientInstance();

    public static final String GAME_CONSTANTS = "Gameconstants.xml";

    private Document gameConstantsXML;
    private static DATypeData dATypeData;

    public GameConstants(String workspace) {
        if (workspace != null) {
            File gameConstants = FileUtil.findSubFile(new File(workspace), "XML", GAME_CONSTANTS);
            if (gameConstants.exists()) {
                try {
                    DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                    gameConstantsXML = documentBuilder.parse(gameConstants);
                } catch (Exception e) {
                    log.error(e);
                    return;
                }
                load();
            } else {
                log.error("GameConstants.xml not found Exception");
            }
        }
    }

    private void load() {
        dATypeData = new DATypeData(gameConstantsXML);
    }

    public Document getGameConstantsXML() {
        return gameConstantsXML;
    }

    public static DATypeData getDATypeData() {
        return dATypeData;
    }

}
