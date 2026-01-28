package org.rawedit.unitseditor.unit;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.GameObjectFiles;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.InUnitHardpoint;
import org.rawedit.unitseditor.unit.indexing.UnitIndex;
import org.rawedit.unitseditor.unit.indexing.UnitIndexData;
import org.rawedit.unitseditor.util.EaWUtils;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

/**
 * TODO: Completely rework this file
 * <p>
 * Required features:
 * - Parsing any tag from XML File into a HashMap where the key is the TAG name and the content is the VALUE
 * - Special Tags which itself contain objects should be handled in special cases, e.g.: The unit root tag, abilities etc.
 * - Keep track of changed properties
 * - Only update the changed properties (That should probably be don in the editor itself)
 * - Improve speed and error detection
 * - Use a Unit index (hash map) to quickly find the fiel where a unit is located to find variant of existing types.
 * => This should make the file more readable and speed up the process, it may consume more memory though
 */
public class Unit extends Tags {

    public static final int EMPTY = -2;
    public static final int INFINITE = -1;
    private static final Logger log = Logger.getClientInstance();
    public String mainTag;
    public String name;
    public String textID = "";
    public String textTooltip = "";
    public String unitClass = "";
    public String affiliation = "";
    public String icon = "";
    public String behavior = "";
    public String luaScriptName = "";
    public int costGC = EMPTY;
    public int costSk = EMPTY;
    public int techLevel = EMPTY;
    public int starBaseLevel = EMPTY;
    public int groundBaseLevel = EMPTY;
    public int buildTimeGC = EMPTY;
    public int buildTimeSk = EMPTY;
    public int buildLimit = EMPTY;
    public int lifetimeLimit = EMPTY;
    public int popCap = EMPTY;
    public double health = EMPTY;
    public double autoHealth = EMPTY;
    public double shieldPoints = EMPTY;
    public double shieldRefresh = EMPTY;
    public double scale = EMPTY;
    public boolean isTrueFormat = true;
    public boolean isVictoryRelevant;
    public boolean isVictoryRelevantSet = false;
    public boolean isHero = false;
    public boolean isForceSensitive = false;
    public UnitType unitType;
    public InUnitHardpoint inUnitHardpoint;
    public Node body = null;
    // Processing Unit Data
    public Document xml;
    public int index = 0;
    protected String lastProcessedTag = "Root";
    protected String possibleError = "";
    protected String errorLine = "";
    protected String errorCause = "";
    protected ArrayList<DisplayableProblem> problemsAndWarnings = new ArrayList<>();
    private DocumentBuilder builder;
    private DocumentBuilderFactory builderFactory;
    private boolean baseInitialized = false;

    // Constructor
    public Unit() {
        this.buildLimit = INFINITE;
        this.lifetimeLimit = INFINITE;
        this.popCap = 0;
        this.baseInitialized = true;
    }

    public Unit(Document doc, int index) {
        xml = doc;
        this.index = index;
        log.message("Children: " + getChildCount(Unit.getRoot(xml).getChildNodes()));
        log.message("Loading Data from XML");
        try {
            // Loading Process
            if (getBaseInfo() == Globals.SUCCESS) {
                log.message("Basic unit created!");
            } else {
                log.error("Error occurred look into the console!");
                isTrueFormat = false;
            }
        } catch (Exception e) {
            this.possibleError = e.getMessage();
            NodeList childs = body.getChildNodes().item(index).getChildNodes();
            for (int i = 0; i < childs.getLength(); i++) {
                Node node = childs.item(i);
                if (node.getNodeName().equals(this.lastProcessedTag)) {
                    this.errorLine = String
                            .valueOf(General.getLineOfString(General.convertNodeToString(doc), node.getTextContent()));
                    this.errorCause = node.getTextContent();
                }
            }
            log.error("Error while loading unit " + e.getMessage() + " in " + this.lastProcessedTag + " line "
                    + this.errorLine);
            isTrueFormat = false;
        }
    }

    public static int getChildCount(NodeList list) {
        int count = 0;
        for (int i = 0; i < list.getLength(); i++) {
            try {
                if (!list.item(i).getNodeName().equalsIgnoreCase("#text")
                        && !list.item(i).getNodeName().equalsIgnoreCase("#comment")) {
                    count++;
                }
            } catch (Exception e) {
                log.error(e);
                i = list.getLength() + 1;
            }
        }
        return count;
    }

    public static Node getFirstValidNode(Node node) {
        for (int i = 0; i < node.getChildNodes().getLength(); i++) {
            if (!node.getChildNodes().item(i).getNodeName().equalsIgnoreCase("#text")
                    && !node.getChildNodes().item(i).getNodeName().equalsIgnoreCase("#comment")) {
                return node.getChildNodes().item(i);
            }
        }
        return null;
    }

