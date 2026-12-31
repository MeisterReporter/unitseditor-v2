package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoMiniChunks;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Reads Alamo animations (.ala) in both layouts: the one of Empire at War, where every bone has its own tracks, and the
 * one of Forces of Corruption, where the bones share blocks of values.
 */
public final class AlamoAnimationParser {

    static final int CHUNK_ANIMATION = 0x1000;
    static final int CHUNK_INFO = 0x1001;
    static final int CHUNK_BONE = 0x1002;
    static final int CHUNK_BONE_INFO = 0x1003;
    static final int CHUNK_TRANSLATION = 0x1004;
    static final int CHUNK_SCALE = 0x1005;
    static final int CHUNK_ROTATION = 0x1006;
    static final int CHUNK_VISIBILITY = 0x1007;
    static final int CHUNK_STEP_KEYS = 0x1008;
    static final int CHUNK_ROTATION_BLOCK = 0x1009;
    static final int CHUNK_TRANSLATION_BLOCK = 0x100A;
    static final int CHUNK_SCALE_BLOCK = 0x100B;

    static final int MINI_FRAME_COUNT = 0x01;
    static final int MINI_FRAME_RATE = 0x02;
    static final int MINI_ROTATION_BLOCK_SIZE = 0x0B;
    static final int MINI_TRANSLATION_BLOCK_SIZE = 0x0C;
    static final int MINI_SCALE_BLOCK_SIZE = 0x0D;
    static final int MINI_BONE_NAME = 0x04;
    static final int MINI_BONE_INDEX = 0x05;
    static final int MINI_TRANSLATION_OFFSET = 0x06;
    static final int MINI_TRANSLATION_SCALE = 0x07;
    static final int MINI_SCALE_OFFSET = 0x08;
    static final int MINI_SCALE_SCALE = 0x09;
    static final int MINI_TRANSLATION_WORD = 0x0E;
    static final int MINI_SCALE_WORD = 0x0F;
    static final int MINI_ROTATION_WORD = 0x10;
    static final int MINI_DEFAULT_ROTATION = 0x11;

    static final float ROTATION_SCALE = 32767.0f;

    /**
     * The kinds of values a bone can have, with the places they are stored in.
     */
    enum Kind {
        TRANSLATION(3, CHUNK_TRANSLATION, CHUNK_TRANSLATION_BLOCK, MINI_TRANSLATION_BLOCK_SIZE, MINI_TRANSLATION_WORD,
                MINI_TRANSLATION_OFFSET, MINI_TRANSLATION_SCALE),
        ROTATION(4, CHUNK_ROTATION, CHUNK_ROTATION_BLOCK, MINI_ROTATION_BLOCK_SIZE, MINI_ROTATION_WORD, -1, -1),
        SCALE(3, CHUNK_SCALE, CHUNK_SCALE_BLOCK, MINI_SCALE_BLOCK_SIZE, MINI_SCALE_WORD,
                MINI_SCALE_OFFSET, MINI_SCALE_SCALE);

        final int components;
        final int trackChunk;
        final int blockChunk;
        final int blockSizeMini;
        final int wordMini;
        final int offsetMini;
        final int scaleMini;

        Kind(int components, int trackChunk, int blockChunk, int blockSizeMini, int wordMini, int offsetMini,
             int scaleMini) {
            this.components = components;
            this.trackChunk = trackChunk;
            this.blockChunk = blockChunk;
            this.blockSizeMini = blockSizeMini;
            this.wordMini = wordMini;
            this.offsetMini = offsetMini;
            this.scaleMini = scaleMini;
        }
    }

    /**
     * Where the packed values of a bone lie.
     *
     * @param chunk  the chunk that holds the words, or null if the bone has no value per frame
     * @param first  index of the first word
     * @param stride words from one frame to the next
     */
    record Words(AlamoChunk chunk, int first, int stride) {

        static final Words NONE = new Words(null, 0, 0);

        boolean isPresent() {
            return chunk != null;
        }

