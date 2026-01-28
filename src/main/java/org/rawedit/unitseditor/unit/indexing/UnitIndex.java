package org.rawedit.unitseditor.unit.indexing;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitscreator.global.Settings;
import org.rawedit.unitscreator.main.UnitsEditor;
import org.rawedit.unitscreator.unit.Unit;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.util.ArrayList;

/**
 * TODO: This class is no longer required
 */
@Deprecated
public class UnitIndex {

    private static final Logger log = Logger.getClientInstance();

    private static UnitIndex instance = null;

    private ArrayList<UnitIndexData> unitIndexData = new ArrayList<>();
    private ArrayList<String> unitIndexNames = new ArrayList<>();

    public UnitIndex() {
        indexUnits();
    }

    public static UnitIndex getInstance() {
        return (instance == null) ? instance = new UnitIndex() : instance;
    }

    private void indexUnits() {
        if (UnitsEditor.gameObjectFiles == null) {
            log.message("GameObjectFile not yet defined");
            return;
        }
        long timeStart = System.currentTimeMillis();
        String workspacePath = Settings.getProperty(Settings.WORKSPACE);
        File workspaceXML = new File(workspacePath + "/xml/");
        if (workspaceXML.exists()) {
            DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = null;
            try {
                builder = builderFactory.newDocumentBuilder();
            } catch (ParserConfigurationException e) {
                log.error(e);
                return;
            }
            ArrayList<File> files = UnitsEditor.gameObjectFiles.getGameObjectFiles();
            for (File file : files) {
                if (!file.isDirectory() && file.exists()
                        && FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("xml")) {
                    try {
                        Document xml = builder.parse(file);
                        Node rootChild = Unit.getRoot(xml);
                        ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
                        for (int index : tagIndex) {
                            int indexInFile = index;
                            int fileIndex = files.indexOf(file);
                            String unitName = "-1";
                            if (rootChild.getChildNodes().item(indexInFile).hasAttributes() &&
                                    rootChild.getChildNodes().item(indexInFile).getAttributes().getNamedItem("Name") != null) {
                                unitName = rootChild.getChildNodes().item(indexInFile).getAttributes().getNamedItem("Name").getTextContent();
                            }
                            String fileName = file.getName();
                            UnitIndexData unitIndex = new UnitIndexData(unitName, fileName, file, indexInFile, fileIndex);
                            unitIndexData.add(unitIndex);
                            unitIndexNames.add(unitName);
                        }
                    } catch (Exception e) {
                        log.error(e);
                    }
                }
            }
        }
        log.message("Time indexingUnits: " + (System.currentTimeMillis() - timeStart) + "ms");
    }

    public ArrayList<String> getUnitIndexNames() {
        return unitIndexNames;
    }

    public void setUnitIndexNames(ArrayList<String> unitIndexNames) {
        this.unitIndexNames = unitIndexNames;
    }

    public UnitIndexData getIndexDataByName(String name) {
        UnitIndexData data = unitIndexData.get(unitIndexNames.indexOf(name));
        if (data.getName().equalsIgnoreCase(name)) {
            return data;
        } else {
            for (UnitIndexData indexData : unitIndexData) {
                if (indexData.getName().equalsIgnoreCase(name)) {
                    return indexData;
                }
            }
        }
        return null;
    }

}
