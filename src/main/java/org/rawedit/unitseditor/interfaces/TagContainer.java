package org.rawedit.unitseditor.interfaces;

import org.rawedit.unitseditor.util.EaWUtils;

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
        // TODO: Create a separate list type, to ensure that the list delimiter is preserved
        if (value.indexOf(COMMA_CHAR) != -1) {
            return Arrays.stream(value.split(COMMA_DELIMITER, -1)).map(String::trim).toList();
        }
        if (value.indexOf(PIPE_CHAR) != -1) {
            return Arrays.stream(value.split(PIPE_DELIMITER, -1)).map(String::trim).toList();
        }

        // Boolean Values
        if (value.trim().equalsIgnoreCase(YES) || value.trim().equalsIgnoreCase(NO)) {
            return EaWUtils.yesNoToBoolean(value.trim());
        }
        if (value.trim().equalsIgnoreCase(TRUE) || value.trim().equalsIgnoreCase(FALSE)) {
            return EaWUtils.trueFalseToBoolean(value.trim());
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

    default void throwExplicitNumberClasses(Class<?> clazz) {
        if (clazz.equals(Integer.class) || clazz.equals(Long.class) || clazz.equals(Float.class)
                || clazz.equals(Double.class)) {
            throw new IllegalArgumentException(
                    "Tried to read Numeric tag as %s, this is not the way! Use Number.class instead.".formatted(
                            clazz.getSimpleName()));
        }
    }
}
