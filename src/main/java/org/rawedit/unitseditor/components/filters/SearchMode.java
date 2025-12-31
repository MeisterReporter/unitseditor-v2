package org.rawedit.unitseditor.components.filters;

public enum SearchMode {
    CONTAINS("Contains"),
    REGEX("Regex"),
    PATH("Full Path");

    private final String displayName;

    SearchMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}