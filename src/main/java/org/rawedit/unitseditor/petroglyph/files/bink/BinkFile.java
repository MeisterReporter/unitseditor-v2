package org.rawedit.unitseditor.petroglyph.files.bink;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * The container of a Bink 1 movie ({@code .bik}, RAD Game Tools): header, frame index and packets.
 * <p>
 * Ported from <i>EaW Advanced</i>; the format is described in its {@code documentation/assets/bink/BinkFormat.md}. The
 * whole index is checked once while parsing, so that the packet accessors cannot fail later.
 */
public final class BinkFile {

    private static final int FLAG_ALPHA = 0x00100000;
    private static final int MAXIMUM_WIDTH = 7680;
    private static final int MAXIMUM_HEIGHT = 4800;
    private static final int MAXIMUM_AUDIO_TRACKS = 256;

    /**
     * One audio track of the header.
     *
     * @param id                  track identifier
     * @param sampleRate          samples per second
     * @param flags               0x4000 16 bit, 0x2000 stereo, 0x1000 DCT
     * @param maximumDecodedBytes largest decoded size of a packet, 0 if not given
     */
    public record AudioTrack(int id, int sampleRate, int flags, long maximumDecodedBytes) {

        public int channels() {
            return (flags & 0x2000) != 0 ? 2 : 1;
        }

        public boolean usesDct() {
            return (flags & 0x1000) != 0;
        }
    }

    /**
     * A range of bytes inside {@link #data()}.
     */
    public record Packet(int offset, int size) {
    }

    private final byte[] data;
    private char revision;
    private int width;
    private int height;
    private int rateNumerator;
    private int rateDenominator;
    private int flags;
    private AudioTrack[] audioTracks;

    private int[] frameOffsets;
    private int[] frameSizes;
    private int[] videoOffsets;
    private boolean[] keyFrames;

    private BinkFile(byte[] data) {
        this.data = data;
    }

