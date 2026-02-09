package org.rawedit.javafx.renderer.layered;

import javafx.scene.image.Image;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a single renderable layer with image, transformation, and animations. Layers can be animated independently
 * and support tiling/looping.
 */
public class RenderLayer {

    private Image image;
    private final LayerTransform transform;
    private final List<LayerAnimation> animations;

    private boolean visible = true;
    private boolean looping = false;

    /**
     * Creates a new render layer with default transformation.
     */
    public RenderLayer() {
        this(null);
    }

    /**
     * Creates a new render layer with the specified image.
     *
     * @param image The image to render (can be null)
     */
    public RenderLayer(Image image) {
        this.image = image;
        this.transform = new LayerTransform();
        this.animations = new ArrayList<>();
    }

    /**
     * Creates a new render layer with image and initial transformation.
     *
     * @param image    The image to render
     * @param x        Initial X position
     * @param y        Initial Y position
     * @param rotation Initial rotation in degrees
     * @param scaleX   Initial X scale
     * @param scaleY   Initial Y scale
     */
    public RenderLayer(Image image, double x, double y, double rotation, double scaleX, double scaleY) {
        this(image, x, y, rotation, scaleX, scaleY, 0.5, 0.5);
    }

    /**
     * Creates a new render layer with image, initial transformation, and pivot point.
     *
     * @param image    The image to render
     * @param x        Initial X position
     * @param y        Initial Y position
     * @param rotation Initial rotation in degrees
     * @param scaleX   Initial X scale
     * @param scaleY   Initial Y scale
     * @param pivotX   Pivot X (0.0 = left, 0.5 = center, 1.0 = right)
     * @param pivotY   Pivot Y (0.0 = top, 0.5 = center, 1.0 = bottom)
     */
    public RenderLayer(Image image, double x, double y, double rotation,
                       double scaleX, double scaleY, double pivotX, double pivotY) {
        this.image = image;
        this.transform = new LayerTransform(x, y, rotation, scaleX, scaleY, 1.0, pivotX, pivotY);
        this.animations = new ArrayList<>();
    }

    /**
     * Updates all active animations for this layer.
     *
     * @param deltaTime Time elapsed since last frame in seconds
     */
    public void update(double deltaTime) {
        // Update animations (iterate backwards to allow removal)
        for (int i = animations.size() - 1; i >= 0; i--) {
            LayerAnimation animation = animations.get(i);

            if (animation.isActive()) {
                animation.update(deltaTime, transform);
            }

            // Remove completed animations
            if (animation.isCompleted() && !animation.isLooping()) {
                animations.remove(i);
            }
        }
    }

    /**
     * Adds an animation to this layer. Multiple animations can run simultaneously.
     *
     * @param animation The animation to add
     */
    public void addAnimation(LayerAnimation animation) {
        animations.add(animation);
        animation.start();
    }

    /**
     * Removes a specific animation from this layer.
     *
     * @param animation The animation to remove
     *
     * @return true if the animation was removed
     */
    public boolean removeAnimation(LayerAnimation animation) {
        return animations.remove(animation);
    }

    /**
     * Removes all animations from this layer.
     */
    public void clearAnimations() {
        animations.clear();
    }

    /**
     * Returns all active animations.
     *
     * @return List of animations
     */
    public List<LayerAnimation> getAnimations() {
        return new ArrayList<>(animations);
    }

    /**
     * Sets the image for this layer.
     *
     * @param image The new image (can be null)
     */
    public void setImage(Image image) {
        this.image = image;
    }

    /**
     * Returns the current image.
     *
     * @return The layer's image
     */
    public Image getImage() {
        return image;
    }

    /**
     * Returns the transformation state of this layer.
     *
     * @return The layer transform
     */
    public LayerTransform getTransform() {
        return transform;
    }

    /**
     * Sets whether this layer should be rendered.
     *
     * @param visible Visibility state
     */
    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /**
     * Checks if this layer is visible.
     *
     * @return true if the layer will be rendered
     */
    public boolean isVisible() {
        return visible;
    }

    /**
     * Enables or disables tiling/looping for this layer. When enabled, the image repeats infinitely in X and Y
     * directions.
     *
     * @param looping true to enable tiling
     */
    public void setLooping(boolean looping) {
        this.looping = looping;
    }

    /**
     * Checks if this layer is set to loop/tile.
     *
     * @return true if tiling is enabled
     */
    public boolean isLooping() {
        return looping;
    }
}
