package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Contains all properties that define an emitter's behavior. Chunk ID: 0x00000002
 */
public class EmitterProperties {

    private int shader;
    private int numAdditionalVertices;
    private boolean inBursts;
    private boolean linkToSystem;
    private float radialSpeed;
    private Vector3f acceleration;
    private float outwardAcceleration;
    private float gravity;
    private float lifetime;
    private int numTextureElements;
    private float randomizedScale;
    private float randomizedLifetime;
    private int index;
    private float randomizedRotation;
    private byte rotationDirection;
    private float initialDelay;
    private float burstDelay;
    private int numParticlesPerBurst;
    private int numBursts;
    private float emitterSpeedMult;
    private int numParticlesPerSecond;
    private Vector4f randomizedColor;
    private boolean randomizedIsGrayscale;
    private boolean isNotBillboarded;
    private int groundInteraction;
    private float bounciness;
    private boolean affectedByWind;
    private float freezeTime;
    private float skipTime;
    private int emitMode;
    private boolean objectSpaceAcceleration;
    private boolean isHeatParticle;
    private float emitOffset;
    private boolean isWeatherParticle;
    private float weatherCubeSize;
    private float weatherFadeoutDistance;
    private boolean hasTail;
    private float tailSize;
    private boolean useEmitterSpeedMult;
    private boolean windDisturbance;
    private boolean noDepthTest;
    private float weatherCubeDistance;
    private boolean randomizedRotationDirection;
    private boolean sortParticles;

    /**
     * Creates the properties with the values the engine uses for a property that is missing in the file.
     */
    public EmitterProperties() {
        this.shader = 1;
        this.numAdditionalVertices = 1;
        this.acceleration = new Vector3f();
        this.lifetime = 1.0f;
        this.numTextureElements = 64;
        this.burstDelay = 1.0f;
        this.numParticlesPerBurst = 1;
        this.numBursts = -1;
        this.emitterSpeedMult = 1.0f;
        this.numParticlesPerSecond = 1;
        this.randomizedColor = new Vector4f();
        this.bounciness = 0.2f;
        this.affectedByWind = true;
        this.emitOffset = 0.5f;
        this.weatherCubeSize = 500.0f;
        this.weatherFadeoutDistance = 100.0f;
        this.tailSize = 50.0f;
    }

    public int getShader() {
        return shader;
    }

    public void setShader(int shader) {
        this.shader = shader;
    }

    public int getNumAdditionalVertices() {
        return numAdditionalVertices;
    }

    public void setNumAdditionalVertices(int numAdditionalVertices) {
        this.numAdditionalVertices = numAdditionalVertices;
    }

    public boolean isInBursts() {
        return inBursts;
    }

    public void setInBursts(boolean inBursts) {
        this.inBursts = inBursts;
    }

    public boolean isLinkToSystem() {
        return linkToSystem;
    }

    public void setLinkToSystem(boolean linkToSystem) {
        this.linkToSystem = linkToSystem;
    }

    /**
     * Constant speed along the line from the emitter's origin to the place a particle was born at. Positive values point
     * away from the origin.
     */
    public float getRadialSpeed() {
        return radialSpeed;
    }

    public void setRadialSpeed(float radialSpeed) {
        this.radialSpeed = radialSpeed;
    }

    /**
     * @return a vector as long as the radial speed. The sign is lost, use {@link #getRadialSpeed()}. The property was
     * mistaken for a vector once, although the file holds a single number.
     */
    @Deprecated
    public Vector3f getInwardSpeed() {
        return new Vector3f(radialSpeed, 0, 0);
    }

    public Vector3f getAcceleration() {
        return acceleration;
    }

    public void setAcceleration(Vector3f acceleration) {
        this.acceleration = acceleration;
    }

    /**
     * Acceleration along the line from the emitter's origin to the particle. Positive values point away from the
     * origin.
     */
    public float getOutwardAcceleration() {
        return outwardAcceleration;
    }

    public void setOutwardAcceleration(float outwardAcceleration) {
        this.outwardAcceleration = outwardAcceleration;
    }

    public float getGravity() {
        return gravity;
    }

    public void setGravity(float gravity) {
        this.gravity = gravity;
    }

    public float getLifetime() {
        return lifetime;
    }

    public void setLifetime(float lifetime) {
        this.lifetime = lifetime;
    }

    public int getNumTextureElements() {
        return numTextureElements;
    }

    public void setNumTextureElements(int numTextureElements) {
        this.numTextureElements = numTextureElements;
    }

    public float getRandomizedScale() {
        return randomizedScale;
    }

    public void setRandomizedScale(float randomizedScale) {
        this.randomizedScale = randomizedScale;
    }

    public float getRandomizedLifetime() {
        return randomizedLifetime;
    }

    public void setRandomizedLifetime(float randomizedLifetime) {
        this.randomizedLifetime = randomizedLifetime;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }

    public float getRandomizedRotation() {
        return randomizedRotation;
    }

    public void setRandomizedRotation(float randomizedRotation) {
        this.randomizedRotation = randomizedRotation;
    }

    /**
     * Not 0 if half of the particles, picked at random, spin in the opposite direction.
     */
    public byte getRotationDirection() {
        return rotationDirection;
    }

    public void setRotationDirection(byte rotationDirection) {
        this.rotationDirection = rotationDirection;
    }

    public float getInitialDelay() {
        return initialDelay;
    }

    public void setInitialDelay(float initialDelay) {
        this.initialDelay = initialDelay;
    }

    public float getBurstDelay() {
        return burstDelay;
    }

    public void setBurstDelay(float burstDelay) {
        this.burstDelay = burstDelay;
    }

