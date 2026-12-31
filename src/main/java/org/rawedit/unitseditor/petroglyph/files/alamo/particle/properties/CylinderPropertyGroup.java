package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Property group that generates values within or on the curved surface of a cylinder.
 */
public class CylinderPropertyGroup implements PropertyGroup {

    private float radius;
    private float height;
    private boolean onEdgeOnly;

    public CylinderPropertyGroup() {
        this.radius = 1.0f;
        this.height = 1.0f;
        this.onEdgeOnly = false;
    }

    public CylinderPropertyGroup(float radius, float height, boolean onEdgeOnly) {
        this.radius = radius;
        this.height = height;
        this.onEdgeOnly = onEdgeOnly;
    }

    public float getRadius() {
        return radius;
    }

    public void setRadius(float radius) {
        this.radius = radius;
    }

    public float getHeight() {
        return height;
    }

    public void setHeight(float height) {
        this.height = height;
    }

    public boolean isOnEdgeOnly() {
        return onEdgeOnly;
    }

    public void setOnEdgeOnly(boolean onEdgeOnly) {
        this.onEdgeOnly = onEdgeOnly;
    }

    @Override
    public PropertyGroupType getType() {
        return PropertyGroupType.CYLINDER;
    }

    @Override
    public Vector3f generateValue() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        float theta = rnd.nextFloat((float) -Math.PI, (float) Math.PI);
        float r = onEdgeOnly ? radius : rnd.nextFloat() * radius;
        if (height <= 0) {
            return new Vector3f(
                    r * (float) Math.cos(theta),
                    r * (float) Math.sin(theta),
                    0
            );
        }
        float z = rnd.nextFloat() * height;

        return new Vector3f(
                r * (float) Math.cos(theta),
                r * (float) Math.sin(theta),
                z
        );
    }

    @Override
    public String toString() {
        return String.format("Cylinder[r=%.2f, h=%.2f, edge=%b]", radius, height, onEdgeOnly);
    }
}
