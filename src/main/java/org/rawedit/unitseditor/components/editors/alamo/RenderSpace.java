package org.rawedit.unitseditor.components.editors.alamo;

import org.joml.Vector3f;

/**
 * Converts between the space of the files, where Z points up, and the space of the camera, where Y points up. It has to
 * agree with SceneFrame.GAME_TO_VIEWER.
 */
final class RenderSpace {

    private RenderSpace() {
    }

    static Vector3f toRenderer(float x, float y, float z) {
        return new Vector3f(x, z, -y);
    }

    static Vector3f toRenderer(Vector3f v) {
        return toRenderer(v.x(), v.y(), v.z());
    }

    /**
     * Converts vectors of three numbers each in place.
     */
    static void toRenderer(float[] vectors) {
        for (int i = 0; i < vectors.length; i += 3) {
            float y = vectors[i + 1];
            vectors[i + 1] = vectors[i + 2];
            vectors[i + 2] = -y;
        }
    }
}
