package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

/**
 * Contains the three property groups for initial speed, lifetime, and position. Chunk ID: 0x00000029
 * <p>
 * Note: The lifetime group is redundant and computed from EmitterProperties.
 */
public class PropertyGroupSet {

    private PropertyGroup initialSpeed;
    private PropertyGroup position;

    public PropertyGroupSet() {
    }

    public PropertyGroup getInitialSpeed() {
        return initialSpeed;
    }

    public void setInitialSpeed(PropertyGroup initialSpeed) {
        this.initialSpeed = initialSpeed;
    }

    public PropertyGroup getPosition() {
        return position;
    }

    public void setPosition(PropertyGroup position) {
        this.position = position;
    }

    /**
     * Computes the lifetime property group from emitter properties. The lifetime group is always of type BOX with: minX
     * = maxX = 0 minY = lifetime * (1 - randomizedLifetime) maxY = lifetime minZ = maxZ = 0
     */
    public PropertyGroup computeLifetimeGroup(float lifetime, float randomizedLifetime) {
        float minY = lifetime * (1.0f - randomizedLifetime);
        return new BoxPropertyGroup(
                new Vector3f(0, minY, 0),
                new Vector3f(0, lifetime, 0)
        );
    }
}
