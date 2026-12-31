package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;

public class GameObjectFiles {

    private static final Logger log = Logger.getClientInstance();

    private static final String GAME_OBJECT_CONFIG = "GameObjectFiles";

    private final ArrayList<File> gameObjectFiles = new ArrayList<>();
    private final ArrayList<String> gameObjectNames = new ArrayList<>();

    private Document gameObjectDataFile;

    public GameObjectFiles(String workspace) {
        File workspaceDir = new File(workspace);
        File xmlDir = FileUtil.findSubFile(workspaceDir, "XML");
        File dataFile = Instance.resolve("XML", GAME_OBJECT_CONFIG + ".xml");
        if (dataFile.exists()) {
            try {
                DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                gameObjectDataFile = documentBuilder.parse(org.rawedit.unitseditor.util.file.TextFile.xml(dataFile));
                NodeList files = gameObjectDataFile.getElementsByTagName("File");
                gameObjectNames.clear();
                for (int i = 0; i < files.getLength(); i++) {
                    Node file = files.item(i);
                    gameObjectNames.add(file.getTextContent().trim());
                    gameObjectFiles.add(FileUtil.findSubFile(xmlDir, file.getTextContent()));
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
