package org.rawedit.unitseditor.docs;

/**
 * What a {@link DocEntry} describes.
 */
public enum DocKind {
    TAG("XML tag"),
    ENUM_VALUE("XML value"),
    FUNCTION("Lua function"),
    METHOD("Lua method"),
    LIBRARY("Lua library function"),
    EVENT("Lua event"),
    OBJECT("Lua global object"),
    VARIABLE("Lua global variable"),
    FILE("Data file"),
    COMPONENT("Interface component");

    private final String label;

    DocKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isLua() {
        return switch (this) {
            case FUNCTION, METHOD, LIBRARY, EVENT, OBJECT, VARIABLE -> true;
            default -> false;
        };
    }
}
