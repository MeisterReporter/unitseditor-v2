package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.SceneFrame;

/**
 * Turns meshes on billboard bones towards the camera or the light, as the engine does for every picture.
 */
final class Billboards {

    private static final Vector3f WIND = new Vector3f(1f, 0f, 0f);

    private Billboards() {
    }

    /**
     * Returns the transform of a billboard bone. It keeps its place and gets one scale for all axes, the length of its
     * Z axis.
     *
     * @param world  transform of the bone
     * @param mode   number of the billboard mode in the file
     * @param offset place of the bone relative to its parent
     */
    static Matrix4f turn(Matrix4f world, int mode, Vector3f offset, SceneFrame frame) {
        Vector3f axis = world.getColumn(2, new Vector3f());
        float scale = axis.length();
        Vector3f origin = world.getTranslation(new Vector3f());
        Vector3f back = new Vector3f(frame.getRight()).cross(frame.getUp());
        Vector3f toEye = new Vector3f(frame.getEye()).sub(origin);
        Matrix4f result = switch (mode) {
            case 1 -> facing(back, frame.getUp(), scale, origin);
            case 2 -> facing(toEye, frame.getUp(), scale, origin);
            case 3 -> aroundAxis(back, axis, scale, origin);
            case 4 -> aroundAxis(frame.getSun().negate(), axis, scale, origin);
            case 5 -> aroundAxis(WIND, axis, scale, origin);
            case 6 -> {
                // The glow of a planet: at the parent, moved to the side the light comes from
                Vector3f parent = new Vector3f(origin).sub(offset);
                Vector3f eye = new Vector3f(frame.getEye()).sub(parent);
                Vector3f direction = new Vector3f(eye).normalize();
                Vector3f across = frame.getSun().sub(new Vector3f(direction).mul(frame.getSun().dot(direction)));
                yield facing(eye, frame.getUp(), scale, parent.add(across.mul(scale * offset.length())));
            }
            case 7 -> {
                Vector3f place = frame.getSun().mul(offset.length()).add(frame.getEye());
                yield facing(new Vector3f(frame.getEye()).sub(place), frame.getUp(), scale, place);
            }
            default -> null;
        };
        return result != null ? result : world;
    }

    /** The front (-Y) looks along {@code front}, Z points up. */
    private static Matrix4f facing(Vector3f front, Vector3f up, float scale, Vector3f origin) {
        Vector3f right = new Vector3f(up).cross(front);
        Vector3f newUp = new Vector3f(front).cross(right);
        if (front.lengthSquared() < 1e-10f || right.lengthSquared() < 1e-10f) {
            return null;
        }
        return matrix(right.normalize(scale), new Vector3f(front).normalize(-scale), newUp.normalize(scale), origin);
    }

    /** Turns around the axis only. */
    private static Matrix4f aroundAxis(Vector3f front, Vector3f axis, float scale, Vector3f origin) {
        Vector3f right = new Vector3f(axis).cross(front);
        Vector3f newFront = new Vector3f(axis).cross(right);
        if (right.lengthSquared() < 1e-10f) {
            return null;
        }
        return matrix(right.normalize(scale), newFront.normalize(scale), new Vector3f(axis).normalize(scale), origin);
    }

    private static Matrix4f matrix(Vector3f x, Vector3f y, Vector3f z, Vector3f origin) {
        return new Matrix4f().setColumn(0, new Vector4f(x, 0f)).setColumn(1, new Vector4f(y, 0f))
                .setColumn(2, new Vector4f(z, 0f)).setColumn(3, new Vector4f(origin, 1f))
                .determineProperties();
    }
}
