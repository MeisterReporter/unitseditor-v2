package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.rawedit.unitseditor.unit.abilities.Ability;
import org.rawedit.unitseditor.unit.abilities.UnitAbility;
import org.rawedit.unitseditor.util.EaWUtils;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

/**
 * Required features: - Parsing any tag from XML File into a HashMap where the key is the TAG name and the content is
 * the VALUE - Special Tags which itself contain objects should be handled in special cases, e.g.: The unit root tag,
 * abilities etc. - Keep track of changed properties - Only update the changed properties (That should probably be done
 * in the editor itself) - Improve speed and error detection - Use a Unit index (hash map) to quickly find the fiel
 * where a unit is located to find variant of existing types. => This should make the file more readable and speed up
 * the process, it may consume more memory though
 */
public class Unit implements TagContainer {

    private static final Logger log = Logger.getClientInstance();

    private static final char COMMA_CHAR = ',';
    private static final char PIPE_CHAR = '|';
    private static final String COMMA_DELIMITER = ",";
    private static final String PIPE_DELIMITER = "\\|";

    private final HashMap<String, Object> properties;

    protected String name;
    protected String type;

    protected long parseTime = 0;
    protected boolean isTrueFormat = false;

    public Unit() {
        this.properties = new HashMap<>();
    }

