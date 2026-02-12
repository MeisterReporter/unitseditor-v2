package org.rawedit.unitseditor.interfaces;

import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.data.SeparatedList;
import org.rawedit.unitseditor.util.ArrayUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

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
            // Break medium-sized lists into lines
            boolean linebreak = list.size() > 5 && list.size() < 200;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                Object obj = list.get(i);
                // Formatting for first element
                if (linebreak && i == 0) builder.append("\n").append("\t\t\t");
                builder.append(obj.toString());
                // Add delimiter for every element except the last
                if (i < list.size() - 1) {
                    builder.append(list.getDelimiter());
                    // Formatting for any element in the list.
                    // Any lists sits three indent levels deep, so three tabs are used for formatting.
                    if (linebreak) {
                        builder.append("\n").append("\t\t\t");
                    }
                } else if (linebreak) {
                    // Last element has only 2 tabs after it, because then the closing tag comes
                    builder.append("\n").append("\t\t");
                }
            }
            element.appendChild(doc.createTextNode(builder.toString()));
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

    default void exportDocument(File file, Document doc) throws Exception {
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        try (FileOutputStream fos = new FileOutputStream(file);
             OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
            // Write to string
            StringWriter string = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(string));
            writer.write("<?xml version=\"1.0\"?>\n");
            writer.write(string.toString());
            writer.flush();
        }
    }

    default void throwExplicitNumberClasses(Class<?> clazz) {
        if (clazz.equals(Integer.class) || clazz.equals(Long.class) || clazz.equals(Float.class)
                || clazz.equals(Double.class)) {
            throw new IllegalArgumentException(
                    "Tried to read Numeric tag as %s, this is not the way! Use Number.class instead.".formatted(
                            clazz.getSimpleName()));
        }
    }

    default boolean equalObjects(Object v1, Object v2) {
        // Early returns
        if (v1 == null || v2 == null) {
            return false;
        }
        boolean areNumbers = Number.class.isAssignableFrom(v1.getClass()) && Number.class.isAssignableFrom(
                v2.getClass());
        if (!v1.getClass().equals(v2.getClass()) && !areNumbers) {
            return false;
        }
        // Compare based on type
        // List types
        if (v1 instanceof SeparatedList<?> l1 && v2 instanceof SeparatedList<?> l2) {
            return l1.equals(l2);
        }
        // Boolean Values
        if (v1 instanceof EaWBoolean b1 && v2 instanceof EaWBoolean b2) {
            return b1.equals(b2);
        }
        // Numeric Values
        if (areNumbers) {
            return ((Number) v1).doubleValue() == ((Number) v2).doubleValue();
        }

        // String values
        return v1.toString().equals(v2.toString());
    }
}
