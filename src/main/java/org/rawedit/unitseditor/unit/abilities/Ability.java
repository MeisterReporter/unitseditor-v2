package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.unit.TagContainer;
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

    private static final char COMMA_CHAR = ',';
    private static final char PIPE_CHAR = '|';
    private static final String COMMA_DELIMITER = ",";
    private static final String PIPE_DELIMITER = "\\|";

    private final HashMap<String, Object> properties;

    private String type = "";
    private String name = "";

    public Ability() {
        properties = new HashMap<>();
    }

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

    private Object parseValue(String value) {
        // Check for list delimiters using indexOf (faster than contains)
        if (value.indexOf(COMMA_CHAR) != -1) {
            return Arrays.asList(value.split(COMMA_DELIMITER, -1));
        }
        if (value.indexOf(PIPE_CHAR) != -1) {
            return Arrays.asList(value.split(PIPE_DELIMITER, -1));
        }

        // Try parsing as number
        try {
            if (value.indexOf('.') != -1) {
                return Double.parseDouble(value);
            }
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return value;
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