    public static ArrayList<Integer> getValidChildCount(NodeList list) {
        ArrayList<Integer> valids = new ArrayList<>();
        for (int i = 0; i < list.getLength(); i++) {
            try {
                if (!list.item(i).getNodeName().equalsIgnoreCase("#text")
                        && !list.item(i).getNodeName().equalsIgnoreCase("#comment")) {
                    if (!list.item(i).getAttributes().getNamedItem("Name").getTextContent().toLowerCase()
                            .contains("death_clone")) {
                        valids.add(i);
                    }
                }
            } catch (Exception e) {
                log.error(e);
                i = list.getLength() + 1;
            }
        }
        return valids;
    }

    public static String[] getUnitNames(Document xml, ArrayList<Integer> indecies) {
        String[] array = new String[indecies.size()];
        Node dataTag = Unit.getRoot(xml);
        for (int i = 0; i < indecies.size(); i++) {
            Node unit = dataTag.getChildNodes().item(indecies.get(i));
            String unitName = unit.getAttributes().getNamedItem("Name").getTextContent();
            array[i] = unitName;
        }
        return array;
    }

    public static Node getRoot(Document doc) {
        for (int i = 0; i < doc.getChildNodes().getLength(); i++) {
            Node node = doc.getChildNodes().item(i);
            if (!node.getNodeName().equalsIgnoreCase("#comment")) {
                return node;
            }
        }
        return null;
    }

