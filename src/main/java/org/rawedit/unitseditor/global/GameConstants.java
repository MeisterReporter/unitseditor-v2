package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;

public class GameConstants {

    private static final Logger log = Logger.getClientInstance();

    public static final String GAME_CONSTANTS = "Gameconstants.xml";

    private Document gameConstantsXML;
    private static DATypeData dATypeData;

    /**
     * Reads the constants the game would load for the current project.
     */
    public GameConstants() {
        File gameConstants = Instance.resolve("XML", GAME_CONSTANTS);
        if (!gameConstants.isFile()) {
            log.warning("Neither the mod nor an installed game has a GameConstants.xml");
            return;
        }
        try {
            gameConstantsXML = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(org.rawedit.unitseditor.util.file.TextFile.xml(gameConstants));
            load();
        } catch (Exception e) {
            log.error(e);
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