        int byteOffset(int frame, int component) {
            return (first + frame * stride + component) * 2;
        }
    }

    private AlamoAnimationParser() {
    }

    /**
     * Whether the bytes are an animation.
     */
    public static boolean isAnimation(byte[] bytes) {
        return bytes.length >= 8 && ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(0) == CHUNK_ANIMATION;
    }

    /**
     * Reads an animation and closes the stream.
     */
    public static AlamoAnimation parse(InputStream in) throws IOException {
        try (in) {
            return parse(in.readAllBytes());
        }
    }

    /**
     * Reads an animation.
     *
     * @throws IOException if the bytes are no animation or the file is damaged
     */
    public static AlamoAnimation parse(byte[] bytes) throws IOException {
        AlamoChunkFile chunks = AlamoChunkFile.parse(bytes);
        AlamoChunk root = chunks.getRoot(CHUNK_ANIMATION);
        if (root == null) throw new IOException("This is not an animation");
        AlamoChunk infoChunk = root.getChild(CHUNK_INFO);
        if (infoChunk == null) throw new IOException("The animation has no info chunk");

        AlamoMiniChunks info = AlamoMiniChunks.parse(infoChunk.getData());
        AlamoMiniChunks.Mini rate = info.get(MINI_FRAME_RATE);
        AlamoAnimation animation = new AlamoAnimation(chunks, Math.max(0, intOf(info, MINI_FRAME_COUNT)),
                rate != null ? rate.getFloat(0) : 30, isSharedLayout(info));
        if (animation.getFrameCount() > 1_000_000) throw new IOException("The animation has too many frames");
        for (AlamoChunk bone : root.getChildren(CHUNK_BONE)) {
            animation.getTracks().add(readTrack(animation, root, info, bone));
        }
        return animation;
    }

    static boolean isSharedLayout(AlamoMiniChunks info) {
        return info.get(MINI_ROTATION_BLOCK_SIZE) != null;
    }

    private static AnimationTrack readTrack(AlamoAnimation animation, AlamoChunk root, AlamoMiniChunks info,
                                            AlamoChunk chunk) throws IOException {
        AlamoMiniChunks boneInfo = boneInfo(chunk);
        AlamoMiniChunks.Mini name = boneInfo.get(MINI_BONE_NAME);
        AlamoMiniChunks.Mini index = boneInfo.get(MINI_BONE_INDEX);
        return new AnimationTrack(chunk,
                name != null ? name.getString() : "",
                index != null ? index.getInt(0) : -1,
                readChannel(Kind.TRANSLATION, animation.getFrameCount(), root, info, chunk, boneInfo),
                readChannel(Kind.ROTATION, animation.getFrameCount(), root, info, chunk, boneInfo),
                readChannel(Kind.SCALE, animation.getFrameCount(), root, info, chunk, boneInfo),
                new FrameBits(dataOf(chunk, CHUNK_VISIBILITY), true),
                new FrameBits(dataOf(chunk, CHUNK_STEP_KEYS), false));
    }

    static AlamoMiniChunks boneInfo(AlamoChunk bone) {
        AlamoChunk info = bone.getChild(CHUNK_BONE_INFO);
        return AlamoMiniChunks.parse(info != null ? info.getData() : new byte[0]);
    }

    private static byte[] dataOf(AlamoChunk parent, int id) {
        AlamoChunk child = parent.getChild(id);
        return child != null ? child.getData() : null;
    }

    static int intOf(AlamoMiniChunks minis, int id) {
        AlamoMiniChunks.Mini mini = minis.get(id);
        return mini != null ? mini.getInt(0) : 0;
    }

