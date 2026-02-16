package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;
import org.rawedit.unitseditor.util.CustomMath;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Property group that generates values within an axis-aligned bounding box.
 */
public class CubePropertyGroup implements PropertyGroup {

    private float sideLength;

    public CubePropertyGroup() {
        this.sideLength = 1f;
    }

    public CubePropertyGroup(float sideLength) {
        this.sideLength = sideLength;
    }

    public float getSideLength() {
        return sideLength;
    }

    public void setSideLength(float sideLength) {
        this.sideLength = sideLength;
    }

    @Override
    public PropertyGroupType getType() {
        return PropertyGroupType.CUBE;
    }

    @Override
    public Vector3f generateValue() {
        if (sideLength <= 0) return new Vector3f(0, 0, 0);
        float half = sideLength / 2.0f;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        return new Vector3f(
                CustomMath.sRndFloat(rnd, -half, half),
                CustomMath.sRndFloat(rnd, -half, half),
                CustomMath.sRndFloat(rnd, -half, half)
        );
    }

    @Override
    public String toString() {
        return String.format("Box[side=%.2f]", sideLength);
    }
}
