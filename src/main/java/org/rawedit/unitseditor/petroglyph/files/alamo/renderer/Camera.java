package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Orbit camera implementation used by the model viewer.
 * <p>
 * The camera orbits a target point using yaw and pitch angles and supports zooming by changing the orbit distance. It
 * lives in OpenGL's usual space with Y up; {@link SceneFrame} turns that into the game's space with Z up.
 */
public class Camera {

    private static final float FIELD_OF_VIEW = (float) Math.toRadians(45.0f);

    private final Vector3f position = new Vector3f();
    private final Vector3f target = new Vector3f();
    private final Vector3f up = new Vector3f(0, 1, 0);

    // TODO: Make the start distance configurable
    private float distance = 250.0f;
    private float yaw = 30.0f;    // Horizontal rotation
    private float pitch = 20.0f; // Vertical rotation, positive from above
    private float sceneRadius = 0.0f;

    private final Matrix4f viewMatrix = new Matrix4f();

    public Camera() {
        updateViewMatrix();
    }

    /**
     * Rotates the camera by the given yaw and pitch deltas (degrees). A negative pitch delta moves the camera up.
     */
    public void rotate(float deltaYaw, float deltaPitch) {
        yaw += deltaYaw;
        pitch -= deltaPitch;

        // Clamp pitch
        pitch = Math.max(-89.0f, Math.min(89.0f, pitch));

        updateViewMatrix();
    }

    /**
     * Sets the direction the camera looks from (degrees). A yaw of 0 looks along the game's Y axis.
     */
    public void setRotation(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = Math.max(-89.0f, Math.min(89.0f, pitch));
        updateViewMatrix();
    }

    /**
     * Places the camera.
     *
     * @param target   point the camera looks at (Y up)
     * @param distance distance to that point
     * @param yaw      horizontal rotation in degrees
     * @param pitch    vertical rotation in degrees, positive from above
     */
    public void set(Vector3f target, float distance, float yaw, float pitch) {
        this.target.set(target);
        this.distance = Math.max(0.01f, distance);
        setRotation(yaw, pitch);
    }

    /**
     * Moves closer (positive) or away. The step grows with the distance, 50 units halve it; the distance does not get
     * below 1.0f.
     */
    public void zoom(float delta) {
        distance = Math.max(1.0f, distance * (float) Math.pow(2.0, -delta / 50.0));
        updateViewMatrix();
    }

    /**
     * Looks at a sphere so that it fills the view.
     *
     * @param center centre in the space of the camera (Y up)
     */
    public void focus(Vector3f center, float radius) {
        target.set(center);
        sceneRadius = radius;
        distance = Math.max(1.0f, radius / (float) Math.sin(FIELD_OF_VIEW / 2.0f) * 0.9f);
        updateViewMatrix();
    }

    private void updateViewMatrix() {
        // Orbit camera calculation
        float yawRad = (float) Math.toRadians(yaw);
        float pitchRad = (float) Math.toRadians(pitch);

        position.x = target.x + distance * (float) (Math.cos(pitchRad) * Math.sin(yawRad));
        position.y = target.y + distance * (float) (Math.sin(pitchRad));
        position.z = target.z + distance * (float) (Math.cos(pitchRad) * Math.cos(yawRad));

        viewMatrix.identity();
        viewMatrix.lookAt(position, target, up);
    }

    public Matrix4f getViewMatrix() {
        return viewMatrix;
    }

    /**
     * Returns the projection for a viewport.
     *
     * @param zeroToOne whether depth goes from 0 to 1 as in Direct3D instead of -1 to 1
     */
    public Matrix4f getProjection(int width, int height, boolean zeroToOne) {
        // Moving both planes with the distance keeps the depth buffer exact for small and large models
        float near = Math.clamp(distance * 0.01f, 0.001f, 20.0f);
        float far = Math.max(10000.0f, (distance + sceneRadius) * 4.0f);
        return new Matrix4f().setPerspective(FIELD_OF_VIEW, (float) width / Math.max(height, 1), near, far, zeroToOne);
    }

    public Vector3f getPosition() {
        return position;
    }

    public float getDistance() {
        return distance;
    }
}
