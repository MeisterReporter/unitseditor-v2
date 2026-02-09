package org.rawedit.javafx.renderer.layered;

import javafx.util.Duration;

/**
 * Animates layer transform properties over time. Supports both time-based (duration) and delta-based (per-frame)
 * animations.
 * <p>
 * Animation modes: - ONCE: Plays once and stops - LOOP: Repeats from start when reaching end - BOUNCE: Alternates
 * between start and end values
 */
public class LayerAnimation {

    /**
     * Animation loop behavior.
     */
    public enum LoopMode {
        /**
         * Plays once and stops
         */
        ONCE,
        /**
         * Restarts from beginning when reaching end
         */
        LOOP,
        /**
         * Reverses direction when reaching either end
         */
        BOUNCE
    }

    /**
     * Transform property to animate.
     */
    public enum Property {
        X, Y, ROTATION, SCALE_X, SCALE_Y, ALPHA, PIVOT_X, PIVOT_Y
    }

    private final Property property;
    private final double fromValue;
    private final double toValue;
    private final LoopMode loopMode;

    // Time-based animation
    private final Duration duration;
    private double elapsed = 0;

    // Delta-based animation
    private final Double deltaPerFrame;

    private boolean active = false;
    private boolean completed = false;
    private boolean reversed = false;

    /**
     * Creates a time-based animation.
     *
     * @param property  The property to animate
     * @param fromValue Starting value
     * @param toValue   Ending value
     * @param duration  Animation duration
     * @param loopMode  Loop behavior
     */
    public LayerAnimation(Property property, double fromValue, double toValue,
                          Duration duration, LoopMode loopMode) {
        this.property = property;
        this.fromValue = fromValue;
        this.toValue = toValue;
        this.duration = duration;
        this.loopMode = loopMode;
        this.deltaPerFrame = null;
    }

    /**
     * Creates a delta-based animation that adds a constant value each frame.
     *
     * @param property      The property to animate
     * @param fromValue     Starting value
     * @param toValue       Ending value (for ONCE mode)
     * @param deltaPerFrame Value to add each frame
     * @param loopMode      Loop behavior
     */
    public LayerAnimation(Property property, double fromValue, double toValue,
                          double deltaPerFrame, LoopMode loopMode) {
        this.property = property;
        this.fromValue = fromValue;
        this.toValue = toValue;
        this.duration = null;
        this.deltaPerFrame = deltaPerFrame;
        this.loopMode = loopMode;
    }

    /**
     * Convenience constructor for simple time-based animation without looping.
     *
     * @param property  The property to animate
     * @param fromValue Starting value
     * @param toValue   Ending value
     * @param duration  Animation duration
     */
    public LayerAnimation(Property property, double fromValue, double toValue, Duration duration) {
        this(property, fromValue, toValue, duration, LoopMode.ONCE);
    }

    /**
     * Starts or restarts the animation.
     */
    public void start() {
        active = true;
        completed = false;
        elapsed = 0;
        reversed = false;
    }

    /**
     * Pauses the animation.
     */
    public void pause() {
        active = false;
    }

    /**
     * Resumes a paused animation.
     */
    public void resume() {
        if (!completed) {
            active = true;
        }
    }

    /**
     * Stops and resets the animation.
     */
    public void stop() {
        active = false;
        completed = true;
        elapsed = 0;
    }

    /**
     * Updates the animation and applies changes to the transform.
     *
     * @param deltaTime Time elapsed since last frame in seconds
     * @param transform The transform to modify
     */
    public void update(double deltaTime, LayerTransform transform) {
        if (!active) return;

        if (duration != null) {
            updateTimeBased(deltaTime, transform);
        } else if (deltaPerFrame != null) {
            updateDeltaBased(deltaTime, transform);
        }
    }