    /**
     * Finds the packed values of a bone.
     */
    static Words findWords(Kind kind, AlamoChunk root, AlamoMiniChunks info, AlamoChunk bone,
                           AlamoMiniChunks boneInfo) {
        if (isSharedLayout(info)) {
            AlamoMiniChunks.Mini word = boneInfo.get(kind.wordMini);
            AlamoChunk block = root.getChild(kind.blockChunk);
            if (word == null || word.getData().length < 2 || block == null) return Words.NONE;
            int first = ByteBuffer.wrap(word.getData()).order(ByteOrder.LITTLE_ENDIAN).getShort(0);
            return first < 0 ? Words.NONE : new Words(block, first, intOf(info, kind.blockSizeMini));
        }
        AlamoChunk track = bone.getChild(kind.trackChunk);
        // A single rotation is one that never changes
        if (track == null || track.getData().length < kind.components * 2
                || kind == Kind.ROTATION && track.getData().length == 8) return Words.NONE;
        return new Words(track, 0, kind.components);
    }

    private static AnimationChannel readChannel(Kind kind, int frameCount, AlamoChunk root, AlamoMiniChunks info,
                                                AlamoChunk bone, AlamoMiniChunks boneInfo) throws IOException {
        Words words = findWords(kind, root, info, bone, boneInfo);
        if (!words.isPresent() || frameCount == 0) {
            return new AnimationChannel(kind.components, frameCount, staticValue(kind, bone, boneInfo), false);
        }
        long end = words.first() + (frameCount - 1L) * words.stride() + kind.components;
        if (words.stride() < 0 || end * 2 > words.chunk().getData().length) {
            throw new IOException("The animation has too few values for its frames");
        }
        ByteBuffer data = words.chunk().buffer();
        float[] values = new float[frameCount * kind.components];
        float[] offset = kind == Kind.ROTATION ? null : vectorOf(boneInfo, kind.offsetMini, 0);
        float[] scale = kind == Kind.ROTATION ? null : vectorOf(boneInfo, kind.scaleMini, 0);
        for (int frame = 0; frame < frameCount; frame++) {
            int target = frame * kind.components;
            if (kind == Kind.ROTATION) {
                System.arraycopy(readRotation(data, words.byteOffset(frame, 0)), 0, values, target, 4);
            } else {
                for (int i = 0; i < 3; i++) {
                    int packed = data.getShort(words.byteOffset(frame, i)) & 0xFFFF;
                    values[target + i] = offset[i] + packed * scale[i];
                }
            }
        }
        return new AnimationChannel(kind.components, frameCount, values, true);
    }

    /**
     * The value of a bone that has none per frame.
     */
    static float[] staticValue(Kind kind, AlamoChunk bone, AlamoMiniChunks boneInfo) {
        return switch (kind) {
            case TRANSLATION -> vectorOf(boneInfo, MINI_TRANSLATION_OFFSET, 0);
            case SCALE -> vectorOf(boneInfo, MINI_SCALE_OFFSET, 1);
            case ROTATION -> {
                AlamoMiniChunks.Mini mini = boneInfo.get(MINI_DEFAULT_ROTATION);
                byte[] track = dataOf(bone, CHUNK_ROTATION);
                byte[] data = track != null && track.length == 8 ? track : mini != null ? mini.getData() : null;
                yield data == null || data.length < 8 ? new float[]{0, 0, 0, 1}
                        : readRotation(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN), 0);
            }
        };
    }

    static float[] vectorOf(AlamoMiniChunks minis, int id, float fallback) {
        AlamoMiniChunks.Mini mini = minis.get(id);
        return mini != null && mini.getData().length >= 12
                ? new float[]{mini.getFloat(0), mini.getFloat(4), mini.getFloat(8)}
                : new float[]{fallback, fallback, fallback};
    }

    static float[] readRotation(ByteBuffer data, int offset) {
        float[] result = new float[4];
        float length = 0;
        for (int i = 0; i < 4; i++) {
            result[i] = data.getShort(offset + i * 2) / ROTATION_SCALE;
            length += result[i] * result[i];
        }
        if (length < 1.0e-8f) return new float[]{0, 0, 0, 1};
        length = (float) Math.sqrt(length);
        for (int i = 0; i < 4; i++) result[i] /= length;
        return result;
    }
}