    /**
     * Parses the header and the frame index. The bytes are not copied.
     *
     * @throws IOException if the data is no Bink 1 movie or damaged
     */
    public static BinkFile parse(byte[] data) throws IOException {
        if (data.length < 44) {
            throw new IOException("Not a Bink file: too short");
        }
        if (data[0] == 'K' && data[1] == 'B' && data[2] == '2') {
            throw new IOException("Bink 2 (KB2) is not supported, only Bink 1");
        }
        if (data[0] != 'B' || data[1] != 'I' || data[2] != 'K') {
            throw new IOException("Not a Bink file: the signature is not BIK");
        }
        BinkFile file = new BinkFile(data);
        file.revision = (char) (data[3] & 0xFF);
        if (file.revision != 'b' && (file.revision < 'f' || file.revision > 'k')) {
            throw new IOException("Unsupported Bink 1 revision '" + file.revision + "'");
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        long declaredSize = (in.getInt(4) & 0xFFFFFFFFL) + 8;
        int frameCount = in.getInt(8);
        file.width = in.getInt(20);
        file.height = in.getInt(24);
        file.rateNumerator = in.getInt(28);
        file.rateDenominator = in.getInt(32);
        file.flags = in.getInt(36);
        int trackCount = in.getInt(40);
        if (file.width <= 0 || file.height <= 0 || file.width > MAXIMUM_WIDTH || file.height > MAXIMUM_HEIGHT) {
            throw new IOException("Implausible Bink size %dx%d".formatted(file.width, file.height));
        }
        if (file.rateNumerator <= 0 || file.rateDenominator <= 0) {
            throw new IOException("The Bink header declares no frame rate");
        }
        if (frameCount <= 0 || frameCount > data.length / 4) {
            throw new IOException("Implausible Bink frame count " + frameCount);
        }
        if (trackCount < 0 || trackCount > MAXIMUM_AUDIO_TRACKS) {
            throw new IOException("Implausible Bink audio track count " + trackCount);
        }
        int cursor = file.revision == 'k' ? 48 : 44;
        if (data.length < cursor + trackCount * 12L + frameCount * 4L) {
            throw new IOException("Truncated Bink header");
        }

        // All maximum sizes, then all rates and flags, then all identifiers
        file.audioTracks = new AudioTrack[trackCount];
        for (int i = 0; i < trackCount; i++) {
            file.audioTracks[i] = new AudioTrack(
                    in.getInt(cursor + trackCount * 8 + i * 4),
                    in.getShort(cursor + trackCount * 4 + i * 4) & 0xFFFF,
                    in.getShort(cursor + trackCount * 4 + i * 4 + 2) & 0xFFFF,
                    in.getInt(cursor + i * 4) & 0xFFFFFFFFL
            );
        }
        cursor += trackCount * 12;

        file.readFrameIndex(in, cursor, frameCount, (int) Math.min(declaredSize, data.length));
        return file;
    }

    /**
     * One offset per frame with the key frame flag in bit 0. A frame ends where the next one begins.
     */
    private void readFrameIndex(ByteBuffer in, int cursor, int frameCount, int fileEnd) throws IOException {
        frameOffsets = new int[frameCount];
        frameSizes = new int[frameCount];
        videoOffsets = new int[frameCount];
        keyFrames = new boolean[frameCount];
        for (int frame = 0; frame < frameCount; frame++) {
            int current = in.getInt(cursor + frame * 4);
            int next = frame + 1 < frameCount ? in.getInt(cursor + frame * 4 + 4) : fileEnd;
            int begin = current & ~1;
            int end = next & ~1;
            if (begin < 0 || end < begin || end > data.length) {
                throw new IOException("Bink frame %d has an invalid range %d..%d".formatted(frame, begin, end));
            }
            frameOffsets[frame] = begin;
            frameSizes[frame] = end - begin;
            keyFrames[frame] = (current & 1) != 0;

            // One size-prefixed audio packet per track, the rest is the video packet
            int offset = begin;
            for (int track = 0; track < audioTracks.length; track++) {
                if (end - offset < 4) {
                    throw new IOException("Bink frame %d: no size of audio packet %d".formatted(frame, track));
                }
                int size = in.getInt(offset);
                offset += 4;
                if (size < 0 || size > end - offset) {
                    throw new IOException("Bink frame %d: audio packet %d is longer than its frame"
                            .formatted(frame, track));
                }
                offset += size;
            }
            videoOffsets[frame] = offset;
        }
    }

    public Packet videoPacket(int frame) {
        return new Packet(videoOffsets[frame], frameOffsets[frame] + frameSizes[frame] - videoOffsets[frame]);
    }

    /**
     * The audio packet of a track including its leading 32-bit decoded size; empty if the frame has no audio.
     */
    public Packet audioPacket(int frame, int track) {
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int cursor = frameOffsets[frame];
        for (int i = 0; ; i++) {
            int size = in.getInt(cursor);
            cursor += 4;
            if (i == track) {
                return new Packet(cursor, size);
            }
            cursor += size;
        }
    }

    /**
     * The last key frame at or before the given frame, 0 if there is none.
     */
    public int keyFrameAtOrBefore(int frame) {
        for (int i = frame; i >= 0; i--) {
            if (keyFrames[i]) {
                return i;
            }
        }
        return 0;
    }

    public byte[] data() {
        return data;
    }

    public char revision() {
        return revision;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int frameCount() {
        return frameOffsets.length;
    }

    public double framesPerSecond() {
        return (double) rateNumerator / rateDenominator;
    }

    /**
     * Length of the movie in seconds.
     */
    public double duration() {
        return frameCount() / framesPerSecond();
    }

    public boolean hasAlpha() {
        return (flags & FLAG_ALPHA) != 0;
    }

    public List<AudioTrack> audioTracks() {
        return List.of(audioTracks);
    }
}