    /**
     * Updates time-based animation using duration and interpolation.
     */
    private void updateTimeBased(double deltaTime, LayerTransform transform) {
        elapsed += deltaTime;
        double totalDuration = duration.toSeconds();

        double progress = Math.min(elapsed / totalDuration, 1.0);

        if (reversed) {
            progress = 1.0 - progress;
        }

        double value = interpolate(fromValue, toValue, progress);
        applyValue(transform, value);

        // Handle completion and looping
        if (elapsed >= totalDuration) {
            switch (loopMode) {
                case ONCE:
                    completed = true;
                    active = false;
                    applyValue(transform, reversed ? fromValue : toValue);
                    break;

                case LOOP:
                    elapsed = 0;
                    reversed = false;
                    break;

                case BOUNCE:
                    elapsed = 0;
                    reversed = !reversed;
                    break;
            }
        }
    }

    /**
     * Updates delta-based animation by adding constant value each frame.
     */
    private void updateDeltaBased(double deltaTime, LayerTransform transform) {
        double currentValue = getValue(transform);
        double delta = deltaPerFrame * (reversed ? -1 : 1);
        double newValue = currentValue + delta;

        // Check bounds for ONCE mode
        if (loopMode == LoopMode.ONCE) {
            if ((delta > 0 && newValue >= toValue) || (delta < 0 && newValue <= toValue)) {
                newValue = toValue;
                completed = true;
                active = false;
            }
        }
        // Handle BOUNCE mode
        else if (loopMode == LoopMode.BOUNCE) {
            if ((delta > 0 && newValue >= toValue) || (delta < 0 && newValue <= fromValue)) {
                reversed = !reversed;
                newValue = reversed ? toValue : fromValue;
            }
        }
        // LOOP mode wraps around
        else if (loopMode == LoopMode.LOOP) {
            if (delta > 0 && newValue >= toValue) {
                newValue = fromValue + (newValue - toValue);
            } else if (delta < 0 && newValue <= fromValue) {
                newValue = toValue - (fromValue - newValue);
            }
        }

        applyValue(transform, newValue);
    }

    /**
     * Linear interpolation between two values.
     */
    private double interpolate(double from, double to, double progress) {
        return from + (to - from) * progress;
    }

    /**
     * Retrieves the current value of the animated property from the transform.
     */
    private double getValue(LayerTransform transform) {
        switch (property) {
            case X:
                return transform.x;
            case Y:
                return transform.y;
            case ROTATION:
                return transform.rotation;
            case SCALE_X:
                return transform.scaleX;
            case SCALE_Y:
                return transform.scaleY;
            case ALPHA:
                return transform.alpha;
            case PIVOT_X:
                return transform.pivotX;
            case PIVOT_Y:
                return transform.pivotY;
            default:
                return 0;
        }
    }

    /**
     * Applies a value to the animated property on the transform.
     */
    private void applyValue(LayerTransform transform, double value) {
        switch (property) {
            case X:
                transform.x = value;
                break;
            case Y:
                transform.y = value;
                break;
            case ROTATION:
                transform.rotation = value;
                break;
            case SCALE_X:
                transform.scaleX = value;
                break;
            case SCALE_Y:
                transform.scaleY = value;
                break;
            case ALPHA:
                transform.setAlpha(value);
                break;
            case PIVOT_X:
                transform.pivotX = value;
                break;
            case PIVOT_Y:
                transform.pivotY = value;
                break;
        }
    }

    /**
     * Checks if the animation is currently active.
     *
     * @return true if animation is running
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Checks if the animation has completed (only relevant for ONCE mode).
     *
     * @return true if animation has finished
     */
    public boolean isCompleted() {
        return completed;
    }

    /**
     * Checks if the animation loops.
     *
     * @return true if loop mode is not ONCE
     */
    public boolean isLooping() {
        return loopMode != LoopMode.ONCE;
    }

    /**
     * Returns the animated property.
     *
     * @return The property being animated
     */
    public Property getProperty() {
        return property;
    }

    /**
     * Returns the loop mode.
     *
     * @return The loop behavior
     */
    public LoopMode getLoopMode() {
        return loopMode;
    }
}
