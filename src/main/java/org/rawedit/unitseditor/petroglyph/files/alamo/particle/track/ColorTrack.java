package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;


/**
 * Track for color channels (red, green, blue, alpha). Values are stored as unsigned bytes (0-255).
 */
public class ColorTrack extends Track<Integer> {

    public ColorTrack() {
        super(255, 255, InterpolationType.LINEAR);
    }

    public ColorTrack(int firstKey, int lastKey, InterpolationType interpolation) {
        super(firstKey, lastKey, interpolation);
    }

    @Override
    protected Integer lerp(Integer a, Integer b, float t) {
        int aVal = a;
        int bVal = b;
        int result = (int) (aVal + (bVal - aVal) * t);
        return Math.clamp(result, 0, 255);
    }

    @Override
    protected Integer hermite(Integer a, Integer b, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        float h1 = 2 * t3 - 3 * t2 + 1;
        float h2 = -2 * t3 + 3 * t2;

        int aVal = a;
        int bVal = b;
        int result = (int) (h1 * aVal + h2 * bVal);
        return Math.clamp(result, 0, 255);
    }
}
