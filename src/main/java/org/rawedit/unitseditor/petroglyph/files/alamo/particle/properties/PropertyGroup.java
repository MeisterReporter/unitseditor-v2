package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

/**
 * Defines a range of possible values for a particle property (speed or position). Type is determined by the
 * implementing class.
 */
public interface PropertyGroup {

    PropertyGroupType getType();

    /**
     * Generates a random value within the defined range. Implementation depends on the property group type.
     */
    Vector3f generateValue();
}
