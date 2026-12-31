package org.rawedit.unitseditor.hardpoints;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;

public class HardpointData {

    private static final Logger log = Logger.getClientInstance();

    public static final String HARDPOINT_CONFIG = "HardpointDataFiles";
    public static final String[] REPLACEABLE_HARDPOINTS = {"NAME", "TYPE", "IS_TARGETABLE", "IS_DESTROYABLE",
            "TOOLTIP_TEXT", "HEALTH", "MODEL_TO_ATTACH", "IS_TURRET", "TURRET_REST_ANGLE", "TURRET_ROTATION_OFFSET",
            "TURRET_ROTATE_SPEED", "TURRET_ROTATE_EXTENT_DEGREES", "TURRET_ELEVATE_EXTENT_DEGREES", "TURRET_BONE_NAME",
            "BARREL_BONE_NAME", "FIRE_BONE_A", "FIRE_BONE_B", "FIRE_CONE_WIDTH", "FIRE_CONE_HEIGHT",
            "FIRE_PROJECTILE_TYPE", "FIRE_MIN_RECHARGE_SECONDS", "FIRE_MAX_RECHARGE_SECONDS", "FIRE_PULSE_COUNT",
            "FIRE_PULSE_DELAY_SECONDS", "FIRE_RANGE_DISTANCE", "FIRE_SFXEVENT", "FIRE_CATEGORY_RESTRICTIONS",
            "ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE", "ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING", "FIRE_INACCURACY_DISTANCE"};

    public static final String[] COPYABLE_HARDPOINTS = {"NAME", "TYPE", "IS_TARGETABLE", "IS_DESTROYABLE",
            "TOOLTIP_TEXT", "HEALTH", "MODEL_TO_ATTACH", "IS_TURRET", "TURRET_REST_ANGLE", "TURRET_ROTATION_OFFSET",
            "TURRET_ROTATE_SPEED", "TURRET_ROTATE_EXTENT_DEGREES", "TURRET_ELEVATE_EXTENT_DEGREES", "ATTACHMENT_BONE",
            "COLLISION_MESH", "DAMAGE_DECAL", "DAMAGE_PARTICLES", "TURRET_BONE_NAME", "BARREL_BONE_NAME", "FIRE_BONE_A",
            "FIRE_BONE_B", "FIRE_CONE_WIDTH", "FIRE_CONE_HEIGHT", "FIRE_PROJECTILE_TYPE", "FIRE_MIN_RECHARGE_SECONDS",
            "FIRE_MAX_RECHARGE_SECONDS", "FIRE_PULSE_COUNT", "FIRE_PULSE_DELAY_SECONDS", "FIRE_RANGE_DISTANCE",
            "FIRE_SFXEVENT", "FIRE_CATEGORY_RESTRICTIONS", "ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE",
            "ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING", "FIRE_INACCURACY_DISTANCE"};

    public static final int TYPE_LIST = 0;
    public static final int TYPE_BOOL = 1;
    public static final int TYPE_STRING = 2;
    public static final int TYPE_FILE = 3;
    public static final int TYPE_VECTOR = 4;
    public static final int TYPE_FLOAT = 5;
    public static final int TYPE_INT = 6;
    public static final int TYPE_ARRAY = 7;

    public static final String[] LIST_TAGS = {"TYPE", "FIRE_PROJECTILE_TYPE"};
    public static final String[] BOOLEAN_TAGS = {"IS_TARGETABLE", "IS_DESTROYABLE", "ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE",
            "ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING", "IS_TURRET"};
    public static final String[] STRING_TAGS = {"NAME", "TOOLTIP_TEXT", "ATTACHMENT_BONE", "COLLISION_MESH",
            "DAMAGE_DECAL", "DAMAGE_PARTICLES", "TURRET_BONE_NAME", "BARREL_BONE_NAME", "FIRE_BONE_A", "FIRE_BONE_B",
            "FIRE_SFXEVENT"};
    public static final String[] FILE_TAGS = {"MODEL_TO_ATTACH"};
    public static final String[] VECTOR_TAGS = {"TURRET_REST_ANGLE", "TURRET_ROTATION_OFFSET"};
    public static final String[] FLOAT_TAGS = {"HEALTH", "TURRET_ROTATE_SPEED", "TURRET_ROTATE_EXTENT_DEGREES",
            "TURRET_ELEVATE_EXTENT_DEGREES", "FIRE_CONE_WIDTH", "FIRE_CONE_HEIGHT", "PROJECTILE_DAMAGE",
            "FIRE_MIN_RECHARGE_SECONDS", "FIRE_MAX_RECHARGE_SECONDS", "FIRE_PULSE_DELAY_SECONDS",
            "FIRE_RANGE_DISTANCE"};
    public static final String[] INT_TAGS = {"FIRE_PULSE_COUNT"};
    public static final String[] ARRAY_TAGS = {"FIRE_CATEGORY_RESTRICTIONS", "FIRE_INACCURACY_DISTANCE"};

    private final String workspace;

    private final ArrayList<String> hardpointNames = new ArrayList<>();
    private final ArrayList<String> hardpointFilesOrderedAfterHardpoints = new ArrayList<>();

    private final ArrayList<String> hardPointFileNames = new ArrayList<>();

