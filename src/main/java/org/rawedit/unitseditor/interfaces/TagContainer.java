package org.rawedit.unitseditor.interfaces;

import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.data.SeparatedList;
import org.rawedit.unitseditor.util.ArrayUtil;
import org.rawedit.unitseditor.util.EaWUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.util.Arrays;
import java.util.Collections;

public interface TagContainer {

    char COMMA_CHAR = ',';
    char PIPE_CHAR = '|';
    String COMMA_DELIMITER = ",";
    String PIPE_DELIMITER = "\\|";
    String YES = "yes";
    String NO = "no";
    String TRUE = "true";
    String FALSE = "false";

    Object getTag(String tagName);

    <T> T getTag(String tagName, Class<T> type);

    boolean hasTag(String tagName);

    void setTag(String tagName, Object value);

    default Object parseValue(String value) {
        // Check for list delimiters using indexOf (faster than contains)
        if (value.indexOf(COMMA_CHAR) != -1) {
            return ArrayUtil.toSeparatedList(
                    Arrays.stream(value.split(COMMA_DELIMITER, -1)).map(String::trim), COMMA_DELIMITER
            );
        }
        if (value.indexOf(PIPE_CHAR) != -1) {
            return ArrayUtil.toSeparatedList(
                    Arrays.stream(value.split(PIPE_DELIMITER, -1)).map(String::trim), COMMA_DELIMITER
            );
        }

        // Boolean Values
        if (value.trim().equalsIgnoreCase(YES) || value.trim().equalsIgnoreCase(NO)
                || value.trim().equalsIgnoreCase(TRUE) || value.trim().equalsIgnoreCase(FALSE)) {
            return EaWBoolean.of(value.trim());
        }

        // Try parsing as number
        try {
            if (value.indexOf('.') != -1) {
                return Double.parseDouble(value);
            }
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return value.trim();
        }
    }

    default void exportValue(Element element, Object value) {
        Document doc = element.getOwnerDocument();
        // Export list types
        if (value instanceof SeparatedList<?> list) {
            boolean linebreak = list.size() > 5;
            element.appendChild(doc.createTextNode(String.join(
                    list.getDelimiter() + (linebreak ? "\n" : ""),
                    list.stream().map(Object::toString).toList())
            ));
            return;
        }

        // Boolean Values
        if (value instanceof EaWBoolean b) {
            element.appendChild(doc.createTextNode(b.toString()));
            return;
        }

        // Numeric Values
        if (value instanceof Number n) {
            int i = n.intValue();
            double d = n.doubleValue();
            if ((double) i != d) {
                element.appendChild(doc.createTextNode(Double.toString(d)));
            } else {
                element.appendChild(doc.createTextNode(Integer.toString(i)));
            }
            return;
        }

        // String values
        element.appendChild(doc.createTextNode(value.toString()));
    }

    default void throwExplicitNumberClasses(Class<?> clazz) {
        if (clazz.equals(Integer.class) || clazz.equals(Long.class) || clazz.equals(Float.class)
                || clazz.equals(Double.class)) {
            throw new IllegalArgumentException(
                    "Tried to read Numeric tag as %s, this is not the way! Use Number.class instead.".formatted(
                            clazz.getSimpleName()));
        }
    }
}
