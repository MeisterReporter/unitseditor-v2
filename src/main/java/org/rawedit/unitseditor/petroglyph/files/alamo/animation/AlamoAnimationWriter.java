package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser.Kind;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser.Words;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoMiniChunks;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser.*;

/**
 * Writes Alamo animations (.ala) in the layout they were read in.
 * <p>
 * Only values that differ from the file are written. The file holds translations as 16-bit steps between the lowest and
 * the highest value of a bone. A value within that range changes nothing else, one outside of it means that all
 * translations of the bone have to be packed again.
 */
public final class AlamoAnimationWriter {

    private static final int MAX_STEP = 0xFFFF;

    private final AlamoAnimation animation;
    private final AlamoChunk root;
    private final AlamoMiniChunks info;

    private AlamoAnimationWriter(AlamoAnimation animation, AlamoChunk root) {
        this.animation = animation;
        this.root = root;
        this.info = AlamoMiniChunks.parse(root.getChild(CHUNK_INFO).getData());
    }

    public static byte[] write(AlamoAnimation animation) {
        Map<AlamoChunk, AlamoChunk> copies = new IdentityHashMap<>();
        AlamoChunkFile file = animation.getChunks().copy(copies);
        AlamoChunk root = file.getRoot(CHUNK_ANIMATION);

        AlamoAnimationWriter writer = new AlamoAnimationWriter(animation, root);
        AlamoMiniChunks.Mini rate = writer.info.get(MINI_FRAME_RATE);
        if (rate == null || rate.getFloat(0) != animation.getFramesPerSecond()) {
            writer.info.put(MINI_FRAME_RATE, AlamoMiniChunks.bytesOf(animation.getFramesPerSecond()));
        }
        for (AnimationTrack track : animation.getTracks()) {
            writer.writeTrack(track, copies.get(track.getChunk()));
        }
        root.getChild(CHUNK_INFO).setData(writer.info.toBytes());
        return file.toBytes();
    }

    private void writeTrack(AnimationTrack track, AlamoChunk chunk) {
        AlamoMiniChunks boneInfo = boneInfo(chunk);
        AlamoMiniChunks.Mini name = boneInfo.get(MINI_BONE_NAME);
        if (!track.getBoneName().equals(name != null ? name.getString() : "")) {
            boneInfo.put(MINI_BONE_NAME, AlamoMiniChunks.bytesOf(track.getBoneName()));
        }
        AlamoMiniChunks.Mini index = boneInfo.get(MINI_BONE_INDEX);
        if (track.getBoneIndex() != (index != null ? index.getInt(0) : -1)) {
            boneInfo.put(MINI_BONE_INDEX, AlamoMiniChunks.bytesOf(track.getBoneIndex()));
        }

        writeChannel(Kind.TRANSLATION, track.getTranslation(), chunk, boneInfo);
        writeChannel(Kind.SCALE, track.getScale(), chunk, boneInfo);
        writeChannel(Kind.ROTATION, track.getRotation(), chunk, boneInfo);
        writeBits(track.getVisibility(), chunk, CHUNK_VISIBILITY);
        writeBits(track.getStepKeys(), chunk, CHUNK_STEP_KEYS);

        AlamoChunk infoChunk = chunk.getChild(CHUNK_BONE_INFO);
        if (infoChunk != null) infoChunk.setData(boneInfo.toBytes());
    }

    private static void writeBits(FrameBits bits, AlamoChunk bone, int id) {
        AlamoChunk chunk = bone.getChild(id);
        if (!bits.isPresent()) {
            bone.getChildren().remove(chunk);
        } else if (chunk == null) {
            insert(bone, AlamoChunk.ofData(id, bits.getBits()));
        } else {
            chunk.setData(bits.getBits());
        }
    }

    /**
     * Adds a chunk to a bone. The chunks of a bone are sorted by id.
     */
    private static void insert(AlamoChunk bone, AlamoChunk chunk) {
        int position = 0;
        while (position < bone.getChildren().size() && bone.getChildren().get(position).getId() < chunk.getId()) {
            position++;
        }
        bone.getChildren().add(position, chunk);
    }

    private void writeChannel(Kind kind, AnimationChannel channel, AlamoChunk bone, AlamoMiniChunks boneInfo) {
        Words words = findWords(kind, root, info, bone, boneInfo);
        if (!channel.isAnimated()) {
            boolean wasAnimated = words.isPresent() && animation.getFrameCount() > 0;
            if (wasAnimated) removeWords(kind, bone, boneInfo);
            if (wasAnimated || !Arrays.equals(channel.get(0), staticValue(kind, bone, boneInfo))) {
                writeStaticValue(kind, channel.get(0), bone, boneInfo);
            }
            return;
        }

        boolean isNew = !words.isPresent();
        if (isNew) words = addWords(kind, bone, boneInfo);
        if (kind == Kind.ROTATION) {
            writeRotations(channel, words, isNew);
        } else {
            writeVectors(kind, channel, words, boneInfo, isNew);
        }
    }

    // ------------
    // Structure --
    // ------------