    private final ArrayList<Document> hardPointFiles = new ArrayList<>();

    private Document hardpointDataFile;

    public HardpointData(String workspace) {
        this.workspace = workspace;
    }

    public void getData() {
        File workspaceDir = new File(workspace);
        File xmlDir = FileUtil.findSubFile(workspaceDir, "XML");
        File dataFile = FileUtil.findSubFile(xmlDir, HARDPOINT_CONFIG + ".xml");
        if (dataFile.exists()) {
            try {
                DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                hardpointDataFile = documentBuilder.parse(org.rawedit.unitseditor.util.file.TextFile.xml(dataFile));
                NodeList files = hardpointDataFile.getElementsByTagName("File");
                hardPointFileNames.clear();
                for (int i = 0; i < files.getLength(); i++) {
                    Node file = files.item(i);
                    hardPointFileNames.add(file.getTextContent().trim());
                }
            } catch (Exception e) {
                log.error(e);
            }
        } else {
            hardPointFileNames.add("Hardpoints.xml");
            hardPointFileNames.add("Hardpoints_underworld.xml");
        }
        loadHardpointDocuments();
        log.debug("Hardpoint Files: " + hardPointFileNames);
        for (Document file : hardPointFiles) {
            Node node = file.getDocumentElement();
            NodeList list = node.getChildNodes();
            for (int i = 0; i < list.getLength(); i++) {
                Node hardpoint = list.item(i);
                if (hardpoint.getAttributes() != null && hardpoint.getAttributes().getNamedItem("Name") != null) {
                    hardpointNames.add(hardpoint.getAttributes().getNamedItem("Name").getTextContent());
                    hardpointFilesOrderedAfterHardpoints.add(hardPointFileNames.get(hardPointFiles.indexOf(file)));
                }
            }
        }
    }

    public int getHardpointOccurrences(String name) {
        int count = 0;
        for (String hpName : hardpointNames) {
            if (hpName.equalsIgnoreCase(name)) {
                count++;
            }
        }
        return count;
    }

    public String[] getHardpointOccurrenceFiles(String name) {
        String[] files = new String[getHardpointOccurrences(name)];
        int count = 0;
        for (Document file : hardPointFiles) {
            Node node = file.getDocumentElement();
            NodeList list = node.getChildNodes();
            for (int i = 0; i < list.getLength(); i++) {
                Node hardpoint = list.item(i);
                if (hardpoint.getAttributes() != null && hardpoint.getAttributes().getNamedItem("Name") != null
                        && hardpoint.getAttributes().getNamedItem("Name").getTextContent().equalsIgnoreCase(name)) {
                    files[count] = hardPointFileNames.get(hardPointFiles.indexOf(file));
                    count++;
                }
            }
        }
        return files;
    }

    private void loadHardpointDocuments() {
        File workspaceDir = new File(workspace);
        File xmlDir = FileUtil.findSubFile(workspaceDir, "XML");
        if (!xmlDir.exists()) {
            log.debug(xmlDir.getAbsolutePath() + " does not exist");
            return;
        }
        // Names and documents share their index, so a file that cannot be read must disappear from both
        for (String name : new ArrayList<>(hardPointFileNames)) {
            // Scan XML Directory
            File file = FileUtil.findSubFile(xmlDir, name);
            if (!file.isFile()) {
                log.info("Hardpoint file is not part of the mod: " + name);
                hardPointFileNames.remove(name);
                continue;
            }
            try {
                DocumentBuilder documentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                hardPointFiles.add(documentBuilder.parse(org.rawedit.unitseditor.util.file.TextFile.xml(file)));
            } catch (Exception e) {
                hardPointFileNames.remove(name);
                log.error("Error loading hardpoint file: " + name);
                log.error(e);
            }
        }
        // Response
        log.debug("Found " + hardPointFiles.size() + "/" + hardPointFileNames.size() + " Hardpointfiles");
    }

    public Document getHardpointDataFile() {
        return hardpointDataFile;
    }

    public ArrayList<String> getHardPointFileNames() {
        return hardPointFileNames;
    }

    public ArrayList<Document> getHardPointFiles() {
        return hardPointFiles;
    }

    public static int getTypeOfAttribute(String attribute) {
        if (Arrays.asList(LIST_TAGS).contains(attribute)) {
            return TYPE_LIST;
        }
        if (Arrays.asList(BOOLEAN_TAGS).contains(attribute)) {
            return TYPE_BOOL;
        }
        if (Arrays.asList(STRING_TAGS).contains(attribute)) {
            return TYPE_STRING;
        }
        if (Arrays.asList(FILE_TAGS).contains(attribute)) {
            return TYPE_FILE;
        }
        if (Arrays.asList(VECTOR_TAGS).contains(attribute)) {
            return TYPE_VECTOR;
        }
        if (Arrays.asList(FLOAT_TAGS).contains(attribute)) {
            return TYPE_FLOAT;
        }
        if (Arrays.asList(INT_TAGS).contains(attribute)) {
            return TYPE_INT;
        }
        if (Arrays.asList(ARRAY_TAGS).contains(attribute)) {
            return TYPE_ARRAY;
        }
        return Globals.ERROR;
    }
}