    public void parse(Element element) {
        long startTime = System.currentTimeMillis();
        type = element.getTagName().toUpperCase();
        if (element.hasAttributes()) {
            if (element.getAttributes().getNamedItem("Name") != null) {
                this.name = element.getAttributes().getNamedItem("Name").getTextContent();
            } else {
                throw new RuntimeException("Unit node is missing 'Name' attribute.");
            }
        } else {
            throw new RuntimeException("Unit node is missing required attributes: 'Name'");
        }

        NodeList children = element.getChildNodes();
        int length = children.getLength();

        for (int i = 0; i < length; i++) {
            Node node = children.item(i);

            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element child = (Element) node;
                String tagName = child.getTagName().toUpperCase();
                // TODO: Check for duplicate tags and add them to a list of errors/warnings
                if (requiresObjectParsing(tagName)) {
                    Object result = parseToObject(tagName, child);
                    if (result != null) properties.put(tagName, result);
                } else {
                    String textContent = child.getTextContent();
                    if (!textContent.isEmpty()) {
                        Object value = parseValue(textContent);
                        properties.put(tagName, value);
                    }
                }
            }
        }
        if (hasVariantOfExistingType()) {
            String baseUnitType = getVariantOfExistingType();
            inherit(UnitParser.findUnitByName(baseUnitType));
        }
        this.parseTime = System.currentTimeMillis() - startTime;
    }

    public final void validate(Consumer<Boolean> doneCallback) {
        new Thread(() -> {
            validateInt();
            if (doneCallback != null) doneCallback.accept(isTrueFormat);
        }).start();
    }

    public final void inherit(Unit parentUnit) {
        if (parentUnit == null) {
            log.info("Could not find variant of existing type: %s".formatted(getVariantOfExistingType()));
            return;
        }
        for (String key : parentUnit.properties.keySet()) {
            if (!this.properties.containsKey(key)) {
                this.properties.put(key, parentUnit.properties.get(key));
            }
        }
    }

    protected boolean requiresObjectParsing(String tagName) {
        return Arrays.asList(
                Tags.ABILITIES, Tags.UNIT_ABILITIES_DATA
        ).contains(tagName.toUpperCase());
    }

    protected Object parseToObject(String tagName, Element root) {
        return switch (tagName.toUpperCase()) {
            case Tags.ABILITIES -> parseAbilities(root);
            case Tags.UNIT_ABILITIES_DATA -> parseUnitAbilities(root);
            default -> null;
        };
    }

    // ------------------
    // Ability Parsing --
    // ------------------

    protected List<UnitAbility> parseUnitAbilities(Element root) {
        ArrayList<UnitAbility> result = new ArrayList<>(root.getChildNodes().getLength());
        for (int i = 0; i < root.getChildNodes().getLength(); i++) {
            Node abilityNode = root.getChildNodes().item(i);
            if (abilityNode.getNodeType() == Node.ELEMENT_NODE) {
                result.add(parseUnitAbility(abilityNode));
            }
        }
        return result;
    }

    protected UnitAbility parseUnitAbility(Node abilityNode) {
        UnitAbility ability = new UnitAbility();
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
                        // TODO: Add to problems list
                    }
                    break;
            }
        }
        return ability;
    }

    protected List<Ability> parseAbilities(Element root) {
        ArrayList<Ability> result = new ArrayList<>(root.getChildNodes().getLength());
        for (int i = 0; i < root.getChildNodes().getLength(); i++) {
            Node abilityNode = root.getChildNodes().item(i);
            if (abilityNode.getNodeType() == Node.ELEMENT_NODE) {
                result.add(parseAbility(abilityNode));
            }
        }
        return result;
    }

    protected Ability parseAbility(Node abilityNode) {
        if (abilityNode.getNodeType() != Node.ELEMENT_NODE) {
            throw new IllegalArgumentException("Node '%s' is not an Element".formatted(abilityNode));
        }
        Ability ability = new Ability();
        ability.parse((Element) abilityNode);
        return ability;
    }

    // -------------
    // Validation --
    // -------------

    protected void validateInt() {
        // TODO: Implement Validation for BasicUnits
        isTrueFormat = true;
    }

    @Override
    public String toString() {
        return "Unit{name='%s', type='%s', propertyCount=%d}"
                .formatted(this.name, this.type, this.properties.size());
    }

    // ---------
    // Getter --
    // ---------

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public Object getTag(String tagName) {
        return getTag(tagName, Object.class);
    }

    public <T> T getTag(String tagName, Class<T> type) {
        throwExplicitNumberClasses(type);
        if (type.isAssignableFrom(properties.get(tagName.toUpperCase()).getClass()))
            return type.cast(properties.get(tagName.toUpperCase()));
        return null;
    }

    public boolean hasTag(String tagName) {
        return properties.containsKey(tagName.toUpperCase());
    }

    public long getParseTime() {
        return parseTime;
    }

    public boolean isTrueFormat() {
        return isTrueFormat;
    }

    public boolean hasVariantOfExistingType() {
        return properties.containsKey(Tags.VARIANT_OF_EXISTING_TYPE);
    }

    public String getVariantOfExistingType() {
        return getTag(Tags.VARIANT_OF_EXISTING_TYPE, String.class);
    }

    public boolean isSpace() {
        String movementClass = getTag(Tags.MOVEMENTCLASS, String.class);
        return movementClass != null && movementClass.equalsIgnoreCase("Space");
    }

    public String getUnitCategory() {
        if (isSpace()) {
            return getTag(Tags.SHIP_CLASS, String.class);
        } else {
            @SuppressWarnings("unchecked")
            List<String> categories = (List<String>) getTag(Tags.CATEGORYMASK, List.class);
            return categories.getFirst();
        }
    }

    public String getModelPath() {
        if (isSpace()) {
            return getTag(Tags.SPACE_MODEL_NAME, String.class);
        } else {
            return getTag(Tags.GROUND_MODEL_NAME, String.class);
        }
    }

    public List<UnitAbility> getUnitAbilities() {
        List<?> list = getTag(Tags.UNIT_ABILITIES_DATA, List.class);
        if (list != null) {
            ArrayList<UnitAbility> abilities = new ArrayList<>(list.size());
            for (Object obj : list) {
                abilities.add((UnitAbility) obj);
            }
            return abilities;
        }
        return new ArrayList<>();
    }

    // ---------
    // Setter --
    // ---------

    public void setName(String name) {
        this.name = name;
    }

    public void setType(String type) {
        this.type = type;
    }

    public void setTag(String tagName, Object value) {
        if (value == null) {
            log.warning("Null values wont be stored! Tag: " + tagName);
            return;
        }
        this.properties.put(tagName.toUpperCase(), value);
    }

    public void setUnitCategory(String category) {
        if (isSpace()) {
            setTag(Tags.SHIP_CLASS, category);
        } else {
            setTag(Tags.CATEGORYMASK, List.of(category));
        }
    }

    public void setModelPath(String model) {
        if (isSpace()) {
            setTag(Tags.SPACE_MODEL_NAME, model);
        } else {
            setTag(Tags.GROUND_MODEL_NAME, model);
        }
    }
}
