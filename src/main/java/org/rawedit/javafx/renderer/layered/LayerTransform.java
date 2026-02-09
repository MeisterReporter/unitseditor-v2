package org.rawedit.javafx.renderer.layered;

/**
 * Represents the transformation state of a render layer. All transformation properties are mutable and can be
 * animated.
 */
public class LayerTransform {

    public double x;
    public double y;
    public double rotation; // in degrees
    public double scaleX;
    public double scaleY;
    public double alpha; // 0.0 to 1.0

    // Pivot point for rotation and scaling (0.0 to 1.0, where 0.5 = center)
    public double pivotX;
    public double pivotY;

    /**
     * Creates a transform with default identity values.
     * Pivot is set to center (0.5, 0.5).
     */
    public LayerTransform() {
        this(0, 0, 0, 1, 1, 1, 0.5, 0.5);
    }

    /**
     * Creates a transform with specified values.
     * Pivot is set to center (0.5, 0.5).
     *
     * @param x X position
     * @param y Y position
     * @param rotation Rotation in degrees
     * @param scaleX X scale factor
     * @param scaleY Y scale factor
     * @param alpha Opacity (0.0 - 1.0)
     */
    public LayerTransform(double x, double y, double rotation, double scaleX, double scaleY, double alpha) {
        this(x, y, rotation, scaleX, scaleY, alpha, 0.5, 0.5);
    }

    /**
     * Creates a transform with specified values including pivot point.
     *
     * @param x X position
     * @param y Y position
     * @param rotation Rotation in degrees
     * @param scaleX X scale factor
     * @param scaleY Y scale factor
     * @param alpha Opacity (0.0 - 1.0)
     * @param pivotX Pivot X (0.0 = left, 0.5 = center, 1.0 = right)
     * @param pivotY Pivot Y (0.0 = top, 0.5 = center, 1.0 = bottom)
     */
    public LayerTransform(double x, double y, double rotation, double scaleX, double scaleY,
                          double alpha, double pivotX, double pivotY) {
        this.x = x;
        this.y = y;
        this.rotation = rotation;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
        this.alpha = Math.max(0.0, Math.min(1.0, alpha));
        this.pivotX = pivotX;
        this.pivotY = pivotY;
    }

    /**
     * Sets the position of the transform.
     *
     * @param x X coordinate
     * @param y Y coordinate
     */
    public void setPosition(double x, double y) {
        this.x = x;
        this.y = y;
    }

    /**
     * Sets the scale of the transform.
     *
     * @param scaleX X scale factor
     * @param scaleY Y scale factor
     */
    public void setScale(double scaleX, double scaleY) {
        this.scaleX = scaleX;
        this.scaleY = scaleY;
    }

    /**
     * Sets uniform scale for both axes.
     *
     * @param scale Scale factor
     */
    public void setScale(double scale) {
        this.scaleX = scale;
        this.scaleY = scale;
    }

    /**
     * Sets the rotation in degrees.
     *
     * @param rotation Rotation angle
     */
    public void setRotation(double rotation) {
        this.rotation = rotation;
    }

    /**
     * Sets the pivot point for rotation and scaling.
     *
     * @param pivotX Pivot X (0.0 = left, 0.5 = center, 1.0 = right)
     * @param pivotY Pivot Y (0.0 = top, 0.5 = center, 1.0 = bottom)
     */
    public void setPivot(double pivotX, double pivotY) {
        this.pivotX = pivotX;
        this.pivotY = pivotY;
    }

    /**
     * Sets the pivot point to the center of the image.
     */
    public void setPivotCenter() {
        this.pivotX = 0.5;
        this.pivotY = 0.5;
    }

    /**
     * Sets the pivot point to the top-left corner.
     */
    public void setPivotTopLeft() {
        this.pivotX = 0.0;
        this.pivotY = 0.0;
    }

    /**
     * Sets the pivot point to the bottom-center.
     */
    public void setPivotBottomCenter() {
        this.pivotX = 0.5;
        this.pivotY = 1.0;
    }

    /**
     * Sets the opacity/alpha value.
     *
     * @param alpha Alpha value (clamped to 0.0 - 1.0)
     */
    public void setAlpha(double alpha) {
        this.alpha = Math.max(0.0, Math.min(1.0, alpha));
    }

    /**
     * Creates a copy of this transform.
     *
     * @return New transform with same values
     */
    public LayerTransform copy() {
        return new LayerTransform(x, y, rotation, scaleX, scaleY, alpha, pivotX, pivotY);
    }

    @Override
    public String toString() {
        return String.format("Transform[x=%.2f, y=%.2f, rot=%.2f°, scale=(%.2f, %.2f), alpha=%.2f, pivot=(%.2f, %.2f)]",
                x, y, rotation, scaleX, scaleY, alpha, pivotX, pivotY);
    }
}
