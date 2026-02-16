package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Property group that generates values within or on the surface of a sphere.
 */
public class SpherePropertyGroup implements PropertyGroup {

    private float radius;
    private boolean onEdgeOnly;

    public SpherePropertyGroup() {
        this.radius = 1.0f;
        this.onEdgeOnly = false;
    }

    public SpherePropertyGroup(float radius, boolean onEdgeOnly) {
        this.radius = radius;
        this.onEdgeOnly = onEdgeOnly;
    }

    public float getRadius() {
        return radius;
    }

    public void setRadius(float radius) {
        this.radius = radius;
    }

    public boolean isOnEdgeOnly() {
        return onEdgeOnly;
    }

    public void setOnEdgeOnly(boolean onEdgeOnly) {
        this.onEdgeOnly = onEdgeOnly;
    }

    @Override
    public PropertyGroupType getType() {
        return PropertyGroupType.SPHERE;
    }

    @Override
    public Vector3f generateValue() {
        if (radius <= 0) {
            return new Vector3f(0, 0, 0);
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        float theta = rnd.nextFloat((float) -Math.PI, (float) Math.PI);
        float phi = rnd.nextFloat((float) -Math.PI / 2, (float) Math.PI / 2);
        float r = onEdgeOnly ? radius : rnd.nextFloat(0, radius);

        float cosPhi = (float) Math.cos(phi);
        return new Vector3f(
                r * cosPhi * (float) Math.cos(theta),
                r * cosPhi * (float) Math.sin(theta),
                r * (float) Math.sin(phi)
        );
    }

    @Override
    public String toString() {
        return String.format("Sphere[r=%.2f, edge=%b]", radius, onEdgeOnly);
    }
}
