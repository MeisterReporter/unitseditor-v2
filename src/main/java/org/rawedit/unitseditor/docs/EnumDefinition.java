package org.rawedit.unitseditor.docs;

import java.util.List;

/**
 * A set of names that are allowed as the value of tags.
 *
 * @param id        id, for example {@code HardPointType}
 * @param title     readable title
 * @param closed    true when the game knows exactly these names, false when a mod can add its own in its data
 * @param separator {@code none} for a single name, {@code pipe} or {@code list} for several
 * @param values    the names
 */
public record EnumDefinition(String id, String title, boolean closed, String separator, List<Value> values) {

    /**
     * @param text      description, may be empty
     * @param parameter for ability types: what the second argument of Activate_Ability is, or null
     * @param engine    {@link DocEntry#ENGINE_EAW_ADVANCED} when the original game does not know the name, else null
     * @param ignored   whether the name occurs in the data although the game ignores it
     */
    public record Value(String name, String text, String modes, String parameter, Certainty certainty, String engine,
                        boolean ignored) {
        public boolean isEawAdvancedOnly() {
            return DocEntry.ENGINE_EAW_ADVANCED.equals(engine);
        }
    }

    public boolean isMultiple() {
        return !"none".equals(separator);
    }

    /**
     * Finds a value, ignoring case.
     */
    public Value find(String name) {
        for (Value value : values) {
            if (value.name().equalsIgnoreCase(name)) return value;
        }
        return null;
    }
}
