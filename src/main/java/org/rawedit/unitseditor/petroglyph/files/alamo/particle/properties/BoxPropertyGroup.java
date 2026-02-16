package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;
import org.rawedit.unitseditor.util.CustomMath;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Property group that generates values within a cube centered at origin.
 */
public class BoxPropertyGroup implements PropertyGroup {

    private float sideLength;

    private Vector3f min;
    private Vector3f max;

    public BoxPropertyGroup() {
        this.min = new Vector3f();
        this.max = new Vector3f();
    }

    public BoxPropertyGroup(Vector3f min, Vector3f max) {
        this.min = min;
        this.max = max;
    }

    public Vector3f getMin() {
        return min;
    }

    public void setMin(Vector3f min) {
        this.min = min;
    }

    public Vector3f getMax() {
        return max;
    }

    public void setMax(Vector3f max) {
        this.max = max;
    }

    @Override
    public PropertyGroupType getType() {
        return PropertyGroupType.BOX;
    }

    @Override
    public Vector3f generateValue() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        return new Vector3f(
                CustomMath.sRndFloat(rnd, min.x(), max.x()),
                CustomMath.sRndFloat(rnd, min.y(), max.y()),
                CustomMath.sRndFloat(rnd, min.z(), max.z())
        );
    }

    @Override
    public String toString() {
        return String.format("Cube[%s to %s]", min, max);
    }
}
