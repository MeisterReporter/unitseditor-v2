package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;

import java.util.ArrayList;
import java.util.List;

/**
 * An Alamo animation (.ala). It moves the bones of one model.
 */
public class AlamoAnimation {

    private final AlamoChunkFile chunks;
    private final int frameCount;
    private final boolean sharedLayout;
    private float framesPerSecond;
    private final List<AnimationTrack> tracks = new ArrayList<>();

    AlamoAnimation(AlamoChunkFile chunks, int frameCount, float framesPerSecond, boolean sharedLayout) {
        this.chunks = chunks;
        this.frameCount = frameCount;
        this.framesPerSecond = framesPerSecond;
        this.sharedLayout = sharedLayout;
    }

    AlamoChunkFile getChunks() {
        return chunks;
    }

    public int getFrameCount() {
        return frameCount;
    }

    public float getFramesPerSecond() {
        return framesPerSecond;
    }

    public void setFramesPerSecond(float framesPerSecond) {
        this.framesPerSecond = framesPerSecond;
    }

    /**
     * Whether the file has the layout of Forces of Corruption, in which all bones share one block of values per kind.
     * It has no step keys.
     */
    public boolean isSharedLayout() {
        return sharedLayout;
    }

    public List<AnimationTrack> getTracks() {
        return tracks;
    }

    /**
     * The time of the last frame in seconds.
     */
    public float getDuration() {
        return frameCount > 1 && framesPerSecond > 0 ? (frameCount - 1) / framesPerSecond : 0;
    }

    /**
     * Finds the bone of a model each track belongs to. The index counts if the bone has the same name, otherwise the
     * name does: variants of a model have other indices.
     *
     * @return a bone index per track, -1 if the model has no such bone
     */
    public int[] resolveBones(AlamoObjectFile model) {
        int[] result = new int[tracks.size()];
        for (int i = 0; i < result.length; i++) {
            AnimationTrack track = tracks.get(i);
            Bone bone = model.getBone(track.getBoneIndex());
            result[i] = bone != null && bone.getName().equalsIgnoreCase(track.getBoneName())
                    ? track.getBoneIndex() : indexOf(model, track.getBoneName());
        }
        return result;
    }

    private static int indexOf(AlamoObjectFile model, String boneName) {
        for (int i = 0; i < model.getBones().size(); i++) {
            if (model.getBones().get(i).getName().equalsIgnoreCase(boneName)) return i;
        }
        return -1;
    }
}
