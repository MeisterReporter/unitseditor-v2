package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitscreator.error.problems.DisplayableProblem;
import org.rawedit.unitscreator.global.General;
import org.rawedit.unitscreator.global.Tags;
import org.rawedit.unitscreator.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitscreator.unit.abilities.Ability;
import org.rawedit.unitscreator.unit.abilities.AbilityParser;
import org.rawedit.unitscreator.unit.abilities.UnitAbilityData;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.Color;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * TODO: Completely remork this file
 *
 * Required Features:
 * - Override the Parents method for error detection, everything else should be handled by the parent
 */
public class SpaceUnit extends Unit {

    private static final Logger log = Logger.getClientInstance();

    public Color noColorisationColor;
    // Add Property for Fighter Spawning
    public ArrayList<String> hardpoints = new ArrayList<>();
    public ArrayList<UnitAbilityData> unitAbilitiesData = new ArrayList<>();
    public ArrayList<Ability> abilities = new ArrayList<>();
    public DeathClone clone = new DeathClone();
    public SpaceUnit variantOfExistingType = null;
    public AlamoObjectFile aloModel = null;

    public String variantOfExistingTypeName = "";
    public String goodAgainst = "";
    public String vulnurableAgainst = "";
    public String spaceModelName = "";
    public String movementClass = "";
    public String spaceLayer = "";
    public String armorType = "";
    public String shieldArmorType = "";
    public String requiredPlanets = "";
    public String shipClass = "";
    public String spaceBehavior = "";
    public String deathClone = "";
    public String categoryMask = "";
    public String radarIconName = "";
    public String radarIconSize = "";
    public String radarIconScaleLand = "";
    public String radarIconScaleSpace = "";
    public String targetingPriority = "";
    public String tacticalProductionQueue = "";
    public String tacticalBuildPrerequisites = "";
    // Audio Information
    public String soundBuildStarted = "";
    public String soundBuildCancelled = "";
    public String soundBuildComplete = "";
    public String soundAmbientLoop = "";
    public String soundSelect = "";
    public String soundMove = "";
    public String soundFleetMove = "";
    public String soundAttack = "";
    public String soundGuard = "";
    public String soundStop = "";
    public String soundBarrage = "";
    public String soundMoveIntoAsteroids = "";
    public String soundMoveIntoNebula = "";
    public String soundDamageByAsteroid = "";
    public String soundBombardSelectedTarget = "";
    public String soundBombardementIncoming = "";
    // Add Property for Hardpoint Attack
    // Add Property for Hardpoint Destroyed
    public String soundEngineIdleLoop = "";
    public String soundEngineMoveLoop = "";
    public String soundCinematicEngineLoop = "";
    public String soundHealthCritical = "";
    public String soundDie = "";

    public int selectBoxScale = EMPTY;
    public int selectBoxZAdjust = EMPTY;
    public int bankTurnAngle = EMPTY;
    public int rankingInCategory = EMPTY;
    public int squadronCapacity = EMPTY;
    public int transportCapacity = EMPTY;
    public int numberPerSquadron = EMPTY;

    public double revealRange = EMPTY;
    public double attackDistance = EMPTY;
    public double guardChaseRange = EMPTY;
    public double attackMoveResponseRange = EMPTY;
    public double maxSpeed = EMPTY;
    public double maxRateOfTurn = EMPTY;
    public double maxRateOfRoll = EMPTY;
    public double damage = EMPTY;
    public double energy = EMPTY;
    public double energyRefreshRate = EMPTY;
    public double aiCombatPower = EMPTY;
    public double hyperspaceSpeed = EMPTY;
    public double layerZAdjust = EMPTY;

    public boolean hyperspace = false;
    public boolean surfaceBombardementCapable = false;
    public boolean buildTabSpaceUnits = false;
    public boolean collidableByProjectileLiving = false;
    public boolean fullStopCommand = false;
    public boolean isVisibleOnRadar = false;

    private boolean spaceInitialized = false;

    public SpaceUnit() {
        this.spaceInitialized = true;
    }

