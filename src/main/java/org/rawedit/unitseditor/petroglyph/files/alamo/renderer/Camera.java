package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Orbit camera implementation used by the model viewer.
 *
 * The camera orbits a target point using yaw and pitch angles and supports
 * zooming by changing the orbit distance.
 */
public class Camera {
    
    private Vector3f position;
    private Vector3f target;
    private Vector3f up;

    // TODO: Make the start distance configurable
    private float distance = 250.0f;
    private float yaw = 0.0f;    // Horizontal rotation
    private float pitch = -20.0f; // Vertical rotation
    
    private Matrix4f viewMatrix;
    
    public Camera() {
        position = new Vector3f(0, 2, 5);
        target = new Vector3f(0, 0, 0);
        up = new Vector3f(0, 1, 0);
        viewMatrix = new Matrix4f();
        updateViewMatrix();
    }
    
    /**
     * Rotates the camera by the given yaw and pitch deltas (degrees).
     */
    public void rotate(float deltaYaw, float deltaPitch) {
        yaw += deltaYaw;
        pitch += deltaPitch;
        
        // Clamp pitch
        pitch = Math.max(-89.0f, Math.min(89.0f, pitch));
        
        updateViewMatrix();
    }
    
    /**
     * Adjusts the orbit distance; distance is clamped to a minimum of 1.0f.
     */
    public void zoom(float delta) {
        distance -= delta;
        // Limit Distance: not closer than 1 unit away
        distance = Math.max(1.0f, distance);
        updateViewMatrix();
    }
    
    private void updateViewMatrix() {
        // Orbit camera calculation
        float yawRad = (float) Math.toRadians(yaw);
        float pitchRad = (float) Math.toRadians(pitch);
        
        position.x = target.x + distance * (float)(Math.cos(pitchRad) * Math.sin(yawRad));
        position.y = target.y + distance * (float)(Math.sin(pitchRad));
        position.z = target.z + distance * (float)(Math.cos(pitchRad) * Math.cos(yawRad));
        
        viewMatrix.identity();
        viewMatrix.lookAt(position, target, up);
    }
    
    public Matrix4f getViewMatrix() {
        return viewMatrix;
    }
    
    public Vector3f getPosition() {
        return position;
    }
}