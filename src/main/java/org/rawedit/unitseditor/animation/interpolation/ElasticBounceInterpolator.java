package org.rawedit.unitseditor.animation.interpolation;

import javafx.animation.Interpolator;

/**
 * Custom elastic bounce interpolator for JavaFX animations.
 * <p>
 * Creates a bouncing effect with exponential decay, simulating realistic spring-like behavior. The interpolator
 * combines sine wave oscillations with an exponential dampening envelope to produce smooth, natural-looking bounce
 * animations.
 * <p>
 * The bounce effect is controlled by four main parameters: - decayBase: Controls dampening rate (higher = slower
 * dampening) - decayExponent: Controls amplitude reduction intensity (lower = faster dampening) - frequencyMultiplier:
 * Controls number of bounces (higher = more bounces) - phaseOffset: Controls bounce pattern timing (shifts oscillation
 * horizontally)
 *
 * @author RawEdit
 */
public class ElasticBounceInterpolator extends Interpolator {

    /**
     * Base for exponential decay calculation. Controls how quickly the oscillation dampens. Higher values result in
     * slower dampening and longer bounce effects. Typical range: 1.5 - 3.0
     */
    private final double decayBase;

    /**
     * Exponent for decay factor. Determines the rate of amplitude reduction over time. Should be negative. Lower values
     * (more negative) cause faster dampening. Typical range: -5.0 to -15.0
     */
    private final double decayExponent;

    /**
     * Phase offset for the sine wave. Shifts the oscillation pattern horizontally. Adjusts the timing of when bounces
     * occur relative to the animation progress. Typical range: 0.0 - 1.0
     */
    private final double phaseOffset;

    /**
     * Frequency multiplier for the oscillation. Controls how many bounces occur during animation. Higher values produce
     * more bounces within the same time period. Typical range: 5.0 - 15.0
     */
    private final double frequencyMultiplier;

    /**
     * Divisor for calculating angular frequency. Determines the wavelength of oscillations (2π / divisor). Controls the
     * smoothness and spread of bounce cycles. Typical range: 2.0 - 4.0
     */
    private final double frequencyDivisor;

    /**
     * Creates an ElasticBounceInterpolator with default parameters.
     * <p>
     * Default values provide a balanced bounce effect with moderate dampening and a reasonable number of bounces over
     * the animation duration.
     * <p>
     * Defaults: - decayBase: 2.0 - decayExponent: -10.0 - phaseOffset: 0.75 - frequencyMultiplier: 10.0 -
     * frequencyDivisor: 3.0
     */
    public ElasticBounceInterpolator() {
        this(2.0, -10.0, 0.75, 10.0, 3.0);
    }

    /**
     * Creates an ElasticBounceInterpolator with custom decay parameters.
     * <p>
     * Use this constructor to adjust how quickly the bounce effect dampens. Frequency parameters use default values for
     * a standard bounce effect.
     *
     * @param decayBase     the base for exponential decay (typically 1.5 - 3.0)
     * @param decayExponent the exponent for amplitude reduction (typically -5.0 to -15.0, must be negative)
     */
    public ElasticBounceInterpolator(double decayBase, double decayExponent) {
        this(decayBase, decayExponent, 0.75, 10.0, 3.0);
    }

    /**
     * Creates an ElasticBounceInterpolator with custom decay and frequency parameters.
     * <p>
     * Use this constructor to fine-tune both the dampening and the number of bounces. Phase offset uses default value
     * for standard bounce timing.
     *
     * @param decayBase           the base for exponential decay (typically 1.5 - 3.0)
     * @param decayExponent       the exponent for amplitude reduction (typically -5.0 to -15.0, must be negative)
     * @param frequencyMultiplier controls bounce count (typically 5.0 - 15.0)
     * @param frequencyDivisor    controls bounce wavelength (typically 2.0 - 4.0)
     */
    public ElasticBounceInterpolator(double decayBase, double decayExponent,
                                     double frequencyMultiplier, double frequencyDivisor) {
        this(decayBase, decayExponent, 0.75, frequencyMultiplier, frequencyDivisor);
    }

    /**
     * Creates an ElasticBounceInterpolator with all custom parameters.
     * <p>
     * This constructor provides complete control over the bounce effect. Adjust parameters experimentally to achieve
     * desired animation behavior.
     *
     * @param decayBase           the base for exponential decay (typically 1.5 - 3.0, higher = slower dampening)
     * @param decayExponent       the exponent for amplitude reduction (typically -5.0 to -15.0, must be negative)
     * @param phaseOffset         the horizontal shift of oscillations (typically 0.0 - 1.0)
     * @param frequencyMultiplier controls bounce count (typically 5.0 - 15.0, higher = more bounces)
     * @param frequencyDivisor    controls bounce wavelength (typically 2.0 - 4.0, higher = smoother)
     *
     * @throws IllegalArgumentException if decayExponent is not negative
     */
    public ElasticBounceInterpolator(double decayBase, double decayExponent, double phaseOffset,
                                     double frequencyMultiplier, double frequencyDivisor) {
        if (decayExponent >= 0) {
            throw new IllegalArgumentException("decayExponent must be negative, got: " + decayExponent);
        }

        this.decayBase = decayBase;
        this.decayExponent = decayExponent;
        this.phaseOffset = phaseOffset;
        this.frequencyMultiplier = frequencyMultiplier;
        this.frequencyDivisor = frequencyDivisor;
    }

    @Override
    protected double curve(double t) {
        if (t == 0) {
            return 0;
        }
        if (t == 1) {
            return 1;
        }

        // Calculate exponential decay envelope to dampen bounces over time
        double dampingEnvelope = Math.pow(decayBase, decayExponent * t);

        // Calculate angular frequency (2π / frequencyDivisor radians per cycle)
        double angularFrequency = (2 * Math.PI) / frequencyDivisor;

        // Calculate phase for sine wave including frequency and offset
        double phase = (t * frequencyMultiplier - phaseOffset) * angularFrequency;

        // Combine damped oscillation with envelope and offset to 1.0
        return dampingEnvelope * Math.sin(phase) + 1;
    }
}
