package org.rawedit.javafx.renderer.layered;

import javafx.util.Duration;

/**
 * Fluent builder for creating LayerAnimation instances with convenient method chaining. Simplifies animation creation
 * with readable, declarative syntax.
 * <p>
 * Example usage:
 * <pre>
 * LayerAnimation anim = LayerAnimationBuilder.animate(Property.X)
 *     .from(0).to(100)
 *     .duration(Duration.seconds(2))
 *     .loop(LoopMode.BOUNCE)
 *     .build();
 * </pre>
 */
public class LayerAnimationBuilder {

    private LayerAnimation.Property property;
    private Double fromValue;
    private Double toValue;
    private Duration duration;
    private Double deltaPerFrame;
    private LayerAnimation.LoopMode loopMode = LayerAnimation.LoopMode.ONCE;

    private LayerAnimationBuilder(LayerAnimation.Property property) {
        this.property = property;
    }

    /**
     * Starts building an animation for the specified property.
     *
     * @param property The property to animate
     *
     * @return A new builder instance
     */
    public static LayerAnimationBuilder animate(LayerAnimation.Property property) {
        return new LayerAnimationBuilder(property);
    }

    /**
     * Sets the starting value for the animation.
     *
     * @param value Starting value
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder from(double value) {
        this.fromValue = value;
        return this;
    }

    /**
     * Sets the ending value for the animation.
     *
     * @param value Ending value
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder to(double value) {
        this.toValue = value;
        return this;
    }

    /**
     * Sets the animation duration (creates time-based animation).
     *
     * @param duration Animation duration
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder duration(Duration duration) {
        this.duration = duration;
        this.deltaPerFrame = null;
        return this;
    }

    /**
     * Sets the per-frame delta (creates delta-based animation).
     *
     * @param delta Value to add each frame
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder delta(double delta) {
        this.deltaPerFrame = delta;
        this.duration = null;
        return this;
    }

    /**
     * Sets the loop mode for the animation.
     *
     * @param mode Loop behavior
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder loop(LayerAnimation.LoopMode mode) {
        this.loopMode = mode;
        return this;
    }

    /**
     * Convenience method to enable simple looping.
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder loop() {
        return loop(LayerAnimation.LoopMode.LOOP);
    }

    /**
     * Convenience method to enable bounce looping.
     *
     * @return This builder for chaining
     */
    public LayerAnimationBuilder bounce() {
        return loop(LayerAnimation.LoopMode.BOUNCE);
    }

    /**
     * Builds the animation with the configured parameters.
     *
     * @return A new LayerAnimation instance
     *
     * @throws IllegalStateException if required parameters are missing
     */
    public LayerAnimation build() {
        if (fromValue == null || toValue == null) {
            throw new IllegalStateException("Both 'from' and 'to' values must be specified");
        }

        if (duration != null) {
            return new LayerAnimation(property, fromValue, toValue, duration, loopMode);
        } else if (deltaPerFrame != null) {
            return new LayerAnimation(property, fromValue, toValue, deltaPerFrame, loopMode);
        } else {
            throw new IllegalStateException("Either 'duration' or 'delta' must be specified");
        }
    }
}
