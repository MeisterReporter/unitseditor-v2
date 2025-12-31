package org.rawedit.unitseditor.petroglyph.files.alamo.renderer.shapes;

import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.point.MyPoint;

public class MyPolygon {

    public MyPolygon(MyPoint... points) {
        if (points.length < 3) {
            throw new IllegalArgumentException("A polygon must have at least 3 points");
        }
    }
}
