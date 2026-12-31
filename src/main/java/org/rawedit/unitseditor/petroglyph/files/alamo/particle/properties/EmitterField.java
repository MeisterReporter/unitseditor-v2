package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoMiniChunks;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Describes how a value of the {@link EmitterProperties} is stored: the id of its mini-chunk and its type. Reading and
 * writing go through the same table, so they cannot disagree.
 *
 * @param id      id of the mini-chunk
 * @param getter  reads the value from the properties
 * @param setter  changes the value of the properties
 * @param decoder reads the value from a mini-chunk
 * @param encoder turns the value into the payload of a mini-chunk
 * @param <T>     type of the value
 */
public record EmitterField<T>(int id, Function<EmitterProperties, T> getter, BiConsumer<EmitterProperties, T> setter,
                              Function<AlamoMiniChunks.Mini, T> decoder, Function<T, byte[]> encoder) {

    public static final List<EmitterField<?>> ALL = List.of(
            ofInt(4, EmitterProperties::getShader, EmitterProperties::setShader),
            ofInt(5, EmitterProperties::getNumAdditionalVertices, EmitterProperties::setNumAdditionalVertices),
            ofBool(7, EmitterProperties::isInBursts, EmitterProperties::setInBursts),
            ofBool(8, EmitterProperties::isLinkToSystem, EmitterProperties::setLinkToSystem),
            ofFloat(9, EmitterProperties::getRadialSpeed, EmitterProperties::setRadialSpeed),
            ofVector3(10, EmitterProperties::getAcceleration, EmitterProperties::setAcceleration),
            ofFloat(11, EmitterProperties::getOutwardAcceleration, EmitterProperties::setOutwardAcceleration),
            ofFloat(12, EmitterProperties::getGravity, EmitterProperties::setGravity),
            ofFloat(15, EmitterProperties::getLifetime, EmitterProperties::setLifetime),
            ofInt(16, EmitterProperties::getNumTextureElements, EmitterProperties::setNumTextureElements),
            ofFloat(18, EmitterProperties::getRandomizedScale, EmitterProperties::setRandomizedScale),
            ofFloat(19, EmitterProperties::getRandomizedLifetime, EmitterProperties::setRandomizedLifetime),
            ofInt(20, EmitterProperties::getIndex, EmitterProperties::setIndex),
            ofFloat(23, EmitterProperties::getRandomizedRotation, EmitterProperties::setRandomizedRotation),
            new EmitterField<>(35, EmitterProperties::getRotationDirection, EmitterProperties::setRotationDirection,
                    mini -> (byte) mini.getByte(), value -> new byte[]{value}),
            ofFloat(36, EmitterProperties::getInitialDelay, EmitterProperties::setInitialDelay),
            ofFloat(37, EmitterProperties::getBurstDelay, EmitterProperties::setBurstDelay),
            ofInt(38, EmitterProperties::getNumParticlesPerBurst, EmitterProperties::setNumParticlesPerBurst),
            ofInt(39, EmitterProperties::getNumBursts, EmitterProperties::setNumBursts),
            ofFloat(40, EmitterProperties::getEmitterSpeedMult, EmitterProperties::setEmitterSpeedMult),
            ofInt(42, EmitterProperties::getNumParticlesPerSecond, EmitterProperties::setNumParticlesPerSecond),
            ofBool(43, EmitterProperties::isSortParticles, EmitterProperties::setSortParticles),
            ofVector4(44, EmitterProperties::getRandomizedColor, EmitterProperties::setRandomizedColor),
            ofBool(45, EmitterProperties::isRandomizedIsGrayscale, EmitterProperties::setRandomizedIsGrayscale),
            ofBool(46, EmitterProperties::isNotBillboarded, EmitterProperties::setNotBillboarded),
            ofInt(47, EmitterProperties::getGroundInteraction, EmitterProperties::setGroundInteraction),
            ofFloat(48, EmitterProperties::getBounciness, EmitterProperties::setBounciness),
            ofBool(49, EmitterProperties::isAffectedByWind, EmitterProperties::setAffectedByWind),
            ofFloat(50, EmitterProperties::getFreezeTime, EmitterProperties::setFreezeTime),
            ofFloat(51, EmitterProperties::getSkipTime, EmitterProperties::setSkipTime),
            ofInt(52, EmitterProperties::getEmitMode, EmitterProperties::setEmitMode),
            ofBool(53, EmitterProperties::isObjectSpaceAcceleration, EmitterProperties::setObjectSpaceAcceleration),
            ofBool(59, EmitterProperties::isHeatParticle, EmitterProperties::setHeatParticle),
            ofFloat(60, EmitterProperties::getEmitOffset, EmitterProperties::setEmitOffset),
            ofBool(61, EmitterProperties::isWeatherParticle, EmitterProperties::setWeatherParticle),
            ofFloat(62, EmitterProperties::getWeatherCubeSize, EmitterProperties::setWeatherCubeSize),
            ofFloat(64, EmitterProperties::getWeatherFadeoutDistance, EmitterProperties::setWeatherFadeoutDistance),
            ofBool(65, EmitterProperties::isHasTail, EmitterProperties::setHasTail),
            ofFloat(66, EmitterProperties::getTailSize, EmitterProperties::setTailSize),
            ofBool(67, EmitterProperties::isUseEmitterSpeedMult, EmitterProperties::setUseEmitterSpeedMult),
            ofBool(68, EmitterProperties::isWindDisturbance, EmitterProperties::setWindDisturbance),
            ofBool(70, EmitterProperties::isNoDepthTest, EmitterProperties::setNoDepthTest),
            ofFloat(71, EmitterProperties::getWeatherCubeDistance, EmitterProperties::setWeatherCubeDistance),
            ofBool(72, EmitterProperties::isRandomizedRotationDirection,
                    EmitterProperties::setRandomizedRotationDirection)
    );

    /**
     * Reads the field from its mini-chunk. A missing one leaves the properties at the default.
     */
    public void read(AlamoMiniChunks minis, EmitterProperties properties) {
        AlamoMiniChunks.Mini mini = minis.get(id);
        if (mini != null) setter.accept(properties, decoder.apply(mini));
    }

    /**
     * Writes the field if it differs from what the mini-chunks already say.
     */
    public void write(EmitterProperties properties, AlamoMiniChunks minis) {
        T value = getter.apply(properties);
        AlamoMiniChunks.Mini mini = minis.get(id);
        T stored = mini != null ? decoder.apply(mini) : getter.apply(new EmitterProperties());
        if (!value.equals(stored)) minis.put(id, encoder.apply(value));
    }

    /**
     * The payload for the value of the properties.
     */
    public byte[] encode(EmitterProperties properties) {
        return encoder.apply(getter.apply(properties));
    }

    private static EmitterField<Integer> ofInt(int id, Function<EmitterProperties, Integer> getter,
                                               BiConsumer<EmitterProperties, Integer> setter) {
        return new EmitterField<>(id, getter, setter, mini -> mini.getInt(0), AlamoMiniChunks::bytesOf);
    }

    private static EmitterField<Float> ofFloat(int id, Function<EmitterProperties, Float> getter,
                                               BiConsumer<EmitterProperties, Float> setter) {
        return new EmitterField<>(id, getter, setter, mini -> mini.getFloat(0), AlamoMiniChunks::bytesOf);
    }

    private static EmitterField<Boolean> ofBool(int id, Function<EmitterProperties, Boolean> getter,
                                                BiConsumer<EmitterProperties, Boolean> setter) {
        return new EmitterField<>(id, getter, setter, mini -> mini.getByte() != 0, AlamoMiniChunks::bytesOf);
    }

    private static EmitterField<Vector3f> ofVector3(int id, Function<EmitterProperties, Vector3f> getter,
                                                    BiConsumer<EmitterProperties, Vector3f> setter) {
        return new EmitterField<>(id, getter, setter,
                mini -> new Vector3f(mini.getFloat(0), mini.getFloat(4), mini.getFloat(8)),
                value -> AlamoMiniChunks.bytesOf(value.x(), value.y(), value.z()));
    }

    private static EmitterField<Vector4f> ofVector4(int id, Function<EmitterProperties, Vector4f> getter,
                                                    BiConsumer<EmitterProperties, Vector4f> setter) {
        return new EmitterField<>(id, getter, setter,
                mini -> new Vector4f(mini.getFloat(0), mini.getFloat(4), mini.getFloat(8), mini.getFloat(12)),
                value -> AlamoMiniChunks.bytesOf(value.x(), value.y(), value.z(), value.w()));
    }
}
