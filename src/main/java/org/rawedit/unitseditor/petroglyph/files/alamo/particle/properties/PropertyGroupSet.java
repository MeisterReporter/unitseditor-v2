package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

/**
 * Contains the three property groups for initial speed, lifetime, and position. Chunk ID: 0x00000029
 * <p>
 * The engine takes the lifetime of a particle from the lifetime group. The editor's lifetime values in
 * {@link EmitterProperties} say the same and have to stay in step with it, see
 * {@link #setLifetimeRange(float, float)}.
 */
public class PropertyGroupSet {

    private PropertyGroup initialSpeed;
    private PropertyGroup lifetime;
    private PropertyGroup position;

    public PropertyGroupSet() {
        this.initialSpeed = new ExactPropertyGroup();
        this.lifetime = computeLifetimeGroup(1.0f, 0.0f);
        this.position = new ExactPropertyGroup();
    }

    public PropertyGroup getInitialSpeed() {
        return initialSpeed;
    }

    public void setInitialSpeed(PropertyGroup initialSpeed) {
        this.initialSpeed = initialSpeed;
    }

    public PropertyGroup getLifetime() {
        return lifetime;
    }

    public void setLifetime(PropertyGroup lifetime) {
        this.lifetime = lifetime;
    }

    public PropertyGroup getPosition() {
        return position;
    }

    public void setPosition(PropertyGroup position) {
        this.position = position;
    }

    /**
     * Adjusts the lifetime group to the lifetime of the emitter properties. The original files hold the range on the X
     * axis, files of common modding tools on the Y axis. The axis the group already uses is kept.
     */
    public void setLifetimeRange(float lifetime, float randomizedLifetime) {
        float min = lifetime * (1.0f - randomizedLifetime);
        if (this.lifetime instanceof BoxPropertyGroup box && box.getMax().y() != 0 && box.getMax().x() == 0) {
            this.lifetime = new BoxPropertyGroup(new Vector3f(0, min, 0), new Vector3f(0, lifetime, 0));
        } else {
            this.lifetime = computeLifetimeGroup(lifetime, randomizedLifetime);
        }
    }

    /**
     * Computes the lifetime property group from emitter properties. The group is a box over X from
     * {@code lifetime * (1 - randomizedLifetime)} to {@code lifetime}.
     */
    public PropertyGroup computeLifetimeGroup(float lifetime, float randomizedLifetime) {
        float min = lifetime * (1.0f - randomizedLifetime);
        return new BoxPropertyGroup(
                new Vector3f(min, 0, 0),
                new Vector3f(lifetime, 0, 0)
        );
    }
}
