package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.shapes;

import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.point.MyPoint;

/**
 * Lightweight polygon helper used by the renderer for shape utilities.
 * <p>
 * The class validates input and ensures a polygon has at least three points. Currently this is a minimal placeholder
 * and may be extended with geometry operations (triangulation, area, winding) in the future.
 */
public class MyPolygon {

    /**
     * Creates a polygon from the provided points.
     *
     * @param points vertices of the polygon; must contain at least 3 points
     *
     * @throws IllegalArgumentException when less than 3 points are supplied
     */
    public MyPolygon(MyPoint... points) {
        if (points.length < 3) {
            throw new IllegalArgumentException("A polygon must have at least 3 points");
        }
    }
}
