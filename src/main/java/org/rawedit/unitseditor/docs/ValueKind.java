package org.rawedit.unitseditor.docs;

import java.util.Locale;

/**
 * Kind of the value of an XML tag, as far as it matters for completion and validation.
 */
public enum ValueKind {
    BOOL, INT, FLOAT, INTS, FLOATS, VECTOR2, VECTOR3, COLOR,
    TEXT, KEYWORD, NAMES, MASK,
    OBJECT, OBJECTS, SFX, SPEECH, MUSIC, FACTION, TEXTID, TEXTURE,
    /**
     * An element that holds other elements.
     */
    BLOCK;

    static ValueKind parse(String name) {
        return name == null ? TEXT : valueOf(name.toUpperCase(Locale.ROOT));
    }

    public boolean isNumeric() {
        return switch (this) {
            case INT, FLOAT, INTS, FLOATS, VECTOR2, VECTOR3, COLOR -> true;
            default -> false;
        };
    }
}
