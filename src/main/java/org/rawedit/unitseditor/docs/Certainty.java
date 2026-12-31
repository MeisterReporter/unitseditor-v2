package org.rawedit.unitseditor.docs;

/**
 * How well a statement of the documentation is founded.
 */
public enum Certainty {
    OBSERVED("observed in the original game"),
    IMPLEMENTED("checked by the implementation in EAW Advanced"),
    INFERRED("inferred from the game's data and names"),
    UNKNOWN("unknown");

    private final String label;

    Certainty(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
