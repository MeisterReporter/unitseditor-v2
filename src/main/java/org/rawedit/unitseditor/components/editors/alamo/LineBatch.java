package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.paint.Color;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Colored lines in the space of the renderer.
 */
final class LineBatch {

    static final int FLOATS_PER_VERTEX = 6;

    private float[] data = new float[256];
    private int size = 0;

    void add(Vector3f from, Vector3f to, Color color) {
        addVertex(from, color);
        addVertex(to, color);
    }

    private void addVertex(Vector3f v, Color color) {
        if (size + FLOATS_PER_VERTEX > data.length) data = Arrays.copyOf(data, data.length * 2);
        data[size++] = v.x();
        data[size++] = v.y();
        data[size++] = v.z();
        // The shaders write BGR, because the framebuffer is copied into a BGRA image
        data[size++] = (float) color.getBlue();
        data[size++] = (float) color.getGreen();
        data[size++] = (float) color.getRed();
    }

    float[] toArray() {
        return Arrays.copyOf(data, size);
    }
}
