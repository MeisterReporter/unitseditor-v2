package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

/**
 * Defines the type of property group distribution.
 */
public enum PropertyGroupType {

    /**
     * Exact value at a specific point.
     */
    EXACT(0),

    /**
     * Values within an axis-aligned bounding box.
     */
    BOX(1),

    /**
     * Values within a cube centered at origin with given side length
     */
    CUBE(2),

    /**
     * Values within or on the edge of a sphere.
     */
    SPHERE(3),

    /**
     * Values within or on the edge of a cylinder.
     */
    CYLINDER(4);

    private final int id;

    PropertyGroupType(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static PropertyGroupType fromId(int id) {
        for (PropertyGroupType type : values()) {
            if (type.id == id) return type;
        }
        throw new IllegalArgumentException("Unknown PropertyGroupType id: " + id);
    }
}