    /**
     * Very fast search Algorithm
     *
     * @param unitName The Unit to search for
     *
     * @return
     */
    public static Unit findUnitByName(String unitName) {
        UnitIndexData data = UnitIndex.getInstance().getIndexDataByName(unitName);
        int indexInFile = data.getIndexInFile();
        File unitFile = data.getFile();
        if (unitFile != null && unitFile.exists()) {
            DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = null;
            try {
                builder = builderFactory.newDocumentBuilder();
                Document xml = builder.parse(unitFile);
                Unit tempUnit = new Unit(xml, indexInFile);
                if (tempUnit != null) {
                    if (tempUnit.getName() != null) {
                        if (tempUnit.getName().equals(unitName)) {
                            if (tempUnit.getUnitType().isSpaceUnit()) {
                                return new SpaceUnit(xml, indexInFile);
                            } else {
                                return tempUnit;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                log.error(e);
                return null;
            }
        }
        log.warning("The unit " + unitName + " could not be found");
        return null;
    }

    /**
     * @param unitName
     * @param gof
     *
     * @return
     *
     * @deprecated Needs Thread to run
     */
    @Deprecated
    public static Unit findUnitByName(String unitName, GameObjectFiles gof) {
        File workspaceXML = FileUtil.findSubFile(Instance.project.data(), "xml");
        if (workspaceXML.exists()) {
            DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = null;
            try {
                builder = builderFactory.newDocumentBuilder();
            } catch (ParserConfigurationException e) {
                log.error(e);
                return null;
            }
            // Get All Unit Files
            ArrayList<File> files = gof.getGameObjectFiles();
            // Progress Monitor
            // Cycle through
            for (File file : files) {
                if (!file.isDirectory() && file.exists()
                        && FilenameUtils.getExtension(file.getAbsolutePath()).equalsIgnoreCase("xml")) {
                    try {
                        Document xml = builder.parse(file);
                        Node rootChild = Unit.getRoot(xml);
                        ArrayList<Integer> tagIndex = Unit.getValidChildCount(rootChild.getChildNodes());
                        for (int index : tagIndex) {
                            Unit tempUnit = new Unit(xml, index);
                            if (tempUnit != null) {
                                if (tempUnit.getName() != null) {
                                    if (tempUnit.getName().equals(unitName)) {
                                        if (tempUnit.getUnitType().isSpaceUnit()) {
                                            SpaceUnit tempSpaceUnit = new SpaceUnit(xml, index);
                                            return tempSpaceUnit;
                                        } else {
                                            return tempUnit;
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        log.error(e);
                        return null;
                    }
                }
            }
        }
        return null;
    }

    public int makeDocument(File file) {
        builderFactory = DocumentBuilderFactory.newInstance();
        try {
            builder = builderFactory.newDocumentBuilder();
            xml = builder.parse(file);
            return 0;
        } catch (ParserConfigurationException | SAXException | IOException e) {
            log.message("Setting document up failed: " + e);
            log.error(e);
            return -1;
        }
    }

    /*
     * Document must be created before returns -1 for error and 0 for success
     */
    public int getBaseInfo() {
        Node dataTag = Unit.getRoot(xml);
        if (!UnitType.isType(dataTag.getNodeName())) {
            body = dataTag;
            log.message("Found Valid tag: " + Unit.getFirstValidNode(dataTag).getNodeName());
            mainTag = dataTag.getNodeName();
            if (UnitType.isType(dataTag.getChildNodes().item(index).getNodeName())) {
                Node unit = dataTag.getChildNodes().item(index);
                log.message("Found Valid tag: " + dataTag.getChildNodes().item(index).getNodeName());
                unitType = new UnitType(unit.getNodeName());
                if (!unit.getAttributes().getNamedItem("Name").getTextContent().isEmpty()) {
                    name = unit.getAttributes().getNamedItem("Name").getTextContent();
                    log.message("Unit with name found: " + name);
                    NodeList tags = unit.getChildNodes();

                    // Find In Unit Hardpoint, if not found it returns null
                    inUnitHardpoint = InUnitHardpoint.findIn(tags);
                    if (inUnitHardpoint != null) {
                        log.message("In Unit Hardpoint was found");
                        log.message("InUnitHardpoint: " + inUnitHardpoint.toString());
                    } else {
                        log.message("No In Unit Hardpoint was found");
                    }

                    for (int x = 0; x < tags.getLength(); x++) {
                        Node tag = tags.item(x);
                        switch (tag.getNodeName().toUpperCase()) {
                            case (Tags.TEXT_ID):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !textID.isEmpty()) {
                                    log.message("The tag '" + Tags.TEXT_ID + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.TEXT_ID + "' occurs more than once!"));
                                }
                                textID = tag.getTextContent().trim();
                                break;
                            case (Tags.ENCYCLOPEDIA_TEXT):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !textTooltip.isEmpty()) {
                                    log.message("The tag '" + Tags.ENCYCLOPEDIA_TEXT + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.ENCYCLOPEDIA_TEXT + "' occurs more than once!"));
                                }
                                textTooltip = tag.getTextContent().trim();
                                break;
                            case Tags.ENCYCLOPEDIA_UNIT_CLASS:
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !unitClass.isEmpty()) {
                                    log.message(
                                            "The tag '" + Tags.ENCYCLOPEDIA_UNIT_CLASS + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.ENCYCLOPEDIA_UNIT_CLASS + "' occurs more than once!"));
                                }
                                unitClass = tag.getTextContent().trim();
                                break;
                            case (Tags.AFFILIATION):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !affiliation.isEmpty()) {
                                    log.message("The tag '" + Tags.AFFILIATION + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.AFFILIATION + "' occurs more than once!"));
                                }
                                affiliation = tag.getTextContent().trim();
                                break;
                            case (Tags.ICON_NAME):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !icon.isEmpty()) {
                                    log.message("The tag '" + Tags.ICON_NAME + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.ICON_NAME + "' occurs more than once!"));
                                }
                                icon = tag.getTextContent().trim();
                                break;
                            case (Tags.BEHAVIOR):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !behavior.isEmpty()) {
                                    log.message("The tag '" + Tags.BEHAVIOR + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.BEHAVIOR + "' occurs more than once!"));
                                }
                                behavior = tag.getTextContent();
                                break;
                            case (Tags.LUA_SCRIPT):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && !luaScriptName.isEmpty()) {
                                    log.message("The tag '" + Tags.LUA_SCRIPT + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.LUA_SCRIPT + "' occurs more than once!"));
                                }
                                luaScriptName = tag.getTextContent();
                                break;
                            case (Tags.SCALE_FACTOR):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && scale != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.SCALE_FACTOR + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.SCALE_FACTOR + "' occurs more than once!"));
                                }
                                scale = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.BUILD_COST_CREDITS):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && costGC != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.BUILD_COST_CREDITS + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.BUILD_COST_CREDITS + "' occurs more than once!"));
                                }
                                costGC = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.TACTICAL_BUILD_COST_MULTIPLAYER):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && costSk != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.TACTICAL_BUILD_COST_MULTIPLAYER
                                            + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info", "The tag '"
                                            + Tags.TACTICAL_BUILD_COST_MULTIPLAYER + "' occurs more than once!"));
                                }
                                costSk = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.TECH_LEVEL):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && techLevel != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.TECH_LEVEL + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.TECH_LEVEL + "' occurs more than once!"));
                                }
                                techLevel = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.STAR_BASE_LEVEL):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && starBaseLevel != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.STAR_BASE_LEVEL + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.STAR_BASE_LEVEL + "' occurs more than once!"));
                                }
                                starBaseLevel = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.GROUND_BASE_LEVEL):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && groundBaseLevel != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.GROUND_BASE_LEVEL + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.GROUND_BASE_LEVEL + "' occurs more than once!"));
                                }
                                groundBaseLevel = (int) Double.parseDouble(
                                        tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.TACTICAL_HEALTH):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && health != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.TACTICAL_HEALTH + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.TACTICAL_HEALTH + "' occurs more than once!"));
                                }
                                health = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.AUTORESOLVE_HEALTH):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && autoHealth != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.AUTORESOLVE_HEALTH + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.AUTORESOLVE_HEALTH + "' occurs more than once!"));
                                }
                                autoHealth = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.SHIELD_POINTS):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && shieldPoints != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.SHIELD_POINTS + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.SHIELD_POINTS + "' occurs more than once!"));
                                }
                                shieldPoints = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.SHIELD_REFRESH_RATE):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && shieldRefresh != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.SHIELD_REFRESH_RATE + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.SHIELD_REFRESH_RATE + "' occurs more than once!"));
                                }
                                shieldRefresh = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.BUILD_TIME_SECONDS):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && buildTimeGC != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.BUILD_TIME_SECONDS + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.BUILD_TIME_SECONDS + "' occurs more than once!"));
                                }
                                buildTimeGC = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.TACTICAL_BUILD_TIME_SECONDS):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && buildTimeSk != Globals.EMPTY) {
                                    log.message(
                                            "The tag '" + Tags.TACTICAL_BUILD_TIME_SECONDS + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.TACTICAL_BUILD_TIME_SECONDS + "' occurs more than once!"));
                                }
                                buildTimeSk = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.CURRENT_BUILD_LIMIT):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && buildLimit != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.CURRENT_BUILD_LIMIT + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.CURRENT_BUILD_LIMIT + "' occurs more than once!"));
                                }
                                buildLimit = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.BUILD_LIMIT_LIFETIME):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && lifetimeLimit != Globals.EMPTY) {
                                    System.out
                                            .println(
                                                    "The tag '" + Tags.BUILD_LIMIT_LIFETIME + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.BUILD_LIMIT_LIFETIME + "' occurs more than once!"));
                                }
                                lifetimeLimit = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.POPULATION_VALUE):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && popCap != Globals.EMPTY) {
                                    log.message("The tag '" + Tags.POPULATION_VALUE + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.POPULATION_VALUE + "' occurs more than once!"));
                                }
                                popCap = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                                break;
                            case (Tags.VICTORY_RELEVANT):
                                this.lastProcessedTag = tag.getNodeName();
                                if (!baseInitialized && isVictoryRelevantSet) {
                                    log.message("The tag '" + Tags.VICTORY_RELEVANT + "' occurs more than once!");
                                    problemsAndWarnings.add(new DisplayableProblem("info",
                                            "The tag '" + Tags.VICTORY_RELEVANT + "' occurs more than once!"));
                                }
                                isVictoryRelevant = EaWUtils.yesNoToBoolean(tag.getTextContent());
                                break;
                        }
                    }
                    baseInitialized = true;
                    return 0;
                } else {
                    log.warning("No unit found!");
                    return -1;
                }
            } else {
                log.warning("No valid unit tag found " + dataTag.getChildNodes().item(index).getNodeName());
                return -1;
            }
        } else {
            log.warning("No valid first tag found");
            return -1;
        }
    }

    public ArrayList<String[]> getDataArray() {
        ArrayList<String[]> DATA = new ArrayList<>();
        DATA.add(new String[]{TEXT_ID, getTextID()});
        DATA.add(new String[]{ENCYCLOPEDIA_TEXT, getTextTooltip()});
        DATA.add(new String[]{AFFILIATION, getAffiliation()});
        DATA.add(new String[]{ICON_NAME, getIcon()});
        DATA.add(new String[]{SCALE_FACTOR, String.valueOf(getScale())});
        DATA.add(new String[]{BEHAVIOR, getBehavior()});
        DATA.add(new String[]{TACTICAL_HEALTH, String.valueOf(getHealth())});
        DATA.add(new String[]{AUTORESOLVE_HEALTH, String.valueOf(getAutoHealth())});
        DATA.add(new String[]{SHIELD_POINTS, String.valueOf(getShieldPoints())});
        DATA.add(new String[]{SHIELD_REFRESH_RATE, String.valueOf(getShieldRefresh())});
        DATA.add(new String[]{TECH_LEVEL, String.valueOf(getTechLevel())});
        DATA.add(new String[]{STAR_BASE_LEVEL, String.valueOf(getStarBaseLevel())});
        DATA.add(new String[]{GROUND_BASE_LEVEL, String.valueOf(getGroundBaseLevel())});
        DATA.add(new String[]{POPULATION_VALUE, String.valueOf(getPopCap())});
        DATA.add(new String[]{VICTORY_RELEVANT, String.valueOf(EaWUtils.booleanToYesNo(isVictoryRelevant()))});
        DATA.add(new String[]{BUILD_COST_CREDITS, String.valueOf(getCostGC())});
        DATA.add(new String[]{BUILD_TIME_SECONDS, String.valueOf(getBuildTimeGC())});
        DATA.add(new String[]{TACTICAL_BUILD_COST_MULTIPLAYER, String.valueOf(getCostSk())});
        DATA.add(new String[]{TACTICAL_BUILD_TIME_SECONDS, String.valueOf(getBuildTimeSk())});
        DATA.add(new String[]{CURRENT_BUILD_LIMIT, String.valueOf(getBuildLimit())});
        DATA.add(new String[]{BUILD_LIMIT_LIFETIME, String.valueOf(getLifetimeLimit())});
        DATA.add(new String[]{LUA_SCRIPT, getLuaScriptName()});
        return DATA;
    }

    // Getter

    /**
     * Works only with a imported Unit
     */
    public Document toDocument() {
        Document document = null;
        try {
            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            document = builder.newDocument();
            // Case 1: Edit Existing Document
            if (xml != null && body != null) {
                Node unit = body.getChildNodes().item(index);
                NodeList children = unit.getChildNodes();
                checkAndAddTags(document);
                for (int i = 0; i < children.getLength(); i++) {
                    Node child = children.item(i);
                    switch (child.getNodeName().toUpperCase()) {
                        case (Tags.TEXT_ID):
                            child.setTextContent(String.valueOf(this.textID));
                            break;
                        case (Tags.ENCYCLOPEDIA_TEXT):
                            child.setTextContent(String.valueOf(this.textTooltip));
                            break;
                        case (Tags.AFFILIATION):
                            child.setTextContent(String.valueOf(this.affiliation));
                            break;
                        case (Tags.ICON_NAME):
                            child.setTextContent(String.valueOf(this.icon));
                            break;
                        case (Tags.BEHAVIOR):
                            child.setTextContent(String.valueOf(this.behavior));
                            break;
                        case (Tags.LUA_SCRIPT):
                            child.setTextContent(String.valueOf(this.luaScriptName));
                            break;
                        case (Tags.SCALE_FACTOR):
                            child.setTextContent(String.valueOf(this.scale));
                            break;
                        case (Tags.BUILD_COST_CREDITS):
                            child.setTextContent(String.valueOf(this.costGC));
                            break;
                        case (Tags.TACTICAL_BUILD_COST_MULTIPLAYER):
                            child.setTextContent(String.valueOf(this.costSk));
                            break;
                        case (Tags.TECH_LEVEL):
                            child.setTextContent(String.valueOf(this.techLevel));
                            break;
                        case (Tags.STAR_BASE_LEVEL):
                            child.setTextContent(String.valueOf(this.starBaseLevel));
                            break;
                        case (Tags.GROUND_BASE_LEVEL):
                            child.setTextContent(String.valueOf(this.groundBaseLevel));
                            break;
                        case (Tags.TACTICAL_HEALTH):
                            child.setTextContent(String.valueOf(this.health));
                            break;
                        case (Tags.AUTORESOLVE_HEALTH):
                            child.setTextContent(String.valueOf(this.autoHealth));
                            break;
                        case (Tags.SHIELD_POINTS):
                            child.setTextContent(String.valueOf(this.shieldPoints));
                            break;
                        case (Tags.SHIELD_REFRESH_RATE):
                            child.setTextContent(String.valueOf(this.shieldRefresh));
                            break;
                        case (Tags.BUILD_TIME_SECONDS):
                            child.setTextContent(String.valueOf(this.buildTimeGC));
                            break;
                        case (Tags.TACTICAL_BUILD_TIME_SECONDS):
                            child.setTextContent(String.valueOf(this.buildTimeSk));
                            break;
                        case (Tags.CURRENT_BUILD_LIMIT):
                            child.setTextContent(String.valueOf(this.buildLimit));
                            break;
                        case (Tags.BUILD_LIMIT_LIFETIME):
                            child.setTextContent(String.valueOf(this.lifetimeLimit));
                            break;
                        case (Tags.POPULATION_VALUE):
                            child.setTextContent(String.valueOf(this.popCap));
                            break;
                        case (Tags.VICTORY_RELEVANT):
                            child.setTextContent(EaWUtils.booleanToYesNo(this.isVictoryRelevant));
                            break;
                    }
                }
                Node importedUnit = document.importNode(unit, true);
                document.appendChild(importedUnit);
            } else {

                // Root
                Element rootElement = document.createElement(unitType.getStringType());
                document.appendChild(rootElement);

                Attr attr = document.createAttribute("Name");
                attr.setValue(name);
                rootElement.setAttributeNode(attr);

                // Strings
                Element textIDElement = document.createElement(StringUtil.toTitleCase(Tags.TEXT_ID, "_"));
                textIDElement.appendChild(document.createTextNode(textID));
                rootElement.appendChild(textIDElement);

                Element textTooltipElement = document.createElement(
                        StringUtil.toTitleCase(Tags.ENCYCLOPEDIA_TEXT, "_"));
                textTooltipElement.appendChild(document.createTextNode(textTooltip));
                rootElement.appendChild(textTooltipElement);

                Element affiliationElement = document.createElement(StringUtil.toTitleCase(Tags.AFFILIATION, "_"));
                affiliationElement.appendChild(document.createTextNode(affiliation));
                rootElement.appendChild(affiliationElement);

                Element iconElement = document.createElement(StringUtil.toTitleCase(Tags.ICON_NAME, "_"));
                iconElement.appendChild(document.createTextNode(icon));
                rootElement.appendChild(iconElement);

                Element behaviorElement = document.createElement(StringUtil.toTitleCase(Tags.BEHAVIOR, "_"));
                behaviorElement.appendChild(document.createTextNode(behavior));
                rootElement.appendChild(behaviorElement);

                Element luaScriptElement = document.createElement(StringUtil.toTitleCase(Tags.LUA_SCRIPT, "_"));
                luaScriptElement.appendChild(document.createTextNode(luaScriptName));
                rootElement.appendChild(luaScriptElement);

                // Integer
                Element costGCElement = document.createElement(StringUtil.toTitleCase(Tags.LUA_SCRIPT, "_"));
                costGCElement.appendChild(document.createTextNode(luaScriptName));
                rootElement.appendChild(costGCElement);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return document;
    }

    /**
     * Goes through all document nodes and unit properties and checks if there are missing nodes and adds them if
     * necessary
     *
     * @param document The NodeList from the XML Document to check against
     */
    protected void checkAndAddTags(Document document) {
        Node unit = body.getChildNodes().item(index);
        NodeList children = unit.getChildNodes();
        if (!textID.isEmpty()) {
            if (getNodeFromName(children, Tags.TEXT_ID) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.TEXT_ID, "_"));
                unit.appendChild(element);
            }
        }
        if (!textTooltip.isEmpty()) {
            if (getNodeFromName(children, Tags.ENCYCLOPEDIA_TEXT) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.ENCYCLOPEDIA_TEXT, "_"));
                unit.appendChild(element);
            }
        }
        if (!affiliation.isEmpty()) {
            if (getNodeFromName(children, Tags.AFFILIATION) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.AFFILIATION, "_"));
                unit.appendChild(element);
            }
        }
        if (!icon.isEmpty()) {
            if (getNodeFromName(children, Tags.ICON_NAME) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.ICON_NAME, "_"));
                unit.appendChild(element);
            }
        }
        if (!behavior.isEmpty()) {
            if (getNodeFromName(children, Tags.BEHAVIOR) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.BEHAVIOR, "_"));
                unit.appendChild(element);
            }
        }
        if (!luaScriptName.isEmpty()) {
            if (getNodeFromName(children, Tags.LUA_SCRIPT) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.LUA_SCRIPT, "_"));
                unit.appendChild(element);
            }
        }
        if (costGC != EMPTY) {
            if (getNodeFromName(children, Tags.BUILD_COST_CREDITS) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.BUILD_COST_CREDITS, "_"));
                unit.appendChild(element);
            }
        }
        if (costSk != EMPTY) {
            if (getNodeFromName(children, Tags.TACTICAL_BUILD_COST_MULTIPLAYER) == null) {
                Element element = document.createElement(
                        StringUtil.toTitleCase(Tags.TACTICAL_BUILD_COST_MULTIPLAYER, "_"));
                unit.appendChild(element);
            }
        }
        if (techLevel != EMPTY) {
            if (getNodeFromName(children, Tags.TECH_LEVEL) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.TECH_LEVEL, "_"));
                unit.appendChild(element);
            }
        }
        if (starBaseLevel != EMPTY) {
            if (getNodeFromName(children, Tags.STAR_BASE_LEVEL) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.STAR_BASE_LEVEL, "_"));
                unit.appendChild(element);
            }
        }
        if (groundBaseLevel != EMPTY) {
            if (getNodeFromName(children, Tags.GROUND_BASE_LEVEL) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.GROUND_BASE_LEVEL, "_"));
                unit.appendChild(element);
            }
        }
        if (buildTimeGC != EMPTY) {
            if (getNodeFromName(children, Tags.BUILD_TIME_SECONDS) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.BUILD_TIME_SECONDS, "_"));
                unit.appendChild(element);
            }
        }
        if (buildTimeSk != EMPTY) {
            if (getNodeFromName(children, Tags.TACTICAL_BUILD_TIME_SECONDS) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.TACTICAL_BUILD_TIME_SECONDS, "_"));
                unit.appendChild(element);
            }
        }
        if (buildLimit != EMPTY) {
            if (getNodeFromName(children, Tags.CURRENT_BUILD_LIMIT) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.CURRENT_BUILD_LIMIT, "_"));
                unit.appendChild(element);
            }
        }
        if (lifetimeLimit != EMPTY) {
            if (getNodeFromName(children, Tags.BUILD_LIMIT_LIFETIME) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.BUILD_LIMIT_LIFETIME, "_"));
                unit.appendChild(element);
            }
        }
        if (popCap != EMPTY) {
            if (getNodeFromName(children, Tags.POPULATION_VALUE) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.POPULATION_VALUE, "_"));
                unit.appendChild(element);
            }
        }
        if (health != EMPTY) {
            if (getNodeFromName(children, Tags.HEALTH) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.HEALTH, "_"));
                unit.appendChild(element);
            }
        }
        if (autoHealth != EMPTY) {
            if (getNodeFromName(children, Tags.AUTORESOLVE_HEALTH) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.AUTORESOLVE_HEALTH, "_"));
                unit.appendChild(element);
            }
        }
        if (shieldPoints != EMPTY) {
            if (getNodeFromName(children, Tags.SHIELD_POINTS) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.SHIELD_POINTS, "_"));
                unit.appendChild(element);
            }
        }
        if (shieldRefresh != EMPTY) {
            if (getNodeFromName(children, Tags.SHIELD_REFRESH_RATE) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.SHIELD_REFRESH_RATE, "_"));
                unit.appendChild(element);
            }
        }
        if (scale != EMPTY) {
            if (getNodeFromName(children, Tags.SCALE_FACTOR) == null) {
                Element element = document.createElement(StringUtil.toTitleCase(Tags.SCALE_FACTOR, "_"));
                unit.appendChild(element);
            }
        }
        if (getNodeFromName(children, Tags.VICTORY_RELEVANT) == null) {
            Element element = document.createElement(StringUtil.toTitleCase(Tags.VICTORY_RELEVANT, "_"));
            unit.appendChild(element);
        }
    }

    protected Node getNodeFromName(NodeList childs, String name) {
        for (int i = 0; i < childs.getLength(); i++) {
            Node child = childs.item(i);
            if (child.getNodeName().equalsIgnoreCase(name)) {
                return child;
            }
        }
        return null;
    }

    public boolean isTrueFormat() {
        return isTrueFormat;
    }

    // Setter
    public void setTrueFormat(boolean isTrueFormat) {
        this.isTrueFormat = isTrueFormat;
    }

    public boolean isVictoryRelevant() {
        return isVictoryRelevant;
    }

    public void setVictoryRelevant(boolean isVictoryRelevant) {
        this.isVictoryRelevant = isVictoryRelevant;
    }

    public String getMainTag() {
        return mainTag;
    }

    public void setMainTag(String mainTag) {
        this.mainTag = mainTag;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTextID() {
        return textID;
    }

    public void setTextID(String textID) {
        this.textID = textID;
    }

    public String getTextTooltip() {
        return textTooltip;
    }

    public void setTextTooltip(String textTooltip) {
        this.textTooltip = textTooltip;
    }

    public String getAffiliation() {
        return affiliation;
    }

    public void setAffiliation(String affiliation) {
        this.affiliation = affiliation;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getBehavior() {
        return behavior;
    }

    public void setBehavior(String behavior) {
        this.behavior = behavior;
    }

    public String getLuaScriptName() {
        return luaScriptName;
    }

    public void setLuaScriptName(String luaScriptName) {
        this.luaScriptName = luaScriptName;
    }

    public double getScale() {
        return scale;
    }

    public void setScale(float scale) {
        this.scale = scale;
    }

    public int getCostGC() {
        return costGC;
    }

    public void setCostGC(int costGC) {
        this.costGC = costGC;
    }

    public int getCostSk() {
        return costSk;
    }

    public void setCostSk(int costSk) {
        this.costSk = costSk;
    }

    public int getTechLevel() {
        return techLevel;
    }

    public void setTechLevel(int techLevel) {
        this.techLevel = techLevel;
    }

    public int getStarBaseLevel() {
        return starBaseLevel;
    }

    public void setStarBaseLevel(int starBaseLevel) {
        this.starBaseLevel = starBaseLevel;
    }

    public double getHealth() {
        return health;
    }

    public void setHealth(int health) {
        this.health = health;
    }

    public double getAutoHealth() {
        return autoHealth;
    }

    public void setAutoHealth(int autoHealth) {
        this.autoHealth = autoHealth;
    }

    public double getShieldPoints() {
        return shieldPoints;
    }

    public void setShieldPoints(double shieldPoints) {
        this.shieldPoints = shieldPoints;
    }

    public double getShieldRefresh() {
        return shieldRefresh;
    }

    public void setShieldRefresh(int shieldRefresh) {
        this.shieldRefresh = shieldRefresh;
    }

    public int getBuildTimeGC() {
        return buildTimeGC;
    }

    public void setBuildTimeGC(int buildTimeGC) {
        this.buildTimeGC = buildTimeGC;
    }

    public int getBuildTimeSk() {
        return buildTimeSk;
    }

    public void setBuildTimeSk(int buildTimeSk) {
        this.buildTimeSk = buildTimeSk;
    }

    public int getBuildLimit() {
        return buildLimit;
    }

    public void setBuildLimit(int buildLimit) {
        this.buildLimit = buildLimit;
    }

    public int getLifetimeLimit() {
        return lifetimeLimit;
    }

    public void setLifetimeLimit(int lifetimeLimit) {
        this.lifetimeLimit = lifetimeLimit;
    }

    public int getPopCap() {
        return popCap;
    }

    public void setPopCap(int popCap) {
        this.popCap = popCap;
    }

    public UnitType getUnitType() {
        return unitType;
    }

    public void setUnitType(UnitType unitType) {
        this.unitType = unitType;
    }

    public int getGroundBaseLevel() {
        return groundBaseLevel;
    }

    public void setGroundBaseLevel(int groundBaseLevel) {
        this.groundBaseLevel = groundBaseLevel;
    }

    public boolean isHero() {
        return isHero;
    }

    public void setHero(boolean isHero) {
        this.isHero = isHero;
    }

    public boolean isForceSensitive() {
        return isForceSensitive;
    }

    public void setForceSensitive(boolean isForceSensitive) {
        this.isForceSensitive = isForceSensitive;
    }

    public String getLastProcessedTag() {
        return this.lastProcessedTag;
    }

    public String getPossibleError() {
        return this.possibleError;
    }

    public String getErrorLine() {
        return this.errorLine;
    }

    public String getCause() {
        return this.errorCause;
    }

    public ArrayList<DisplayableProblem> getProblemsAndWarnings() {
        return problemsAndWarnings;
    }

    @Override
    public String toString() {
        return "Unit [isTrueFormat=" + isTrueFormat + ", isVictoryRelevant=" + isVictoryRelevant
                + ", isVictoryRelevantSet=" + isVictoryRelevantSet + ", isHero=" + isHero + ", isForceSensitive="
                + isForceSensitive + ", mainTag=" + mainTag + ", name=" + name + ", textID=" + textID + ", textTooltip="
                + textTooltip + ", affiliation=" + affiliation + ", icon=" + icon + ", behavior=" + behavior
                + ", luaScriptName=" + luaScriptName + ", scale=" + scale + ", costGC=" + costGC + ", costSk=" + costSk
                + ", techLevel=" + techLevel + ", starBaselevel=" + starBaseLevel + ", groundBaselevel="
                + groundBaseLevel + ", health=" + health + ", autoHealth=" + autoHealth + ", shieldPoints="
                + shieldPoints + ", shieldRefresh=" + shieldRefresh + ", buildTimeGC=" + buildTimeGC + ", buildTimeSk="
                + buildTimeSk + ", buildLimit=" + buildLimit + ", lifetimeLimit=" + lifetimeLimit + ", popCap=" + popCap
                + ", unitType=" + unitType + ", body=" + body + ", xml=" + xml + ", builder=" + builder
                + ", builderFactory=" + builderFactory + "]";
    }

}
