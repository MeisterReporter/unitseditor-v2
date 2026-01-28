package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.util.EaWUtils;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;

public abstract class AbilityParser {

    private static final Logger log = Logger.getClientInstance();

    public static UnitAbilityData[] parseUnitAbilitiesData(Node unitAbilitiesData, Unit unit) {
        int abilityCount = Unit.getChildCount(unitAbilitiesData.getChildNodes());
        Integer[] validIndexes = AbilityParser.getValidChildCount(unitAbilitiesData.getChildNodes())
                .toArray(new Integer[abilityCount]);
        UnitAbilityData[] abilities = new UnitAbilityData[abilityCount];
        for (int i = 0; i < abilityCount; i++) {
            abilities[i] = parseUnitAbilityData(unitAbilitiesData, validIndexes[i], unit);
        }
        return abilities;
    }

    public static UnitAbilityData parseUnitAbilityData(Node unitAbilitiesData, int index, Unit unit) {
        NodeList childs = unitAbilitiesData.getChildNodes();
        Node abilityNode = childs.item(index);
        UnitAbilityData ability = new UnitAbilityData();
        for (int i = 0; i < abilityNode.getChildNodes().getLength(); i++) {
            Node tag = abilityNode.getChildNodes().item(i);
            String content = tag.getTextContent().trim();
            switch (tag.getNodeName().toUpperCase()) {
                // Strings
                case Tags.TYPE:
                    ability.setType(content);
                    break;
                case Tags.GUI_ACTIVATED_ABILITY_NAME:
                    ability.setActivatedAbilityName(content);
                    break;
                // Doubles
                case Tags.RECHARGE_SECONDS:
                    ability.setRechargeSeconds(Double.parseDouble(content.replace(",", ".")));
                    break;
                case Tags.EXPIRATION_SECONDS:
                    ability.setExpirationSeconds(Double.parseDouble(content.replace(",", ".")));
                    break;
                // Booleans
                case Tags.DISABLE_MOVEMENT:
                    ability.setDisableMovement(EaWUtils.yesNoToBoolean(content));
                    break;
                case Tags.SUPPORTS_AUTOFIRE:
                    ability.setSupportAutofire(EaWUtils.yesNoToBoolean(content));
                    break;
                // Mod Multiplier
                case Tags.MOD_MULTIPLIER:
                    if (content.split(",").length == 2) {
                        String type = content.split(",")[0];
                        double value = Double.parseDouble(content.split(",")[1]);
                        ability.addModMultiplier(type, value);
                    } else {
                        log.error("PROBLEM: The Ability " + ability.getType()
                                + " has incorrectly formatted Mod Multipliers: " + content);
                        unit.getProblemsAndWarnings().add(new DisplayableProblem("problem", "The Ability "
                                + ability.getType() + " has incorrectly formatted Mod Multipliers: " + content));
                    }
                    break;
            }
        }
        return ability;
    }

    public static Ability[] parseAbilities(Node abilities, Unit unit) {
        int abilityCount = Unit.getChildCount(abilities.getChildNodes());
        Integer[] validIndexes = AbilityParser.getValidChildCount(abilities.getChildNodes())
                .toArray(new Integer[abilityCount]);
        Ability[] result = new Ability[abilityCount];
        for (int i = 0; i < abilityCount; i++) {
            result[i] = parseAbility(abilities, validIndexes[i], unit);
        }
        return result;
    }

    public static Ability parseAbility(Node abilities, int index, Unit unit) {
        NodeList childs = abilities.getChildNodes();
        Node abilityNode = childs.item(index);
        if (abilityNode.hasAttributes()) {
            if (abilityNode.getAttributes().getNamedItem("Name") != null) {
                if (!abilityNode.getAttributes().getNamedItem("Name").getTextContent().isEmpty()) {
                    Ability ability = new Ability();
                    ability.setName(abilityNode.getAttributes().getNamedItem("Name").getTextContent().trim());
                    for (int i = 0; i < abilityNode.getChildNodes().getLength(); i++) {
                        Node tag = abilityNode.getChildNodes().item(i);
                        String content = tag.getTextContent().trim();
                        switch (tag.getNodeName().toUpperCase()) {
                            // Doubles
                            case Tags.DAMAGE_PER_FRAME:
                                ability.setDamagePerFrame(Double.parseDouble(content.replace(",", ".")));
                                break;
                            case Tags.FIRE_FRAME:
                                ability.setFireFrame(Double.parseDouble(content.replace(",", ".")));
                                break;
                        }
                    }
                    return ability;
                } else {
                    log.warning("The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is empty");
                    unit.getProblemsAndWarnings().add(new DisplayableProblem("problem", "The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is empty"));
                }
            } else {
                log.warning("The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is required");
                unit.getProblemsAndWarnings().add(new DisplayableProblem("problem", "The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is required"));
            }
        } else {
            log.warning("The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is required");
            unit.getProblemsAndWarnings().add(new DisplayableProblem("problem", "The Ability " + abilityNode.getNodeName() + " is not correctly formatted: Attribute Name is required"));
        }
        return null;
    }

    public static ArrayList<Integer> getValidChildCount(NodeList list) {
        ArrayList<Integer> valids = new ArrayList<>();
        for (int i = 0; i < list.getLength(); i++) {
            try {
                if (!list.item(i).getNodeName().equalsIgnoreCase("#text")
                        && !list.item(i).getNodeName().equalsIgnoreCase("#comment")) {
                    valids.add(i);
                }
            } catch (Exception e) {
                log.error(e);
                i = list.getLength() + 1;
            }
        }
        return valids;
    }

}
