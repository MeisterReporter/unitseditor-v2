package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

/**
 * Defines the interpolation method used for track evaluation.
 */
public enum InterpolationType {

    /**
     * Linear interpolation: y = lerp(x1, x2, t)
     */
    LINEAR(0),

    /**
     * Smooth hermite interpolation
     */
    SMOOTH(1),

    /**
     * Step function: holds value until threshold
     */
    STEP(2);

    private final int id;

    InterpolationType(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static InterpolationType fromId(int id) {
        for (InterpolationType type : values()) {
            if (type.id == id) return type;
        }
        throw new IllegalArgumentException("Unknown InterpolationType id: " + id);
    }
}
