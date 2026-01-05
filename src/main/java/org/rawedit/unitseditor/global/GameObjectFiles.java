package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;

public class GameObjectFiles {

	private static final Logger log = Logger.getClientInstance();

	private ArrayList<File> gameObjectFiles = new ArrayList<>();
	private ArrayList<String> gameObjectNames = new ArrayList<>();
	private Document gameObjectDataFile;
	private String GAME_OBJECT_CONFIG = "GameObjectFiles";

	public GameObjectFiles(OldSettings settings) {
		File workspaceDir = new File(settings.getWorkspacePath());
		File xmlDir = new File(workspaceDir.getAbsolutePath() + "/xml/");
		File dataFile = new File(xmlDir.getAbsolutePath() + "/" + GAME_OBJECT_CONFIG + ".xml");
		if (dataFile.exists()) {
			try {
				DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
				gameObjectDataFile = documentBuilder.parse(dataFile);
				NodeList files = gameObjectDataFile.getElementsByTagName("File");
				gameObjectNames.clear();
				for (int i = 0; i < files.getLength(); i++) {
					Node file = files.item(i);
					gameObjectNames.add(file.getTextContent());
					gameObjectFiles.add(new File(xmlDir.getAbsoluteFile(), file.getTextContent()));
				}
			} catch (Exception e) {
				log.error(e);
			}
		}
	}

	public ArrayList<File> getGameObjectFiles() {
		return gameObjectFiles;
	}

	public ArrayList<String> getGameObjectNames() {
		return gameObjectNames;
	}

	public Document getGameObjectDataFile() {
		return gameObjectDataFile;
	}

}
