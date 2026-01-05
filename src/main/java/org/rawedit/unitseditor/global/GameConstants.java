package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;

public class GameConstants {

	private static final Logger log = Logger.getClientInstance();

	public static final String GAMECONSTANTS = "Gameconstants.xml";

	private Document gameConstantsXML;
	private static DATypeData dATypeData;
	private OldSettings settings;

	public GameConstants(OldSettings settings) {
		if(settings != null) {
			this.settings = settings;
			File gameConstants = new File(settings.workspacePath + "/xml/" + GAMECONSTANTS);
			if(gameConstants.exists()) {
				try {
					DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
					gameConstantsXML = documentBuilder.parse(gameConstants);
				}catch(Exception e) {
					log.error(e);
					return;
				}
				load();
			}else {
				log.error("File not found Exception");
			}
		}
	}

	private void load() {
		dATypeData = new DATypeData(settings, gameConstantsXML);
	}

	public Document getGameConstantsXML() {
		return gameConstantsXML;
	}

	public static DATypeData getDATypeData() {
		return dATypeData;
	}

}
