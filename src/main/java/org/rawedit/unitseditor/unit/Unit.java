package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.interfaces.Problems;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.unit.abilities.Ability;
import org.rawedit.unitseditor.unit.abilities.UnitAbility;
import org.rawedit.unitseditor.util.DOMUtil;
import org.rawedit.unitseditor.util.EaWUtils;
import org.rawedit.unitseditor.util.StringUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Data Model of a Unit of Empire at War. It stores all the XML Tags and keeps track of changes.
 * <p>
 * Parsing is handled by this class.
 * <p>
 * Saving/Updating is Handled by this class. If updating only changed Properties will be replaced.
 *
 * @author Meister Reporter
 * @version 2.0
 */
public class Unit implements TagContainer, Problems {

    private static final Logger log = Logger.getClientInstance();

    private final HashMap<String, Object> properties;
    private final ArrayList<String> changes;
    private final ArrayList<Consumer<Boolean>> changedCallbacks;
    private final ArrayList<DisplayableProblem> problems;

    private boolean typeDirty = false;
    private String importName;
    private String importRoot;

    protected String root;
    protected String name;
    protected String type;
    protected AlamoObjectFile model;

    protected long parseTime = 0;

    public Unit() {
        this.properties = new HashMap<>();
        this.changes = new ArrayList<>();
        this.changedCallbacks = new ArrayList<>();
        this.problems = new ArrayList<>();
    }

    // ------------
    // Exporting --
    // ------------

    public Document toXmlDocument(BiConsumer<Long, Long> callback) {
        // TODO: Export the unit to an XML Document
        return null;
    }

    public void updateFile(File file, BiConsumer<Long, Long> callback) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setIgnoringComments(false);
            factory.setIgnoringElementContentWhitespace(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(file);

            boolean updated = false;
            Element root = doc.getDocumentElement();
            if (!this.root.equalsIgnoreCase(importRoot)) {
                root = DOMUtil.renameElement(doc, root, this.root);
                updated = true;
            }
            NodeList units = root.getChildNodes();

            for (int i = 0; i < units.getLength(); i++) {
                // Find element node
                Node node = units.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE) continue;

                // Find correct unit by Name attribute
                Element unitElement = (Element) node;
                if (!unitElement.hasAttribute("Name")) continue;
                String unitName = unitElement.getAttribute("Name");
                if (!unitName.equals(this.importName)) continue;

                // Did the name change?
                if (!this.importName.equals(name)) {
                    unitElement.setAttribute("Name", name);
                }
                // Did the type change?
                if (!this.type.equalsIgnoreCase(unitElement.getTagName())) {
                    unitElement = DOMUtil.renameElement(doc, unitElement, this.type);
                }

                for (int x = 0; x < changes.size(); x++) {
                    String changedTag = changes.get(x);
                    Object value = properties.get(changedTag);
                    if (value == null) continue;

                    Element tagElement = null;
                    NodeList children = unitElement.getChildNodes();

                    for (int j = 0; j < children.getLength(); j++) {
                        Node child = children.item(j);
                        if (child.getNodeType() == Node.ELEMENT_NODE &&
                                child.getNodeName().equalsIgnoreCase(changedTag)) {
                            tagElement = (Element) child;
                            break;
                        }
                    }

                    String actualTagName = tagElement != null ? tagElement.getNodeName() :
                            StringUtil.formatTagSnakeCase(changedTag);

                    if (tagElement == null) {
                        tagElement = doc.createElement(actualTagName);
                        unitElement.appendChild(tagElement);
                    }

                    while (tagElement.hasChildNodes()) {
                        tagElement.removeChild(tagElement.getFirstChild());
                    }

                    if (requiresObjectParsing(changedTag)) {
                        exportObject(tagElement, value);
                    } else {
                        exportValue(tagElement, value);
                    }
                    // Progress Update Callback
                    if (callback != null) callback.accept(x + 1L, (long) changes.size());
                }

                updated = true;
                break;
            }

            if (updated) {
                TransformerFactory transformerFactory = TransformerFactory.newInstance();
                Transformer transformer = transformerFactory.newTransformer();
                transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
                try (FileOutputStream fos = new FileOutputStream(file);
                     OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
                    // Force write correct XML declaration
                    writer.write("<?xml version=\"1.0\"?>\n");
                    // Write Xml to file
                    transformer.transform(new DOMSource(doc), new StreamResult(writer));
                }
            }