    public SpaceUnit(Document doc, int index) {
        xml = doc;
        this.index = index;
        log.message("Loading Data from XML");
        // Loading Process
        try {
            if (getBaseInfo() == General.SUCCESS) {
                log.message("Basic unit created!");
                if (getSpaceInfo() == General.SUCCESS) {
                    log.message("Space Unit created!");
                    loadOtherData();
                    loadDataFromExistingType();
                } else {
                    log.error("Error occurred look into the console!");
                    isTrueFormat = false;
                }
            } else {
                log.error("Error occurred look into the console!");
                isTrueFormat = false;
            }
        } catch (Exception e) {
            this.possibleError = e.getMessage();
            NodeList childs = body.getChildNodes().item(index).getChildNodes();
            for (int i = 0; i < childs.getLength(); i++) {
                Node node = childs.item(i);
                if (node.getNodeName() == this.lastProcessedTag) {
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

    public int getSpaceInfo() {
        Node unit = body.getChildNodes().item(index);
        NodeList tags = unit.getChildNodes();
        for (int x = 0; x < tags.getLength(); x++) {
            Node tag = tags.item(x);
            switch (tag.getNodeName().toUpperCase()) {
                case Tags.ENCYCLOPEDIA_GOOD_AGAINST:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !goodAgainst.isEmpty()) {
                        log.message("The tag '" + Tags.ENCYCLOPEDIA_GOOD_AGAINST + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ENCYCLOPEDIA_GOOD_AGAINST + "' occurs more than once!"));
                    }
                    goodAgainst = tag.getTextContent().trim();
                    break;
                case Tags.ENCYCLOPEDIA_VULNERABLE_TO:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !vulnurableAgainst.isEmpty()) {
                        log.message("The tag '" + Tags.ENCYCLOPEDIA_VULNERABLE_TO + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ENCYCLOPEDIA_VULNERABLE_TO + "' occurs more than once!"));
                    }
                    vulnurableAgainst = tag.getTextContent().trim();
                    break;
                case Tags.SPACE_MODEL_NAME:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !spaceModelName.isEmpty()) {
                        log.message("The tag '" + Tags.SPACE_MODEL_NAME + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SPACE_MODEL_NAME + "' occurs more than once!"));
                    }
                    spaceModelName = tag.getTextContent().trim();
                    break;
                case Tags.MOVEMENTCLASS:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !movementClass.isEmpty()) {
                        log.message("The tag '" + Tags.MOVEMENTCLASS + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.MOVEMENTCLASS + "' occurs more than once!"));
                    }
                    movementClass = tag.getTextContent().trim();
                    break;
                case Tags.SPACE_LAYER:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !spaceLayer.isEmpty()) {
                        log.message("The tag '" + Tags.SPACE_LAYER + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SPACE_LAYER + "' occurs more than once!"));
                    }
                    spaceLayer = tag.getTextContent().trim();
                    break;
                case Tags.ARMOR_TYPE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !armorType.isEmpty()) {
                        log.message("The tag '" + Tags.ARMOR_TYPE + "' occurs more than once!");
                        problemsAndWarnings.add(
                                new DisplayableProblem("info", "The tag '" + Tags.ARMOR_TYPE + "' occurs more than once!"));
                    }
                    armorType = tag.getTextContent().trim();
                    break;
                case Tags.SHIELD_ARMOR_TYPE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !shieldArmorType.isEmpty()) {
                        log.message("The tag '" + Tags.SHIELD_ARMOR_TYPE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SHIELD_ARMOR_TYPE + "' occurs more than once!"));
                    }
                    shieldArmorType = tag.getTextContent().trim();
                    break;
                case Tags.REQUIRED_PLANETS:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !requiredPlanets.isEmpty()) {
                        log.message("The tag '" + Tags.REQUIRED_PLANETS + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.REQUIRED_PLANETS + "' occurs more than once!"));
                    }
                    requiredPlanets = tag.getTextContent().trim();
                    break;
                case Tags.SHIP_CLASS:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !shipClass.isEmpty()) {
                        log.message("The tag '" + Tags.SHIP_CLASS + "' occurs more than once!");
                        problemsAndWarnings.add(
                                new DisplayableProblem("info", "The tag '" + Tags.SHIP_CLASS + "' occurs more than once!"));
                    }
                    shipClass = tag.getTextContent().trim();
                    break;
                case Tags.SPACEBEHAVIOR:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !spaceBehavior.isEmpty()) {
                        log.message("The tag '" + Tags.SPACEBEHAVIOR + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SPACEBEHAVIOR + "' occurs more than once!"));
                    }
                    spaceBehavior = tag.getTextContent().trim();
                    break;
                case Tags.DEATH_CLONE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !deathClone.isEmpty()) {
                        log.message("The tag '" + Tags.DEATH_CLONE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.DEATH_CLONE + "' occurs more than once!"));
                    }
                    deathClone = tag.getTextContent().trim();
                    // Getting the DeathClone Itself
                    break;
                case Tags.CATEGORYMASK:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !categoryMask.isEmpty()) {
                        log.message("The tag '" + Tags.CATEGORYMASK + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.CATEGORYMASK + "' occurs more than once!"));
                    }
                    categoryMask = tag.getTextContent().trim();
                    break;
                case Tags.RADAR_ICON_NAME:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !radarIconName.isEmpty()) {
                        log.message("The tag '" + Tags.RADAR_ICON_NAME + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.RADAR_ICON_NAME + "' occurs more than once!"));
                    }
                    radarIconName = tag.getTextContent().trim();
                    break;
                case Tags.RADAR_ICON_SIZE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !radarIconSize.isEmpty()) {
                        log.message("The tag '" + Tags.RADAR_ICON_SIZE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.RADAR_ICON_SIZE + "' occurs more than once!"));
                    }
                    radarIconSize = tag.getTextContent().trim();
                    break;
                case Tags.RADAR_ICON_SCALE_LAND:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !radarIconScaleLand.isEmpty()) {
                        log.message("The tag '" + Tags.RADAR_ICON_SCALE_LAND + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.RADAR_ICON_SCALE_LAND + "' occurs more than once!"));
                    }
                    radarIconScaleLand = tag.getTextContent().trim();
                    break;
                case Tags.RADAR_ICON_SCALE_SPACE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !radarIconScaleSpace.isEmpty()) {
                        log.message("The tag '" + Tags.RADAR_ICON_SCALE_SPACE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.RADAR_ICON_SCALE_SPACE + "' occurs more than once!"));
                    }
                    radarIconScaleSpace = tag.getTextContent().trim();
                    break;
                case Tags.TARGETING_PRIORITY_SET:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !targetingPriority.isEmpty()) {
                        log.message("The tag '" + Tags.TARGETING_PRIORITY_SET + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TARGETING_PRIORITY_SET + "' occurs more than once!"));
                    }
                    targetingPriority = tag.getTextContent().trim();
                    break;
                case Tags.TACTICAL_PRODUCTION_QUEUE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !tacticalProductionQueue.isEmpty()) {
                        log.message("The tag '" + Tags.TACTICAL_PRODUCTION_QUEUE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TACTICAL_PRODUCTION_QUEUE + "' occurs more than once!"));
                    }
                    tacticalProductionQueue = tag.getTextContent().trim();
                    break;
                case Tags.VARIANT_OF_EXISTING_TYPE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !variantOfExistingTypeName.isEmpty()) {
                        log.message("The tag '" + Tags.TACTICAL_PRODUCTION_QUEUE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TACTICAL_PRODUCTION_QUEUE + "' occurs more than once!"));
                    }
                    variantOfExistingTypeName = tag.getTextContent().trim();
                    variantOfExistingType = (SpaceUnit) Unit.findUnitByName(variantOfExistingTypeName);
                    break;
                case Tags.TACTICAL_BUILD_PREREQUISITES:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !tacticalBuildPrerequisites.isEmpty()) {
                        log.message("The tag '" + Tags.TACTICAL_BUILD_PREREQUISITES + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TACTICAL_BUILD_PREREQUISITES + "' occurs more than once!"));
                    }
                    tacticalBuildPrerequisites = tag.getTextContent().trim();
                    break;
                // Audio
                case Tags.SFXEVENT_BUILD_STARTED:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBuildStarted.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BUILD_STARTED + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BUILD_STARTED + "' occurs more than once!"));
                    }
                    soundBuildStarted = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_BUILD_CANCELLED:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBuildCancelled.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BUILD_CANCELLED + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BUILD_CANCELLED + "' occurs more than once!"));
                    }
                    soundBuildCancelled = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_BUILD_COMPLETE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBuildComplete.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BUILD_COMPLETE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BUILD_COMPLETE + "' occurs more than once!"));
                    }
                    soundBuildComplete = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_AMBIENT_LOOP:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundAmbientLoop.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_AMBIENT_LOOP + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_AMBIENT_LOOP + "' occurs more than once!"));
                    }
                    soundAmbientLoop = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_SELECT:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundSelect.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_SELECT + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_SELECT + "' occurs more than once!"));
                    }
                    soundSelect = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_MOVE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundMove.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_MOVE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_MOVE + "' occurs more than once!"));
                    }
                    soundMove = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_FLEET_MOVE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundFleetMove.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_FLEET_MOVE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_FLEET_MOVE + "' occurs more than once!"));
                    }
                    soundFleetMove = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_ATTACK:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundAttack.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_ATTACK + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_ATTACK + "' occurs more than once!"));
                    }
                    soundAttack = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_GUARD:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundGuard.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_GUARD + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_GUARD + "' occurs more than once!"));
                    }
                    soundGuard = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_BARRAGE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBarrage.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BARRAGE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BARRAGE + "' occurs more than once!"));
                    }
                    soundBarrage = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_MOVE_INTO_ASTEROID_FIELD:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundMoveIntoAsteroids.isEmpty()) {
                        System.out
                                .println("The tag '" + Tags.SFXEVENT_MOVE_INTO_ASTEROID_FIELD + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_MOVE_INTO_ASTEROID_FIELD + "' occurs more than once!"));
                    }
                    soundMoveIntoAsteroids = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_MOVE_INTO_NEBULA:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundMoveIntoNebula.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_MOVE_INTO_NEBULA + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_MOVE_INTO_NEBULA + "' occurs more than once!"));
                    }
                    soundMoveIntoNebula = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_DAMAGED_BY_ASTEROID:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundDamageByAsteroid.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_DAMAGED_BY_ASTEROID + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_DAMAGED_BY_ASTEROID + "' occurs more than once!"));
                    }
                    soundDamageByAsteroid = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_BOMBARD_SELECT_TARGET:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBombardSelectedTarget.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BOMBARD_SELECT_TARGET + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BOMBARD_SELECT_TARGET + "' occurs more than once!"));
                    }
                    soundBombardSelectedTarget = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_BOMBARD_INCOMING:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundBombardementIncoming.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_BOMBARD_INCOMING + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_BOMBARD_INCOMING + "' occurs more than once!"));
                    }
                    soundBombardementIncoming = tag.getTextContent().trim();
                    break;
                // Add Property for Hardpoint Attack
                // Add Property for Hardpoint Destroyed
                case Tags.SFXEVENT_ENGINE_IDLE_LOOP:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundEngineIdleLoop.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_ENGINE_IDLE_LOOP + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_ENGINE_IDLE_LOOP + "' occurs more than once!"));
                    }
                    soundEngineIdleLoop = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_ENGINE_MOVING_LOOP:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundEngineMoveLoop.isEmpty()) {
                        log.message("The tag '" + Tags.SFXEVENT_ENGINE_MOVING_LOOP + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_ENGINE_MOVING_LOOP + "' occurs more than once!"));
                    }
                    soundEngineMoveLoop = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_ENGINE_CINEMATIC_FOCUS_LOOP:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundCinematicEngineLoop.isEmpty()) {
                        log.message(
                                "The tag '" + Tags.SFXEVENT_ENGINE_CINEMATIC_FOCUS_LOOP + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_ENGINE_CINEMATIC_FOCUS_LOOP + "' occurs more than once!"));
                    }
                    soundCinematicEngineLoop = tag.getTextContent().trim();
                    break;
                case Tags.SFXEVENT_HEALTH_CRITICAL_WARNING:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundHealthCritical.isEmpty()) {
                        System.out
                                .println("The tag '" + Tags.SFXEVENT_HEALTH_CRITICAL_WARNING + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SFXEVENT_HEALTH_CRITICAL_WARNING + "' occurs more than once!"));
                    }
                    soundHealthCritical = tag.getTextContent().trim();
                    break;
                case Tags.DEATH_SFXEVENT_START_DIE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && !soundDie.isEmpty()) {
                        log.message("The tag '" + Tags.DEATH_SFXEVENT_START_DIE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.DEATH_SFXEVENT_START_DIE + "' occurs more than once!"));
                    }
                    soundDie = tag.getTextContent().trim();
                    break;
                // ArrayList String
                case Tags.HARDPOINTS:
                    this.lastProcessedTag = tag.getNodeName();
                    hardpoints.clear();
                    if (!spaceInitialized && !hardpoints.isEmpty()) {
                        log.message("The tag '" + Tags.HARDPOINTS + "' occurs more than once!");
                        problemsAndWarnings.add(
                                new DisplayableProblem("info", "The tag '" + Tags.HARDPOINTS + "' occurs more than once!"));
                    }
                    String rawHardpoints = tag.getTextContent();
                    if (rawHardpoints.length() > General.MAX_TAG_CHARACTERS) {
                        log.message(
                                "Your Hardpoint list exceeds the EaW character Tag limit. The game wont load your Hardpoints.");
                        problemsAndWarnings.add(new DisplayableProblem("critical",
                                "Your Hardpoint list exceeds the EaW character Tag limit. The game wont load your Hardpoints."));
                    }
                    String[] splitHardpoints = rawHardpoints.split(",");
                    for (String hardpoint : splitHardpoints) {
                        if (!spaceInitialized && !hardpoint.isEmpty()) {
                            hardpoints.add(hardpoint.trim());
                        }
                    }
                    break;
                // Integer
                case Tags.SELECT_BOX_SCALE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && selectBoxScale != EMPTY) {
                        log.message("The tag '" + Tags.SELECT_BOX_SCALE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SELECT_BOX_SCALE + "' occurs more than once!"));
                    }
                    selectBoxScale = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.SELECT_BOX_Z_ADJUST:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && selectBoxZAdjust != EMPTY) {
                        log.message("The tag '" + Tags.SELECT_BOX_Z_ADJUST + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SELECT_BOX_Z_ADJUST + "' occurs more than once!"));
                    }
                    selectBoxZAdjust = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.RANKING_IN_CATEGORY:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && rankingInCategory != EMPTY) {
                        log.message("The tag '" + Tags.RANKING_IN_CATEGORY + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.RANKING_IN_CATEGORY + "' occurs more than once!"));
                    }
                    rankingInCategory = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.DAMAGE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && damage != EMPTY) {
                        log.message("The tag '" + Tags.DAMAGE + "' occurs more than once!");
                        problemsAndWarnings.add(
                                new DisplayableProblem("info", "The tag '" + Tags.DAMAGE + "' occurs more than once!"));
                    }
                    damage = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.ENERGY_CAPACITY:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && energy != EMPTY) {
                        log.message("The tag '" + Tags.ENERGY_CAPACITY + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ENERGY_CAPACITY + "' occurs more than once!"));
                    }
                    energy = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.ENERGY_REFRESH_RATE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && energyRefreshRate != EMPTY) {
                        log.message("The tag '" + Tags.ENERGY_REFRESH_RATE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ENERGY_REFRESH_RATE + "' occurs more than once!"));
                    }
                    energyRefreshRate = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.SQUADRON_CAPACITY:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && squadronCapacity != EMPTY) {
                        log.message("The tag '" + Tags.SQUADRON_CAPACITY + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SQUADRON_CAPACITY + "' occurs more than once!"));
                    }
                    squadronCapacity = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.TRANSPORT_CAPACITY:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && transportCapacity != EMPTY) {
                        log.message("The tag '" + Tags.TRANSPORT_CAPACITY + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TRANSPORT_CAPACITY + "' occurs more than once!"));
                    }
                    transportCapacity = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.NUMBER_PER_SQUADRON:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && numberPerSquadron != EMPTY) {
                        log.message("The tag '" + Tags.NUMBER_PER_SQUADRON + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.NUMBER_PER_SQUADRON + "' occurs more than once!"));
                    }
                    numberPerSquadron = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.AI_COMBAT_POWER:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && aiCombatPower != EMPTY) {
                        log.message("The tag '" + Tags.AI_COMBAT_POWER + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.AI_COMBAT_POWER + "' occurs more than once!"));
                    }
                    aiCombatPower = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.BANK_TURN_ANGLE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && bankTurnAngle != EMPTY) {
                        log.message("The tag '" + Tags.BANK_TURN_ANGLE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.BANK_TURN_ANGLE + "' occurs more than once!"));
                    }
                    bankTurnAngle = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                // doubles
                case Tags.SPACE_FOW_REVEAL_RANGE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && revealRange != EMPTY) {
                        log.message("The tag '" + Tags.SPACE_FOW_REVEAL_RANGE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.SPACE_FOW_REVEAL_RANGE + "' occurs more than once!"));
                    }
                    revealRange = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.TARGETING_MAX_ATTACK_DISTANCE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && attackDistance != EMPTY) {
                        log.message("The tag '" + Tags.TARGETING_MAX_ATTACK_DISTANCE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.TARGETING_MAX_ATTACK_DISTANCE + "' occurs more than once!"));
                    }
                    attackDistance = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.GUARD_CHASE_RANGE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && guardChaseRange != EMPTY) {
                        log.message("The tag '" + Tags.GUARD_CHASE_RANGE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.GUARD_CHASE_RANGE + "' occurs more than once!"));
                    }
                    guardChaseRange = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.ATTACK_MOVE_RESPONSE_RANGE:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && attackMoveResponseRange != EMPTY) {
                        log.message("The tag '" + Tags.ATTACK_MOVE_RESPONSE_RANGE + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ATTACK_MOVE_RESPONSE_RANGE + "' occurs more than once!"));
                    }
                    attackMoveResponseRange = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_SPEED:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && maxSpeed != EMPTY) {
                        log.message("The tag '" + Tags.MAX_SPEED + "' occurs more than once!");
                        problemsAndWarnings.add(
                                new DisplayableProblem("info", "The tag '" + Tags.MAX_SPEED + "' occurs more than once!"));
                    }
                    maxSpeed = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_RATE_OF_TURN:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && maxRateOfTurn != EMPTY) {
                        log.message("The tag '" + Tags.MAX_RATE_OF_TURN + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.MAX_RATE_OF_TURN + "' occurs more than once!"));
                    }
                    maxRateOfTurn = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_RATE_OF_ROLL:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && maxRateOfRoll != EMPTY) {
                        log.message("The tag '" + Tags.MAX_RATE_OF_ROLL + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.MAX_RATE_OF_ROLL + "' occurs more than once!"));
                    }
                    maxRateOfRoll = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.HYPERSPACE_SPEED:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && hyperspaceSpeed != EMPTY) {
                        log.message("The tag '" + Tags.HYPERSPACE_SPEED + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.HYPERSPACE_SPEED + "' occurs more than once!"));
                    }
                    hyperspaceSpeed = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.LAYER_Z_ADJUST:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!spaceInitialized && layerZAdjust != EMPTY) {
                        log.message("The tag '" + Tags.LAYER_Z_ADJUST + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.LAYER_Z_ADJUST + "' occurs more than once!"));
                    }
                    layerZAdjust = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                // Booleans
                case Tags.HYPERSPACE:
                    this.lastProcessedTag = tag.getNodeName();
                    hyperspace = General.yesNoToBoolean(tag.getTextContent());
                    break;
                case Tags.SURFACE_BOMBARDMENT_CAPABLE:
                    this.lastProcessedTag = tag.getNodeName();
                    surfaceBombardementCapable = General.yesNoToBoolean(tag.getTextContent());
                    break;
                case Tags.BUILD_TAB_SPACE_UNITS:
                    this.lastProcessedTag = tag.getNodeName();
                    buildTabSpaceUnits = General.yesNoToBoolean(tag.getTextContent());
                    break;
                case Tags.COLLIDABLE_BY_PROJECTILE_LIVING:
                    this.lastProcessedTag = tag.getNodeName();
                    collidableByProjectileLiving = General.yesNoToBoolean(tag.getTextContent());
                    break;
                case Tags.SPACE_FULL_STOP_COMMAND:
                    this.lastProcessedTag = tag.getNodeName();
                    fullStopCommand = General.yesNoToBoolean(tag.getTextContent());
                    break;
                case Tags.IS_VISIBLE_ON_RADAR:
                    this.lastProcessedTag = tag.getNodeName();
                    isVisibleOnRadar = General.yesNoToBoolean(tag.getTextContent());
                    break;
                // Objects
                case Tags.UNIT_ABILITIES_DATA:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!unitAbilitiesData.isEmpty()) {
                        log.message("The tag '" + Tags.UNIT_ABILITIES_DATA + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.UNIT_ABILITIES_DATA + "' occurs more than once!"));
                    }
                    unitAbilitiesData.clear();
                    unitAbilitiesData.addAll(Arrays.asList(AbilityParser.parseUnitAbilitiesData(tag, SpaceUnit.this)));
                    break;
                case Tags.ABILITIES:
                    this.lastProcessedTag = tag.getNodeName();
                    if (!abilities.isEmpty()) {
                        log.message("The tag '" + Tags.ABILITIES + "' occurs more than once!");
                        problemsAndWarnings.add(new DisplayableProblem("info",
                                "The tag '" + Tags.ABILITIES + "' occurs more than once!"));
                    }
                    abilities.clear();
                    abilities.addAll(Arrays.asList(AbilityParser.parseAbilities(tag, SpaceUnit.this)));
                    break;
            }
        }
        spaceInitialized = true;
        return 0;
    }

    private void loadOtherData() {
        // Reference Abilities
        for (UnitAbilityData abilityData : unitAbilitiesData) {
            String activatedAbility = abilityData.getActivatedAbilityName();
            for (Ability ability : abilities) {
                if (ability.getName().equalsIgnoreCase(activatedAbility)) {
                    abilityData.setActivatedAbility(ability);
                    break;
                }
            }
        }
    }

    @Override
    public Document toDocument() {
        Document document = null;
        try {
            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            document = builder.newDocument();
            // Case 1: Edit Existing Document
            if (xml == null || body == null) {
                File file = new File(Paths.get("src/org/rawedit/unitscreator/unit/templates/", "space.xml").toUri());
                if (file.exists()) {
                    Document doc = builder.parse(file);
                    body = doc;
                } else {
                    log.warning("File does not exist");
                    return null;
                }
            }
            Node unit = body.getChildNodes().item(index);
            unit.getAttributes().getNamedItem("Name").setTextContent(name);
            NodeList childs = unit.getChildNodes();
            for (int i = 0; i < childs.getLength(); i++) {
                Node child = childs.item(i);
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
                        child.setTextContent(General.booleanToYesNo(this.isVictoryRelevant));
                        break;
                    case Tags.ENCYCLOPEDIA_UNIT_CLASS:
                        child.setTextContent(String.valueOf(unitClass));
                        break;
                    case Tags.ENCYCLOPEDIA_GOOD_AGAINST:
                        child.setTextContent(String.valueOf(goodAgainst));
                        break;
                    case Tags.ENCYCLOPEDIA_VULNERABLE_TO:
                        child.setTextContent(String.valueOf(vulnurableAgainst));
                        break;
                    case Tags.SPACE_MODEL_NAME:
                        child.setTextContent(String.valueOf(spaceModelName));
                        break;
                    case Tags.MOVEMENTCLASS:
                        child.setTextContent(String.valueOf(movementClass));
                        break;
                    case Tags.SPACE_LAYER:
                        child.setTextContent(String.valueOf(spaceLayer));
                        break;
                    case Tags.ARMOR_TYPE:
                        child.setTextContent(String.valueOf(armorType));
                        break;
                    case Tags.SHIELD_ARMOR_TYPE:
                        child.setTextContent(String.valueOf(shieldArmorType));
                        break;
                    case Tags.REQUIRED_PLANETS:
                        child.setTextContent(String.valueOf(requiredPlanets));
                        break;
                    case Tags.SHIP_CLASS:
                        child.setTextContent(String.valueOf(shipClass));
                        break;
                    case Tags.SPACEBEHAVIOR:
                        child.setTextContent(String.valueOf(spaceBehavior));
                        break;
                    case Tags.DEATH_CLONE:
                        // Set Death Clone
                        break;
                    case Tags.CATEGORYMASK:
                        child.setTextContent(String.valueOf(categoryMask));
                        break;
                    case Tags.RADAR_ICON_NAME:
                        child.setTextContent(String.valueOf(radarIconName));
                        break;
                    case Tags.RADAR_ICON_SIZE:
                        child.setTextContent(String.valueOf(radarIconSize));
                        break;
                    case Tags.RADAR_ICON_SCALE_LAND:
                        child.setTextContent(String.valueOf(radarIconScaleLand));
                        break;
                    case Tags.RADAR_ICON_SCALE_SPACE:
                        child.setTextContent(String.valueOf(radarIconScaleSpace));
                        break;
                    case Tags.TARGETING_PRIORITY_SET:
                        child.setTextContent(String.valueOf(targetingPriority));
                        break;
                    case Tags.TACTICAL_PRODUCTION_QUEUE:
                        child.setTextContent(String.valueOf(tacticalProductionQueue));
                        break;
                    case Tags.TACTICAL_BUILD_PREREQUISITES:
                        child.setTextContent(String.valueOf(tacticalBuildPrerequisites));
                        break;
                    // Audio
                    case Tags.SFXEVENT_BUILD_STARTED:
                        child.setTextContent(String.valueOf(soundBuildStarted));
                        break;
                    case Tags.SFXEVENT_BUILD_CANCELLED:
                        child.setTextContent(String.valueOf(soundBuildCancelled));
                        break;
                    case Tags.SFXEVENT_BUILD_COMPLETE:
                        child.setTextContent(String.valueOf(soundBuildComplete));
                        break;
                    case Tags.SFXEVENT_AMBIENT_LOOP:
                        child.setTextContent(String.valueOf(soundAmbientLoop));
                        break;
                    case Tags.SFXEVENT_SELECT:
                        child.setTextContent(String.valueOf(soundSelect));
                        break;
                    case Tags.SFXEVENT_MOVE:
                        child.setTextContent(String.valueOf(soundMove));
                        break;
                    case Tags.SFXEVENT_FLEET_MOVE:
                        child.setTextContent(String.valueOf(soundFleetMove));
                        break;
                    case Tags.SFXEVENT_ATTACK:
                        child.setTextContent(String.valueOf(soundAttack));
                        break;
                    case Tags.SFXEVENT_GUARD:
                        child.setTextContent(String.valueOf(soundGuard));
                        break;
                    case Tags.SFXEVENT_BARRAGE:
                        child.setTextContent(String.valueOf(soundBarrage));
                        break;
                    case Tags.SFXEVENT_MOVE_INTO_ASTEROID_FIELD:
                        child.setTextContent(String.valueOf(soundMoveIntoAsteroids));
                        break;
                    case Tags.SFXEVENT_MOVE_INTO_NEBULA:
                        child.setTextContent(String.valueOf(soundMoveIntoNebula));
                        break;
                    case Tags.SFXEVENT_DAMAGED_BY_ASTEROID:
                        child.setTextContent(String.valueOf(soundDamageByAsteroid));
                        break;
                    case Tags.SFXEVENT_BOMBARD_SELECT_TARGET:
                        child.setTextContent(String.valueOf(soundBombardSelectedTarget));
                        break;
                    case Tags.SFXEVENT_BOMBARD_INCOMING:
                        child.setTextContent(String.valueOf(soundBombardementIncoming));
                        break;
                    // Add Property for Hardpoint Attack
                    // Add Property for Hardpoint Destroyed
                    case Tags.SFXEVENT_ENGINE_IDLE_LOOP:
                        child.setTextContent(String.valueOf(soundEngineIdleLoop));
                        break;
                    case Tags.SFXEVENT_ENGINE_MOVING_LOOP:
                        child.setTextContent(String.valueOf(soundEngineMoveLoop));
                        break;
                    case Tags.SFXEVENT_ENGINE_CINEMATIC_FOCUS_LOOP:
                        child.setTextContent(String.valueOf(soundCinematicEngineLoop));
                        break;
                    case Tags.SFXEVENT_HEALTH_CRITICAL_WARNING:
                        child.setTextContent(String.valueOf(soundHealthCritical));
                        break;
                    case Tags.DEATH_SFXEVENT_START_DIE:
                        child.setTextContent(String.valueOf(soundDie));
                        break;
                    // ArrayList String
                    case Tags.HARDPOINTS:
                        StringBuilder hps = new StringBuilder();
                        for (int x = 0; x < hardpoints.size(); x++) {
                            if (x != (hardpoints.size() - 1) && x != 0) {
                                hps.append("\t\t\t").append(hardpoints.get(x)).append(",\n");
                            } else if (x == 0) {
                                hps = new StringBuilder("\n\t\t\t" + hardpoints.get(x) + ",\n");
                            } else {
                                hps.append("\t\t\t").append(hardpoints.get(x)).append("\n\t\t");
                            }
                        }
                        child.setTextContent(hps.toString());
                        break;
                    // Integer
                    case Tags.SELECT_BOX_SCALE:
                        child.setTextContent(String.valueOf(selectBoxScale));
                        break;
                    case Tags.SELECT_BOX_Z_ADJUST:
                        child.setTextContent(String.valueOf(selectBoxZAdjust));
                        break;
                    case Tags.RANKING_IN_CATEGORY:
                        child.setTextContent(String.valueOf(rankingInCategory));
                        break;
                    case Tags.SQUADRON_CAPACITY:
                        child.setTextContent(String.valueOf(squadronCapacity));
                        break;
                    case Tags.TRANSPORT_CAPACITY:
                        child.setTextContent(String.valueOf(transportCapacity));
                        break;
                    case Tags.NUMBER_PER_SQUADRON:
                        child.setTextContent(String.valueOf(numberPerSquadron));
                        break;
                    // doubles
                    case Tags.LAYER_Z_ADJUST:
                        child.setTextContent(String.valueOf(layerZAdjust));
                        break;
                    case Tags.DAMAGE:
                        child.setTextContent(String.valueOf(damage));
                        break;
                    case Tags.ENERGY_CAPACITY:
                        child.setTextContent(String.valueOf(energy));
                        break;
                    case Tags.ENERGY_REFRESH_RATE:
                        child.setTextContent(String.valueOf(energyRefreshRate));
                        break;
                    case Tags.AI_COMBAT_POWER:
                        child.setTextContent(String.valueOf(aiCombatPower));
                        break;
                    case Tags.SPACE_FOW_REVEAL_RANGE:
                        child.setTextContent(String.valueOf(revealRange));
                        break;
                    case Tags.TARGETING_MAX_ATTACK_DISTANCE:
                        child.setTextContent(String.valueOf(attackDistance));
                        break;
                    case Tags.GUARD_CHASE_RANGE:
                        child.setTextContent(String.valueOf(guardChaseRange));
                        break;
                    case Tags.ATTACK_MOVE_RESPONSE_RANGE:
                        child.setTextContent(String.valueOf(attackMoveResponseRange));
                        break;
                    case Tags.MAX_SPEED:
                        child.setTextContent(String.valueOf(maxSpeed));
                        break;
                    case Tags.MAX_RATE_OF_TURN:
                        child.setTextContent(String.valueOf(maxRateOfTurn));
                        break;
                    case Tags.MAX_RATE_OF_ROLL:
                        child.setTextContent(String.valueOf(maxRateOfRoll));
                        break;
                    case Tags.BANK_TURN_ANGLE:
                        child.setTextContent(String.valueOf(bankTurnAngle));
                        break;
                    case Tags.HYPERSPACE_SPEED:
                        child.setTextContent(String.valueOf(hyperspaceSpeed));
                        break;
                    // Booleans
                    case Tags.HYPERSPACE:
                        child.setTextContent(General.booleanToYesNo(hyperspace));
                        break;
                    case Tags.SURFACE_BOMBARDMENT_CAPABLE:
                        child.setTextContent(General.booleanToYesNo(surfaceBombardementCapable));
                        break;
                    case Tags.BUILD_TAB_SPACE_UNITS:
                        child.setTextContent(General.booleanToYesNo(buildTabSpaceUnits));
                        break;
                    case Tags.COLLIDABLE_BY_PROJECTILE_LIVING:
                        child.setTextContent(General.booleanToYesNo(collidableByProjectileLiving));
                        break;
                    case Tags.SPACE_FULL_STOP_COMMAND:
                        child.setTextContent(General.booleanToYesNo(fullStopCommand));
                        break;
                    case Tags.IS_VISIBLE_ON_RADAR:
                        child.setTextContent(General.booleanToYesNo(isVisibleOnRadar));
                        break;
                }
            }
            Node importedUnit = document.importNode(unit, true);
            document.appendChild(importedUnit);
        } catch (Exception e) {
            log.error(e);
        }
        return document;
    }

    private void loadDataFromExistingType() {
        if (!variantOfExistingTypeName.isEmpty()) {
            if (variantOfExistingType != null) {
                // Other
                if (noColorisationColor == null) {
                    noColorisationColor = variantOfExistingType.noColorisationColor;
                }
                if (hardpoints.isEmpty()) {
                    hardpoints = variantOfExistingType.hardpoints;
                }
                if (clone == null) {
                    clone = variantOfExistingType.clone;
                }
                // Strings
                if (unitClass.isEmpty()) {
                    unitClass = variantOfExistingType.unitClass;
                }
                if (goodAgainst.isEmpty()) {
                    goodAgainst = variantOfExistingType.goodAgainst;
                }
                if (vulnurableAgainst.isEmpty()) {
                    vulnurableAgainst = variantOfExistingType.vulnurableAgainst;
                }
                if (spaceModelName.isEmpty()) {
                    spaceModelName = variantOfExistingType.spaceModelName;
                }
                if (movementClass.isEmpty()) {
                    movementClass = variantOfExistingType.movementClass;
                }
                if (spaceLayer.isEmpty()) {
                    spaceLayer = variantOfExistingType.spaceLayer;
                }
                if (armorType.isEmpty()) {
                    armorType = variantOfExistingType.armorType;
                }
                if (shieldArmorType.isEmpty()) {
                    shieldArmorType = variantOfExistingType.shieldArmorType;
                }
                if (requiredPlanets.isEmpty()) {
                    requiredPlanets = variantOfExistingType.requiredPlanets;
                }
                if (shipClass.isEmpty()) {
                    shipClass = variantOfExistingType.shipClass;
                }
                if (spaceBehavior.isEmpty()) {
                    spaceBehavior = variantOfExistingType.spaceBehavior;
                }
                if (deathClone.isEmpty()) {
                    deathClone = variantOfExistingType.deathClone;
                }
                if (categoryMask.isEmpty()) {
                    categoryMask = variantOfExistingType.categoryMask;
                }
                if (radarIconName.isEmpty()) {
                    radarIconName = variantOfExistingType.radarIconName;
                }
                if (radarIconSize.isEmpty()) {
                    radarIconSize = variantOfExistingType.radarIconSize;
                }
                if (radarIconScaleLand.isEmpty()) {
                    radarIconScaleLand = variantOfExistingType.radarIconScaleLand;
                }
                if (radarIconScaleSpace.isEmpty()) {
                    radarIconScaleSpace = variantOfExistingType.radarIconScaleSpace;
                }
                if (targetingPriority.isEmpty()) {
                    targetingPriority = variantOfExistingType.targetingPriority;
                }
                if (tacticalProductionQueue.isEmpty()) {
                    tacticalProductionQueue = variantOfExistingType.tacticalProductionQueue;
                }
                if (soundBuildStarted.isEmpty()) {
                    soundBuildStarted = variantOfExistingType.soundBuildStarted;
                }
                if (soundBuildCancelled.isEmpty()) {
                    soundBuildCancelled = variantOfExistingType.soundBuildCancelled;
                }
                if (soundBuildComplete.isEmpty()) {
                    soundBuildComplete = variantOfExistingType.soundBuildComplete;
                }
                if (soundAmbientLoop.isEmpty()) {
                    soundAmbientLoop = variantOfExistingType.soundAmbientLoop;
                }
                if (soundSelect.isEmpty()) {
                    soundSelect = variantOfExistingType.soundSelect;
                }
                if (soundMove.isEmpty()) {
                    soundMove = variantOfExistingType.soundMove;
                }
                if (soundFleetMove.isEmpty()) {
                    soundFleetMove = variantOfExistingType.soundFleetMove;
                }
                if (soundAttack.isEmpty()) {
                    soundAttack = variantOfExistingType.soundAttack;
                }
                if (soundGuard.isEmpty()) {
                    soundGuard = variantOfExistingType.soundGuard;
                }
                if (soundStop.isEmpty()) {
                    soundStop = variantOfExistingType.soundStop;
                }
                if (soundBarrage.isEmpty()) {
                    soundBarrage = variantOfExistingType.soundBarrage;
                }
                if (soundMoveIntoAsteroids.isEmpty()) {
                    soundMoveIntoAsteroids = variantOfExistingType.soundMoveIntoAsteroids;
                }
                if (soundMoveIntoNebula.isEmpty()) {
                    soundMoveIntoNebula = variantOfExistingType.soundMoveIntoNebula;
                }
                if (soundDamageByAsteroid.isEmpty()) {
                    soundDamageByAsteroid = variantOfExistingType.soundDamageByAsteroid;
                }
                if (soundBombardSelectedTarget.isEmpty()) {
                    soundBombardSelectedTarget = variantOfExistingType.soundBombardSelectedTarget;
                }
                if (soundBombardementIncoming.isEmpty()) {
                    soundBombardementIncoming = variantOfExistingType.soundBombardementIncoming;
                }
                if (soundEngineIdleLoop.isEmpty()) {
                    soundEngineIdleLoop = variantOfExistingType.soundEngineIdleLoop;
                }
                if (soundEngineMoveLoop.isEmpty()) {
                    soundEngineMoveLoop = variantOfExistingType.soundEngineMoveLoop;
                }
                if (soundCinematicEngineLoop.isEmpty()) {
                    soundCinematicEngineLoop = variantOfExistingType.soundCinematicEngineLoop;
                }
                if (soundHealthCritical.isEmpty()) {
                    soundHealthCritical = variantOfExistingType.soundHealthCritical;
                }
                if (textID.isEmpty()) {
                    textID = variantOfExistingType.textID;
                }
                if (textTooltip.isEmpty()) {
                    textTooltip = variantOfExistingType.textTooltip;
                }
                if (affiliation.isEmpty()) {
                    affiliation = variantOfExistingType.affiliation;
                }
                if (icon.isEmpty()) {
                    icon = variantOfExistingType.icon;
                }
                if (behavior.isEmpty()) {
                    behavior = variantOfExistingType.behavior;
                }
                if (luaScriptName.isEmpty()) {
                    luaScriptName = variantOfExistingType.luaScriptName;
                }
                // Ints
                if (costGC == EMPTY) {
                    costGC = variantOfExistingType.costGC;
                }
                if (costSk == EMPTY) {
                    costSk = variantOfExistingType.costSk;
                }
                if (techLevel == EMPTY) {
                    techLevel = variantOfExistingType.techLevel;
                }
                if (starBaseLevel == EMPTY) {
                    starBaseLevel = variantOfExistingType.starBaseLevel;
                }
                if (groundBaseLevel == EMPTY) {
                    groundBaseLevel = variantOfExistingType.groundBaseLevel;
                }
                if (buildTimeGC == EMPTY) {
                    buildTimeGC = variantOfExistingType.buildTimeGC;
                }
                if (buildTimeSk == EMPTY) {
                    buildTimeSk = variantOfExistingType.buildTimeSk;
                }
                if (buildLimit == EMPTY) {
                    buildLimit = variantOfExistingType.buildLimit;
                }
                if (lifetimeLimit == EMPTY) {
                    lifetimeLimit = variantOfExistingType.lifetimeLimit;
                }
                if (popCap == EMPTY) {
                    popCap = variantOfExistingType.popCap;
                }
                // Doubles
                if (health == EMPTY) {
                    health = variantOfExistingType.health;
                }
                if (autoHealth == EMPTY) {
                    autoHealth = variantOfExistingType.autoHealth;
                }
                if (shieldPoints == EMPTY) {
                    shieldPoints = variantOfExistingType.shieldPoints;
                }
                if (shieldRefresh == EMPTY) {
                    shieldRefresh = variantOfExistingType.shieldRefresh;
                }
                if (scale == EMPTY) {
                    scale = variantOfExistingType.scale;
                }
                if (selectBoxZAdjust == EMPTY) {
                    selectBoxZAdjust = variantOfExistingType.selectBoxZAdjust;
                }
                if (bankTurnAngle == EMPTY) {
                    bankTurnAngle = variantOfExistingType.bankTurnAngle;
                }
                if (rankingInCategory == EMPTY) {
                    rankingInCategory = variantOfExistingType.rankingInCategory;
                }
                if (layerZAdjust == EMPTY) {
                    layerZAdjust = variantOfExistingType.layerZAdjust;
                }
                if (squadronCapacity == EMPTY) {
                    squadronCapacity = variantOfExistingType.squadronCapacity;
                }
                if (transportCapacity == EMPTY) {
                    transportCapacity = variantOfExistingType.transportCapacity;
                }
                if (numberPerSquadron == EMPTY) {
                    numberPerSquadron = variantOfExistingType.numberPerSquadron;
                }
                if (revealRange == EMPTY) {
                    revealRange = variantOfExistingType.revealRange;
                }
                if (attackDistance == EMPTY) {
                    attackDistance = variantOfExistingType.attackDistance;
                }
                if (guardChaseRange == EMPTY) {
                    guardChaseRange = variantOfExistingType.guardChaseRange;
                }
                if (attackMoveResponseRange == EMPTY) {
                    attackMoveResponseRange = variantOfExistingType.attackMoveResponseRange;
                }
                if (maxSpeed == EMPTY) {
                    maxSpeed = variantOfExistingType.maxSpeed;
                }
                if (maxRateOfTurn == EMPTY) {
                    maxRateOfTurn = variantOfExistingType.maxRateOfTurn;
                }
                if (maxRateOfRoll == EMPTY) {
                    maxRateOfRoll = variantOfExistingType.maxRateOfRoll;
                }
                if (damage == EMPTY) {
                    damage = variantOfExistingType.damage;
                }
                if (energy == EMPTY) {
                    energy = variantOfExistingType.energy;
                }
                if (energyRefreshRate == EMPTY) {
                    energyRefreshRate = variantOfExistingType.energyRefreshRate;
                }
                if (aiCombatPower == EMPTY) {
                    aiCombatPower = variantOfExistingType.aiCombatPower;
                }
                if (hyperspaceSpeed == EMPTY) {
                    hyperspaceSpeed = variantOfExistingType.hyperspaceSpeed;
                }
            } else {
                log.warning("The Variant was not correctly loaded");
            }
        }
    }

    public Color getNoColorisationColor() {
        return noColorisationColor;
    }

    public void setNoColorizationColor(Color noColorizationColor) {
        this.noColorisationColor = noColorizationColor;
    }

    public ArrayList<String> getHardpoints() {
        return hardpoints;
    }

    public void setHardpoints(ArrayList<String> hardpoints) {
        this.hardpoints = hardpoints;
    }

    public DeathClone getClone() {
        return clone;
    }

    public void setClone(DeathClone clone) {
        this.clone = clone;
    }

    public String getUnitClass() {
        return unitClass;
    }

    public void setUnitClass(String unitClass) {
        this.unitClass = unitClass;
    }

    public String getGoodAgainst() {
        return goodAgainst;
    }

    public void setGoodAgainst(String goodAgainst) {
        this.goodAgainst = goodAgainst;
    }

    public String getVulnurableAgainst() {
        return vulnurableAgainst;
    }

    public void setVulnurableAgainst(String vulnurableAgainst) {
        this.vulnurableAgainst = vulnurableAgainst;
    }

    public String getSpaceModelName() {
        return spaceModelName;
    }

    public void setSpaceModelName(String spaceModelName) {
        this.spaceModelName = spaceModelName;
    }

    public String getMovementClass() {
        return movementClass;
    }

    public void setMovementClass(String movementClass) {
        this.movementClass = movementClass;
    }

    public String getSpaceLayer() {
        return spaceLayer;
    }

    public void setSpaceLayer(String spaceLayer) {
        this.spaceLayer = spaceLayer;
    }

    public String getArmorType() {
        return armorType;
    }

    public void setArmorType(String armorType) {
        this.armorType = armorType;
    }

    public String getShieldArmorType() {
        return shieldArmorType;
    }

    public void setShieldArmorType(String shieldArmorType) {
        this.shieldArmorType = shieldArmorType;
    }

    public String getRequiredPlanets() {
        return requiredPlanets;
    }

    public void setRequiredPlanets(String requiredPlanets) {
        this.requiredPlanets = requiredPlanets;
    }

    public String getShipClass() {
        return shipClass;
    }

    public void setShipClass(String shipClass) {
        this.shipClass = shipClass;
    }

    public String getSpaceBehavior() {
        return spaceBehavior;
    }

    public void setSpaceBehavior(String spaceBehavior) {
        this.spaceBehavior = spaceBehavior;
    }

    public String getDeathClone() {
        return deathClone;
    }

    public void setDeathClone(String deathClone) {
        this.deathClone = deathClone;
    }

    public String getCategoryMask() {
        return categoryMask;
    }

    public void setCategoryMask(String categoryMask) {
        this.categoryMask = categoryMask;
    }

    public String getRadarIconName() {
        return radarIconName;
    }

    public void setRadarIconName(String radarIconName) {
        this.radarIconName = radarIconName;
    }

    public String getRadarIconSize() {
        return radarIconSize;
    }

    public void setRadarIconSize(String radarIconSize) {
        this.radarIconSize = radarIconSize;
    }

    public String getRadarIconScaleLand() {
        return radarIconScaleLand;
    }

    public void setRadarIconScaleLand(String radarIconScaleLand) {
        this.radarIconScaleLand = radarIconScaleLand;
    }

    public String getRadarIconScaleSpace() {
        return radarIconScaleSpace;
    }

    public void setRadarIconScaleSpace(String radarIconScaleSpace) {
        this.radarIconScaleSpace = radarIconScaleSpace;
    }

    public String getTargetingPriority() {
        return targetingPriority;
    }

    public void setTargetingPriority(String targetingPriority) {
        this.targetingPriority = targetingPriority;
    }

    public String getTacticalProductionQueue() {
        return tacticalProductionQueue;
    }

    public void setTacticalProductionQueue(String tacticalProductionQueue) {
        this.tacticalProductionQueue = tacticalProductionQueue;
    }

    public String getSoundBuildStarted() {
        return soundBuildStarted;
    }

    public void setSoundBuildStarted(String soundBuildStarted) {
        this.soundBuildStarted = soundBuildStarted;
    }

    public String getSoundBuildCancelled() {
        return soundBuildCancelled;
    }

    public void setSoundBuildCancelled(String soundBuildCancelled) {
        this.soundBuildCancelled = soundBuildCancelled;
    }

    public String getSoundBuildComplete() {
        return soundBuildComplete;
    }

    public void setSoundBuildComplete(String soundBuildComplete) {
        this.soundBuildComplete = soundBuildComplete;
    }

    public String getSoundAmbientLoop() {
        return soundAmbientLoop;
    }

    public void setSoundAmbientLoop(String soundAmbientLoop) {
        this.soundAmbientLoop = soundAmbientLoop;
    }

    public String getSoundSelect() {
        return soundSelect;
    }

    public void setSoundSelect(String soundSelect) {
        this.soundSelect = soundSelect;
    }

    public String getSoundMove() {
        return soundMove;
    }

    public void setSoundMove(String soundMove) {
        this.soundMove = soundMove;
    }

    public String getSoundFleetMove() {
        return soundFleetMove;
    }

    public void setSoundFleetMove(String soundFleetMove) {
        this.soundFleetMove = soundFleetMove;
    }

    public String getSoundAttack() {
        return soundAttack;
    }

    public void setSoundAttack(String soundAttack) {
        this.soundAttack = soundAttack;
    }

    public String getSoundGuard() {
        return soundGuard;
    }

    public void setSoundGuard(String soundGuard) {
        this.soundGuard = soundGuard;
    }

    public String getSoundStop() {
        return soundStop;
    }

    public void setSoundStop(String soundStop) {
        this.soundStop = soundStop;
    }

    public String getSoundBarrage() {
        return soundBarrage;
    }

    public void setSoundBarrage(String soundBarrage) {
        this.soundBarrage = soundBarrage;
    }

    public String getSoundMoveIntoAsteroids() {
        return soundMoveIntoAsteroids;
    }

    public void setSoundMoveIntoAsteroids(String soundMoveIntoAsteroids) {
        this.soundMoveIntoAsteroids = soundMoveIntoAsteroids;
    }

    public String getSoundMoveIntoNebula() {
        return soundMoveIntoNebula;
    }

    public void setSoundMoveIntoNebula(String soundMoveIntoNebula) {
        this.soundMoveIntoNebula = soundMoveIntoNebula;
    }

    public String getSoundDamageByAsteroid() {
        return soundDamageByAsteroid;
    }

    public void setSoundDamageByAsteroid(String soundDamageByAsteroid) {
        this.soundDamageByAsteroid = soundDamageByAsteroid;
    }

    public String getSoundBombardSelectedTarget() {
        return soundBombardSelectedTarget;
    }

    public void setSoundBombardSelectedTarget(String soundBombardSelectedTarget) {
        this.soundBombardSelectedTarget = soundBombardSelectedTarget;
    }

    public String getSoundBombardementIncoming() {
        return soundBombardementIncoming;
    }

    public void setSoundBombardementIncoming(String soundBombardementIncoming) {
        this.soundBombardementIncoming = soundBombardementIncoming;
    }

    public String getSoundEngineIdleLoop() {
        return soundEngineIdleLoop;
    }

    public void setSoundEngineIdleLoop(String soundEngineIdleLoop) {
        this.soundEngineIdleLoop = soundEngineIdleLoop;
    }

    public String getSoundEngineMoveLoop() {
        return soundEngineMoveLoop;
    }

    public void setSoundEngineMoveLoop(String soundEngineMoveLoop) {
        this.soundEngineMoveLoop = soundEngineMoveLoop;
    }

    public String getSoundCinematicEngineLoop() {
        return soundCinematicEngineLoop;
    }

    public void setSoundCinematicEngineLoop(String soundCinematicEngineLoop) {
        this.soundCinematicEngineLoop = soundCinematicEngineLoop;
    }

    public String getSoundHealthCritical() {
        return soundHealthCritical;
    }

    public void setSoundHealthCritical(String soundHealthCritical) {
        this.soundHealthCritical = soundHealthCritical;
    }

    public String getSoundDie() {
        return soundDie;
    }

    public void setSoundDie(String soundDie) {
        this.soundDie = soundDie;
    }

    public int getSelectBoxScale() {
        return selectBoxScale;
    }

    public void setSelectBoxScale(int selectBoxScale) {
        this.selectBoxScale = selectBoxScale;
    }

    public int getSelectBoxZAdjust() {
        return selectBoxZAdjust;
    }

    public void setSelectBoxZAdjust(int selectBoxZAdjust) {
        this.selectBoxZAdjust = selectBoxZAdjust;
    }

    public int getRankingInCategory() {
        return rankingInCategory;
    }

    public void setRankingInCategory(int rankingInCategory) {
        this.rankingInCategory = rankingInCategory;
    }

    public double getMaxSpeed() {
        return maxSpeed;
    }

    public void setMaxSpeed(int maxSpeed) {
        this.maxSpeed = maxSpeed;
    }

    public double getMaxRateOfTurn() {
        return maxRateOfTurn;
    }

    public void setMaxRateOfTurn(int maxRateOfTurn) {
        this.maxRateOfTurn = maxRateOfTurn;
    }

    public double getMaxRateOfRoll() {
        return maxRateOfRoll;
    }

    public void setMaxRateOfRoll(int maxRateOfRoll) {
        this.maxRateOfRoll = maxRateOfRoll;
    }

    public double getBankTurnAngle() {
        return bankTurnAngle;
    }

    public void setBankTurnAngle(int bankTurnAngle) {
        this.bankTurnAngle = bankTurnAngle;
    }

    public double getHyperspaceSpeed() {
        return hyperspaceSpeed;
    }

    public void setHyperspaceSpeed(int hyperspaceSpeed) {
        this.hyperspaceSpeed = hyperspaceSpeed;
    }

    public double getLayerZAdjust() {
        return layerZAdjust;
    }

    public void setLayerZAdjust(double layerZAdjust) {
        this.layerZAdjust = layerZAdjust;
    }

    public double getDamage() {
        return damage;
    }

    public void setDamage(int damage) {
        this.damage = damage;
    }

    public double getEnergy() {
        return energy;
    }

    public void setEnergy(int energy) {
        this.energy = energy;
    }

    public double getEnergyRefreshRate() {
        return energyRefreshRate;
    }

    public void setEnergyRefreshRate(int energyRefreshRate) {
        this.energyRefreshRate = energyRefreshRate;
    }

    public int getSquadronCapacity() {
        return squadronCapacity;
    }

    public void setSquadronCapacity(int squadronCapacity) {
        this.squadronCapacity = squadronCapacity;
    }

    public int getTransportCapacity() {
        return transportCapacity;
    }

    public void setTransportCapacity(int transportCapacity) {
        this.transportCapacity = transportCapacity;
    }

    public int getNumberPerSquadron() {
        return numberPerSquadron;
    }

    public void setNumberPerSquadron(int numberPerSquadron) {
        this.numberPerSquadron = numberPerSquadron;
    }

    public double getAiCombatPower() {
        return aiCombatPower;
    }

    public void setAiCombatPower(int aiCombatPower) {
        this.aiCombatPower = aiCombatPower;
    }

    public double getRevealRange() {
        return revealRange;
    }

    public void setRevealRange(double revealRange) {
        this.revealRange = revealRange;
    }

    public double getAttackDistance() {
        return attackDistance;
    }

    public void setAttackDistance(double attackDistance) {
        this.attackDistance = attackDistance;
    }

    public double getGuardChaseRange() {
        return guardChaseRange;
    }

    public void setGuardChaseRange(double guardChaseRange) {
        this.guardChaseRange = guardChaseRange;
    }

    public double getAttackMoveResponseRange() {
        return attackMoveResponseRange;
    }

    public void setAttackMoveResponseRange(double attackMoveResponseRange) {
        this.attackMoveResponseRange = attackMoveResponseRange;
    }

    public boolean isHyperspace() {
        return hyperspace;
    }

    public void setHyperspace(boolean hyperspace) {
        this.hyperspace = hyperspace;
    }

    public boolean isSurfaceBombardementCapable() {
        return surfaceBombardementCapable;
    }

    public void setSurfaceBombardementCapable(boolean surfaceBombardementCapable) {
        this.surfaceBombardementCapable = surfaceBombardementCapable;
    }

    public boolean isBuildTabSpaceUnits() {
        return buildTabSpaceUnits;
    }

    public void setBuildTabSpaceUnits(boolean buildTabSpaceUnits) {
        this.buildTabSpaceUnits = buildTabSpaceUnits;
    }

    public boolean isCollidableByProjectileLiving() {
        return collidableByProjectileLiving;
    }

    public void setCollidableByProjectileLiving(boolean collidableByProjectileLiving) {
        this.collidableByProjectileLiving = collidableByProjectileLiving;
    }

    public boolean isFullStopCommand() {
        return fullStopCommand;
    }

    public void setFullStopCommand(boolean fullStopCommand) {
        this.fullStopCommand = fullStopCommand;
    }

    public boolean isVisibleOnRadar() {
        return isVisibleOnRadar;
    }

    public void setVisibleOnRadar(boolean isVisibleOnRadar) {
        this.isVisibleOnRadar = isVisibleOnRadar;
    }

    public AlamoObjectFile getAloModel() {
        return aloModel;
    }

    public void setAloModel(AlamoObjectFile aloModel) {
        this.aloModel = aloModel;
    }

    public ArrayList<UnitAbilityData> getUnitAbilitiesData() {
        return unitAbilitiesData;
    }

    @Override
    public String toString() {
        return "SpaceUnit [noColorisationColor=" + noColorisationColor + ", hardpoints=" + hardpoints + ", clone="
                + clone + ", unitClass=" + unitClass + ", goodAgainst=" + goodAgainst + ", vulnurableAgainst="
                + vulnurableAgainst + ", spaceModelName=" + spaceModelName + ", movementClass=" + movementClass
                + ", spaceLayer=" + spaceLayer + ", armorType=" + armorType + ", shieldArmorType=" + shieldArmorType
                + ", requiredPlanets=" + requiredPlanets + ", shipClass=" + shipClass + ", spaceBehavior="
                + spaceBehavior + ", deathClone=" + deathClone + ", categoryMask=" + categoryMask + ", radarIconName="
                + radarIconName + ", radarIconSize=" + radarIconSize + ", radarIconScaleLand=" + radarIconScaleLand
                + ", radarIconScaleSpace=" + radarIconScaleSpace + ", targetingPriority=" + targetingPriority
                + ", tacticalProductionQueue=" + tacticalProductionQueue + ", soundBuildStarted=" + soundBuildStarted
                + ", soundBuildCancelled=" + soundBuildCancelled + ", soundBuildComplete=" + soundBuildComplete
                + ", soundAmbientLoop=" + soundAmbientLoop + ", soundSelect=" + soundSelect + ", soundMove=" + soundMove
                + ", soundFleetMove=" + soundFleetMove + ", soundAttack=" + soundAttack + ", soundGuard=" + soundGuard
                + ", soundStop=" + soundStop + ", soundBarrage=" + soundBarrage + ", soundMoveIntoAsteroids="
                + soundMoveIntoAsteroids + ", soundMoveIntoNebula=" + soundMoveIntoNebula + ", soundDamageByAsteroid="
                + soundDamageByAsteroid + ", soundBombardSelectedTarget=" + soundBombardSelectedTarget
                + ", soundBombardementIncoming=" + soundBombardementIncoming + ", soundEngineIdleLoop="
                + soundEngineIdleLoop + ", soundEngineMoveLoop=" + soundEngineMoveLoop + ", soundCinematicEngineLoop="
                + soundCinematicEngineLoop + ", soundHealthCritical=" + soundHealthCritical + ", soundDie=" + soundDie
                + ", selectBoxScale=" + selectBoxScale + ", selectBoxZAdjust=" + selectBoxZAdjust
                + ", rankingInCategory=" + rankingInCategory + ", layerZAdjust=" + layerZAdjust + ", damage=" + damage
                + ", energy=" + energy + ", energyRefreshRate=" + energyRefreshRate + ", squadronCapacity="
                + squadronCapacity + ", transportCapacity=" + transportCapacity + ", numberPerSquadron="
                + numberPerSquadron + ", aiCombatPower=" + aiCombatPower + ", revealRange=" + revealRange
                + ", attackDistance=" + attackDistance + ", guardChaserange=" + guardChaseRange
                + ", attackMoveResponseRange=" + attackMoveResponseRange + ", maxSpeeed=" + maxSpeed
                + ", maxRateOfTurn=" + maxRateOfTurn + ", maxRateOfRoll=" + maxRateOfRoll + ", bankTurnAngle="
                + bankTurnAngle + ", hyperspaceSpeed=" + hyperspaceSpeed + ", hyperspace=" + hyperspace
                + ", surfaceBombardementCapable=" + surfaceBombardementCapable + ", buildTabSpaceUnits="
                + buildTabSpaceUnits + ", collidableByProjectileLiving=" + collidableByProjectileLiving
                + ", fullStopCommand=" + fullStopCommand + ", isVisibleOnRadar=" + isVisibleOnRadar + "]";
    }

}
