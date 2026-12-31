package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

/**
 * Everything an animation says about one bone. The transforms are relative to the parent bone and replace the one the
 * bone has in the model. Chunk ID: 0x00001002
 */
public class AnimationTrack {

    private final AlamoChunk chunk;
    private String boneName;
    private int boneIndex;

    private final AnimationChannel translation;
    private final AnimationChannel rotation;
    private final AnimationChannel scale;
    private final FrameBits visibility;
    private final FrameBits stepKeys;

    AnimationTrack(AlamoChunk chunk, String boneName, int boneIndex, AnimationChannel translation,
                   AnimationChannel rotation, AnimationChannel scale, FrameBits visibility, FrameBits stepKeys) {
        this.chunk = chunk;
        this.boneName = boneName;
        this.boneIndex = boneIndex;
        this.translation = translation;
        this.rotation = rotation;
        this.scale = scale;
        this.visibility = visibility;
        this.stepKeys = stepKeys;
    }

    AlamoChunk getChunk() {
        return chunk;
    }

    public String getBoneName() {
        return boneName;
    }

    public void setBoneName(String boneName) {
        this.boneName = boneName;
    }

    /**
     * Index of the bone in the skeleton the animation was made for. Use {@link AlamoAnimation#resolveBones} to find the
     * bone in a model.
     */
    public int getBoneIndex() {
        return boneIndex;
    }

    public void setBoneIndex(int boneIndex) {
        this.boneIndex = boneIndex;
    }

    public AnimationChannel getTranslation() {
        return translation;
    }

    /**
     * Rotations as quaternions (x, y, z, w).
     */
    public AnimationChannel getRotation() {
        return rotation;
    }

    /**
     * No original file has scale tracks.
     */
    public AnimationChannel getScale() {
        return scale;
    }

    /**
     * Whether the bone, and what hangs on it, is shown.
     */
    public FrameBits getVisibility() {
        return visibility;
    }

    /**
     * Frames whose value is kept up to the next frame instead of being blended.
     */
    public FrameBits getStepKeys() {
        return stepKeys;
    }

    /**
     * Whether anything changes over time.
     */
    public boolean isAnimated() {
        return translation.isAnimated() || rotation.isAnimated() || scale.isAnimated() || visibility.isPresent();
    }

    /**
     * The transform at a time given in frames.
     */
    public Matrix4f sample(float frame, int frameCount) {
        float clamped = Math.clamp(frame, 0, Math.max(0, frameCount - 1));
        int from = (int) clamped;
        int to = Math.min(from + 1, Math.max(0, frameCount - 1));
        float t = stepKeys.get(from) ? 0 : clamped - from;
        return new Matrix4f().translationRotateScale(
                vectorAt(translation, from).lerp(vectorAt(translation, to), t),
                quaternionAt(from).slerp(quaternionAt(to), t),
                vectorAt(scale, from).lerp(vectorAt(scale, to), t));
    }

    private static Vector3f vectorAt(AnimationChannel channel, int frame) {
        return new Vector3f(channel.get(frame, 0), channel.get(frame, 1), channel.get(frame, 2));
    }

    private Quaternionf quaternionAt(int frame) {
        return new Quaternionf(rotation.get(frame, 0), rotation.get(frame, 1), rotation.get(frame, 2),
                rotation.get(frame, 3));
    }

    @Override
    public String toString() {
        return "AnimationTrack[" + boneName + ", " + boneIndex + "]";
    }
}