    public int getNumParticlesPerBurst() {
        return numParticlesPerBurst;
    }

    public void setNumParticlesPerBurst(int numParticlesPerBurst) {
        this.numParticlesPerBurst = numParticlesPerBurst;
    }

    /**
     * Number of bursts, -1 for an endless emitter.
     */
    public int getNumBursts() {
        return numBursts;
    }

    public void setNumBursts(int numBursts) {
        this.numBursts = numBursts;
    }

    /**
     * Share of the system's motion a particle takes on, only used if {@link #isUseEmitterSpeedMult()} says so.
     */
    public float getEmitterSpeedMult() {
        return emitterSpeedMult;
    }

    public void setEmitterSpeedMult(float emitterSpeedMult) {
        this.emitterSpeedMult = emitterSpeedMult;
    }

    public int getNumParticlesPerSecond() {
        return numParticlesPerSecond;
    }

    public void setNumParticlesPerSecond(int numParticlesPerSecond) {
        this.numParticlesPerSecond = numParticlesPerSecond;
    }

    public Vector4f getRandomizedColor() {
        return randomizedColor;
    }

    public void setRandomizedColor(Vector4f randomizedColor) {
        this.randomizedColor = randomizedColor;
    }

    public boolean isRandomizedIsGrayscale() {
        return randomizedIsGrayscale;
    }

    public void setRandomizedIsGrayscale(boolean randomizedIsGrayscale) {
        this.randomizedIsGrayscale = randomizedIsGrayscale;
    }

    public boolean isNotBillboarded() {
        return isNotBillboarded;
    }

    public void setNotBillboarded(boolean notBillboarded) {
        isNotBillboarded = notBillboarded;
    }

    public int getGroundInteraction() {
        return groundInteraction;
    }

    public void setGroundInteraction(int groundInteraction) {
        this.groundInteraction = groundInteraction;
    }

    public float getBounciness() {
        return bounciness;
    }

    public void setBounciness(float bounciness) {
        this.bounciness = bounciness;
    }

    public boolean isAffectedByWind() {
        return affectedByWind;
    }

    public void setAffectedByWind(boolean affectedByWind) {
        this.affectedByWind = affectedByWind;
    }

    public float getFreezeTime() {
        return freezeTime;
    }

    public void setFreezeTime(float freezeTime) {
        this.freezeTime = freezeTime;
    }

    public float getSkipTime() {
        return skipTime;
    }

    public void setSkipTime(float skipTime) {
        this.skipTime = skipTime;
    }

    public int getEmitMode() {
        return emitMode;
    }

    public void setEmitMode(int emitMode) {
        this.emitMode = emitMode;
    }

    public boolean isObjectSpaceAcceleration() {
        return objectSpaceAcceleration;
    }

    public void setObjectSpaceAcceleration(boolean objectSpaceAcceleration) {
        this.objectSpaceAcceleration = objectSpaceAcceleration;
    }

    public boolean isHeatParticle() {
        return isHeatParticle;
    }

    public void setHeatParticle(boolean heatParticle) {
        isHeatParticle = heatParticle;
    }

    public float getEmitOffset() {
        return emitOffset;
    }

    public void setEmitOffset(float emitOffset) {
        this.emitOffset = emitOffset;
    }

    public boolean isWeatherParticle() {
        return isWeatherParticle;
    }

    public void setWeatherParticle(boolean weatherParticle) {
        isWeatherParticle = weatherParticle;
    }

    public float getWeatherCubeSize() {
        return weatherCubeSize;
    }

    public void setWeatherCubeSize(float weatherCubeSize) {
        this.weatherCubeSize = weatherCubeSize;
    }

    public float getWeatherFadeoutDistance() {
        return weatherFadeoutDistance;
    }

    public void setWeatherFadeoutDistance(float weatherFadeoutDistance) {
        this.weatherFadeoutDistance = weatherFadeoutDistance;
    }

    public boolean isHasTail() {
        return hasTail;
    }

    public void setHasTail(boolean hasTail) {
        this.hasTail = hasTail;
    }

    public float getTailSize() {
        return tailSize;
    }

    public void setTailSize(float tailSize) {
        this.tailSize = tailSize;
    }

    public boolean isUseEmitterSpeedMult() {
        return useEmitterSpeedMult;
    }

    public void setUseEmitterSpeedMult(boolean useEmitterSpeedMult) {
        this.useEmitterSpeedMult = useEmitterSpeedMult;
    }

    public boolean isWindDisturbance() {
        return windDisturbance;
    }

    public void setWindDisturbance(boolean windDisturbance) {
        this.windDisturbance = windDisturbance;
    }

    public boolean isNoDepthTest() {
        return noDepthTest;
    }

    public void setNoDepthTest(boolean noDepthTest) {
        this.noDepthTest = noDepthTest;
    }

    public float getWeatherCubeDistance() {
        return weatherCubeDistance;
    }

    public void setWeatherCubeDistance(float weatherCubeDistance) {
        this.weatherCubeDistance = weatherCubeDistance;
    }

    /**
     * Whether particles are born with a random rotation.
     */
    public boolean isRandomizedRotationDirection() {
        return randomizedRotationDirection;
    }

    public void setRandomizedRotationDirection(boolean randomizedRotationDirection) {
        this.randomizedRotationDirection = randomizedRotationDirection;
    }

    /**
     * Whether the particles are drawn back to front.
     */
    public boolean isSortParticles() {
        return sortParticles;
    }

    public void setSortParticles(boolean sortParticles) {
        this.sortParticles = sortParticles;
    }
}