            clearChanges();
            notifyListeners(false);
        } catch (Exception e) {
            log.error("Failed to update file: " + file.getAbsolutePath());
            log.error(e);
        }
    }

    // ----------
    // Parsing --
    // ----------

    public void parse(Element element) {
        long startTime = System.currentTimeMillis();
        root = importRoot = element.getOwnerDocument().getDocumentElement().getTagName();
        type = element.getTagName().toUpperCase();
        if (element.hasAttributes()) {
            if (element.getAttributes().getNamedItem("Name") != null) {
                this.name = element.getAttributes().getNamedItem("Name").getTextContent();
                this.importName = name;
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
                // Check for duplicate tags and add them to a list of errors/warnings
                if (properties.containsKey(tagName)) {
                    DisplayableProblem problem = new DisplayableProblem(
                            DisplayableProblem.Type.INFO,
                            ("Duplicate tag '%s' found in '%s', the value will be overwritten. " +
                                    "Value was '%s' is now '%s'").formatted(tagName, name,
                                    properties.get(tagName).toString(), child.getTextContent()),
                            tagName);
                    addProblem(problem);
                }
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
            if (doneCallback != null) doneCallback.accept(problems.stream()
                    .noneMatch(p -> List.of(DisplayableProblem.Type.PROBLEM,
                            DisplayableProblem.Type.CRITICAL).contains(p.getType())));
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

    protected void exportObject(Element element, Object value) {
        switch (element.getTagName().toUpperCase()) {
            case Tags.ABILITIES -> {
                @SuppressWarnings("unchecked")
                List<Ability> abilities = (List<Ability>) value;
                for (Ability ability : abilities) {
                    element.appendChild(ability.toXml(element.getOwnerDocument()));
                }
            }
            case Tags.UNIT_ABILITIES_DATA -> {
                @SuppressWarnings("unchecked")
                List<UnitAbility> unitAbilities = (List<UnitAbility>) value;
                for (UnitAbility ability : unitAbilities) {
                    element.appendChild(ability.toXml(element.getOwnerDocument()));
                }
            }
        }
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
                case Tags.ALTERNATE_NAME_TEXT:
                    ability.setNameText(content);
                    break;
                case Tags.ALTERNATE_DESCRIPTION_TEXT:
                    ability.setDescriptionText(content);
                    break;
                case Tags.ALTERNATE_ICON_NAME:
                    ability.setIconName(content);
                    break;
                case Tags.SFXEVENT_GUI_UNIT_ABILITY_ACTIVATED:
                    ability.setSfxEventActivated(content);
                    break;
                case Tags.SFXEVENT_SPECIAL_ABILITY_LOOP:
                    ability.setSfxEventLoop(content);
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
                        DisplayableProblem problem = new DisplayableProblem(DisplayableProblem.Type.PROBLEM,
                                "The Ability \"%s\" has incorrectly formatted Mod Multipliers: %s"
                                        .formatted(ability.getType(), content));
                        addProblem(problem);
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
    }

    @Override
    public String toString() {
        return "Unit{name='%s', type='%s', propertyCount=%d}"
                .formatted(this.name, this.type, this.properties.size());
    }

    private void checkTagChanged(String tagName, Object value) {
        // Remove tag from changes first to avoid duplicates
        this.changes.remove(tagName);
        // Check if the tag exists in properties and if the value is different
        if (this.properties.containsKey(tagName) && !equalObjects(this.properties.get(tagName), value)) {
            this.changes.add(tagName);
            notifyListeners(true);
        }
    }

    private void notifyListeners(boolean b) {
        for (Consumer<Boolean> callback : changedCallbacks) {
            callback.accept(b);
        }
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
        if (properties.get(tagName.toUpperCase()) == null) return null;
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

    public boolean hasVariantOfExistingType() {
        return properties.containsKey(Tags.VARIANT_OF_EXISTING_TYPE);
    }

    public String getVariantOfExistingType() {
        return getTag(Tags.VARIANT_OF_EXISTING_TYPE, String.class);
    }

    public boolean isSpace() {
        if (hasTag(Tags.SHIP_CLASS)) return true;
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

    public List<String> getChanges() {
        ArrayList<String> result = new ArrayList<>(changes);
        // Special cases for type and name changes, as they are not stored in the changes list but tracked separately
        if (typeDirty) result.add(">Unit Type<");
        if (!name.equals(importName)) result.add(">Unit Name<");
        if (!root.equals(importRoot)) result.add(">Root<");
        return result;
    }

    public boolean hasChanges() {
        return !changes.isEmpty() || typeDirty || !name.equals(importName) || !root.equals(importRoot);
    }

    @Override
    public ArrayList<DisplayableProblem> getProblems() {
        return this.problems;
    }

    public AlamoObjectFile getModel() {
        return model;
    }

    public String getRoot() {
        return root;
    }

    // ---------
    // Setter --
    // ---------

    public void setName(String name) {
        if (!this.name.equalsIgnoreCase(name)) {
            this.name = name;
            notifyListeners(true);
        }
    }

    public void setType(String type) {
        if (!this.type.equalsIgnoreCase(type)) {
            this.type = type;
            this.typeDirty = true;
            notifyListeners(true);
        }
    }

    public void setTag(String tagName, Object value) {
        if (value == null) {
            log.warning("Null values wont be stored! Tag: " + tagName);
            return;
        }
        Object before = this.properties.get(tagName.toUpperCase());
        this.properties.put(tagName.toUpperCase(), value);
        // Check if the current value is different from the previous value.
        checkTagChanged(tagName.toUpperCase(), before);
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

    public void clearChanges() {
        this.changedCallbacks.clear();
        this.changes.clear();
        this.typeDirty = false;
        this.importName = this.name;
        this.importRoot = this.root;
    }

    public void addChangedCallback(Consumer<Boolean> callback) {
        this.changedCallbacks.add(callback);
    }

    public void dispose() {
        this.changedCallbacks.clear();
    }

    @Override
    public void addProblem(DisplayableProblem problem) {
        this.problems.add(problem);
    }

    public void setModel(AlamoObjectFile model) {
        this.model = model;
    }

    public void setRoot(String root) {
        if (!this.root.equalsIgnoreCase(root)) {
            this.root = root;
            notifyListeners(true);
        }
    }
}
