package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.Arrays;
import java.util.HashMap;

/**
 * TODO: Create a full Ability class with all properties
 */
public class Ability implements TagContainer {

    public static final int EMPTY = Globals.EMPTY;

    private static final Logger log = Logger.getClientInstance();

    private final HashMap<String, Object> properties;

    private String type = "";
    private String name = "";

    public Ability() {
        properties = new HashMap<>();
    }

    public Element toXml(Document owner) {
        Element ability = owner.createElement(type);
        ability.setAttribute("Name", name);
        for (String tag : properties.keySet()) {
            Element tagElement = owner.createElement(tag);
            Object value = properties.get(tag);
            exportValue(tagElement, value);
        }
        return ability;
    }

    // ----------
    // Parsing --
    // ----------

    public void parse(Element abilityNode) {
        type = abilityNode.getTagName().toUpperCase();
        if (abilityNode.hasAttributes()) {
            if (abilityNode.getAttributes().getNamedItem("Name") != null) {
                this.name = abilityNode.getAttributes().getNamedItem("Name").getTextContent();
            } else {
                throw new RuntimeException("Ability node is missing 'Name' attribute.");
            }
        } else {
            throw new RuntimeException("Ability node is missing required attributes: 'Name'");
        }

        NodeList children = abilityNode.getChildNodes();
        int length = children.getLength();

        for (int i = 0; i < length; i++) {
            Node node = children.item(i);

            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element child = (Element) node;
                String tagName = child.getTagName().toUpperCase();
                String textContent = child.getTextContent();
                if (!textContent.isEmpty()) {
                    Object value = parseValue(textContent);
                    properties.put(tagName, value);
                }
            }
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
        if (type.isAssignableFrom(properties.get(tagName.toUpperCase()).getClass()))
            return type.cast(properties.get(tagName.toUpperCase()));
        return null;
    }

    public boolean hasTag(String tagName) {
        return properties.containsKey(tagName.toUpperCase());
    }

    // ---------
    // Setter --
    // ---------

    public void setType(String type) {
        this.type = type;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setTag(String tagName, Object value) {
        this.properties.put(tagName.toUpperCase(), value);
    }
}