    /**
     * Makes room for a value per frame.
     */
    private Words addWords(Kind kind, AlamoChunk bone, AlamoMiniChunks boneInfo) {
        int frameCount = animation.getFrameCount();
        if (!isSharedLayout(info)) {
            bone.getChildren().remove(bone.getChild(kind.trackChunk));
            AlamoChunk track = AlamoChunk.ofData(kind.trackChunk, new byte[frameCount * kind.components * 2]);
            insert(bone, track);
            return new Words(track, 0, kind.components);
        }

        // Every frame of the shared block gets the words of one more bone at its end
        AlamoChunk block = root.getChild(kind.blockChunk);
        int oldStride = block != null ? intOf(info, kind.blockSizeMini) : 0;
        int newStride = oldStride + kind.components;
        byte[] data = new byte[frameCount * newStride * 2];
        if (block == null) {
            block = AlamoChunk.ofData(kind.blockChunk, data);
            // The rotations come last
            int rotations = root.getChildren().indexOf(root.getChild(CHUNK_ROTATION_BLOCK));
            root.getChildren().add(rotations < 0 ? root.getChildren().size() : rotations, block);
        } else {
            for (int frame = 0; frame < frameCount; frame++) {
                System.arraycopy(block.getData(), frame * oldStride * 2, data, frame * newStride * 2, oldStride * 2);
            }
            block.setData(data);
        }
        info.put(kind.blockSizeMini, AlamoMiniChunks.bytesOf(newStride));
        boneInfo.put(kind.wordMini, shortBytes(oldStride));
        return new Words(block, oldStride, newStride);
    }

    /**
     * Takes the value per frame from a bone. A shared block keeps the unused words, so that the other bones stay where
     * they are.
     */
    private void removeWords(Kind kind, AlamoChunk bone, AlamoMiniChunks boneInfo) {
        if (isSharedLayout(info)) {
            boneInfo.put(kind.wordMini, shortBytes(-1));
        } else {
            bone.getChildren().remove(bone.getChild(kind.trackChunk));
        }
    }

    private void writeStaticValue(Kind kind, float[] value, AlamoChunk bone, AlamoMiniChunks boneInfo) {
        if (kind != Kind.ROTATION) {
            boneInfo.put(kind.offsetMini, AlamoMiniChunks.bytesOf(value));
            return;
        }
        byte[] data = new byte[8];
        packRotation(value, ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN), 0);
        if (isSharedLayout(info)) {
            boneInfo.put(MINI_DEFAULT_ROTATION, data);
            return;
        }
        AlamoChunk track = bone.getChild(CHUNK_ROTATION);
        if (track != null) {
            track.setData(data);
        } else {
            insert(bone, AlamoChunk.ofData(CHUNK_ROTATION, data));
        }
    }

    // ---------
    // Values --
    // ---------

    private void writeRotations(AnimationChannel channel, Words words, boolean isNew) {
        ByteBuffer data = ByteBuffer.wrap(words.chunk().getData().clone()).order(ByteOrder.LITTLE_ENDIAN);
        boolean changed = false;
        for (int frame = 0; frame < animation.getFrameCount(); frame++) {
            float[] value = channel.get(frame);
            int offset = words.byteOffset(frame, 0);
            if (!isNew && Arrays.equals(value, readRotation(data, offset))) continue;
            packRotation(value, data, offset);
            changed = true;
        }
        if (changed) words.chunk().setData(data.array());
    }

    private static void packRotation(float[] value, ByteBuffer data, int offset) {
        for (int i = 0; i < 4; i++) {
            data.putShort(offset + i * 2, (short) Math.round(Math.clamp(value[i], -1, 1) * ROTATION_SCALE));
        }
    }

    private void writeVectors(Kind kind, AnimationChannel channel, Words words, AlamoMiniChunks boneInfo,
                              boolean isNew) {
        float[] offsets = vectorOf(boneInfo, kind.offsetMini, 0);
        float[] scales = vectorOf(boneInfo, kind.scaleMini, 0);
        ByteBuffer data = ByteBuffer.wrap(words.chunk().getData().clone()).order(ByteOrder.LITTLE_ENDIAN);
        boolean changed = false;
        boolean rangeChanged = false;
        for (int i = 0; i < 3; i++) {
            if (isNew || !fitsRange(channel, i, offsets[i], scales[i], data, words)) {
                float min = Float.MAX_VALUE;
                float max = -Float.MAX_VALUE;
                for (int frame = 0; frame < animation.getFrameCount(); frame++) {
                    min = Math.min(min, channel.get(frame, i));
                    max = Math.max(max, channel.get(frame, i));
                }
                offsets[i] = min;
                scales[i] = (max - min) / MAX_STEP;
                rangeChanged = true;
            }
            for (int frame = 0; frame < animation.getFrameCount(); frame++) {
                int position = words.byteOffset(frame, i);
                float value = channel.get(frame, i);
                int stored = data.getShort(position) & 0xFFFF;
                if (!isNew && offsets[i] + stored * scales[i] == value) continue;
                int step = scales[i] == 0 ? 0 : Math.round((value - offsets[i]) / scales[i]);
                data.putShort(position, (short) Math.clamp(step, 0, MAX_STEP));
                changed = true;
            }
        }
        if (changed) words.chunk().setData(data.array());
        if (rangeChanged) {
            boneInfo.put(kind.offsetMini, AlamoMiniChunks.bytesOf(offsets));
            boneInfo.put(kind.scaleMini, AlamoMiniChunks.bytesOf(scales));
        }
    }

    /**
     * Whether all changed values lie between the lowest and the highest value that can be stored.
     */
    private boolean fitsRange(AnimationChannel channel, int component, float offset, float scale, ByteBuffer data,
                              Words words) {
        float end = offset + MAX_STEP * scale;
        for (int frame = 0; frame < animation.getFrameCount(); frame++) {
            float value = channel.get(frame, component);
            int stored = data.getShort(words.byteOffset(frame, component)) & 0xFFFF;
            if (offset + stored * scale == value) continue;
            if (value < Math.min(offset, end) || value > Math.max(offset, end)) return false;
        }
        return true;
    }

    private static byte[] shortBytes(int value) {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) value).array();
    }
}
