package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

/**
 * Property group that always returns a fixed value.
 */
public class ExactPropertyGroup implements PropertyGroup {

    private Vector3f value;

    public ExactPropertyGroup() {
        this.value = new Vector3f();
    }

    public ExactPropertyGroup(Vector3f value) {
        this.value = value;
    }

    public Vector3f getValue() {
        return value;
    }

    public void setValue(Vector3f value) {
        this.value = value;
    }

    @Override
    public PropertyGroupType getType() {
        return PropertyGroupType.EXACT;
    }

    @Override
    public Vector3f generateValue() {
        return new Vector3f(value.x(), value.y(), value.z());
    }

    @Override
    public String toString() {
        return String.format("Exact%s", value);
    }
}
