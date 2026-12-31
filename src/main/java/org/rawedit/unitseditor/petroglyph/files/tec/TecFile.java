package org.rawedit.unitseditor.petroglyph.files.tec;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A camera path ({@code .tec}) of the cinematics: the tracks of the camera, its look-at point, the field of view, the
 * roll and the camera shake, each a list of keys over time.
 * <p>
 * The format is an Alamo chunk file; everything unknown is kept, an unchanged file is written byte by byte as it was.
 */
public final class TecFile {

    /** Steps per second of all times. */
    public static final int STEPS_PER_SECOND = 30;

    private static final int CONTAINER = 0x80000000;

    /**
     * The tracks with a known meaning.
     */
    public enum Track {
        CAMERA(0, 4), TARGET(1, 4), FIELD_OF_VIEW(2, 5), ROLL(3, 5), SHAKE(6, 7);

        private final int chunk;
        private final int keyChunk;

        Track(int chunk, int keyChunk) {
            this.chunk = chunk;
            this.keyChunk = keyChunk;
        }

        /**
         * Whether the keys are points in space.
         */
        public boolean isSpatial() {
            return this == CAMERA || this == TARGET;
        }
    }

    /**
     * A top-level chunk: a track with its keys or raw data of unknown use.
     */
    private static final class Section {
        final int chunk;
        final boolean container;
        final List<TecKey> keys;
        final byte[] data;

        Section(int chunk, boolean container, List<TecKey> keys, byte[] data) {
            this.chunk = chunk;
            this.container = container;
            this.keys = keys;
            this.data = data;
        }
    }

    private final List<Section> sections = new ArrayList<>();
    private final Map<Track, List<TecKey>> tracks = new EnumMap<>(Track.class);

    private TecFile() {
    }

    /**
     * @throws IOException if the data is no camera path or damaged
     */
    public static TecFile read(byte[] data) throws IOException {
        TecFile file = new TecFile();
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        while (in.hasRemaining()) {
            int[] header = chunk(in);
            byte[] content = new byte[header[1]];
            in.get(content);
            Track track = null;
            for (Track candidate : Track.values()) {
                if (candidate.chunk == header[0] && !file.tracks.containsKey(candidate)) {
                    track = candidate;
                }
            }
            boolean container = header[2] != 0;
            List<TecKey> keys = track != null && (container || content.length == 0) ? readKeys(content, track) : null;
            file.sections.add(new Section(header[0], container, keys, content));
            if (keys != null) {
                file.tracks.put(track, keys);
            }
        }
        if (!file.tracks.containsKey(Track.CAMERA)) {
            throw new IOException("The file has no camera track");
        }
        for (Track track : Track.values()) {
            file.tracks.computeIfAbsent(track, missing -> {
                List<TecKey> keys = new ArrayList<>();
                file.sections.add(new Section(missing.chunk, true, keys, null));
                return keys;
            });
        }
        return file;
    }

    public static TecFile read(InputStream in) throws IOException {
        return read(in.readAllBytes());
    }

    /**
     * Reads a chunk header: number, size, container flag.
     */
    private static int[] chunk(ByteBuffer in) throws IOException {
        if (in.remaining() < 8) {
            throw new IOException("A chunk header is truncated");
        }
        int id = in.getInt();
        int size = in.getInt();
        if ((size & ~CONTAINER) > in.remaining()) {
            throw new IOException("Chunk %d is longer than its parent".formatted(id));
        }
        return new int[]{id, size & ~CONTAINER, size & CONTAINER};
    }

    /**
     * The keys of a track, null if it contains anything else (it is kept as raw data then).
     */
    private static List<TecKey> readKeys(byte[] content, Track track) throws IOException {
        List<TecKey> keys = new ArrayList<>();
        ByteBuffer in = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
        while (in.hasRemaining()) {
            int[] header = chunk(in);
            if (header[0] != track.keyChunk || header[2] != 0) {
                return null;
            }
            TecKey key = new TecKey(header[0]);
            int end = in.position() + header[1];
            while (in.position() < end) {
                if (end - in.position() < 2) {
                    throw new IOException("A key is truncated");
                }
                int id = in.get() & 0xFF;
                int size = in.get() & 0xFF;
                if (size > end - in.position()) {
                    throw new IOException("Field %d is longer than its key".formatted(id));
                }
                byte[] value = new byte[size];
                in.get(value);
                key.add(id, value);
            }
            keys.add(key);
        }
        return keys;
    }

    public byte[] write() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Section section : sections) {
            if (section.keys == null) {
                writeChunk(out, section.chunk, section.container, section.data);
                continue;
            }
            if (section.data == null && section.keys.isEmpty()) {
                continue; // a missing track that is still empty
            }
            ByteArrayOutputStream content = new ByteArrayOutputStream();
            for (TecKey key : section.keys) {
                ByteArrayOutputStream fields = new ByteArrayOutputStream();
                for (int i = 0; i < key.fieldCount(); i++) {
                    fields.write(key.fieldId(i));
                    fields.write(key.fieldData(i).length);
                    fields.writeBytes(key.fieldData(i));
                }
                writeChunk(content, key.chunk(), false, fields.toByteArray());
            }
            // The original files store empty tracks without the container flag
            boolean container = !section.keys.isEmpty()
                    || section.container && section.data != null && section.data.length == 0;
            writeChunk(out, section.chunk, container, content.toByteArray());
        }
        return out.toByteArray();
    }

    private static void writeChunk(ByteArrayOutputStream out, int id, boolean container, byte[] data) {
        ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(id).putInt(data.length | (container ? CONTAINER : 0));
        out.writeBytes(header.array());
        out.writeBytes(data);
    }

    /**
     * An independent copy, used for undo.
     */
    public TecFile copy() {
        TecFile copy = new TecFile();
        for (Section section : sections) {
            List<TecKey> keys = null;
            if (section.keys != null) {
                keys = new ArrayList<>();
                for (TecKey key : section.keys) {
                    keys.add(key.copy());
                }
                for (var entry : tracks.entrySet()) {
                    if (entry.getValue() == section.keys) {
                        copy.tracks.put(entry.getKey(), keys);
                    }
                }
            }
            copy.sections.add(new Section(section.chunk, section.container, keys, section.data));
        }
        return copy;
    }

    /**
     * The keys of a track, which can be changed directly.
     */
    public List<TecKey> keys(Track track) {
        return tracks.computeIfAbsent(track, missing -> new ArrayList<>());
    }

    /**
     * Creates a key with the fields and defaults of the original files. It is not added to the track yet.
     */
    public static TecKey createKey(Track track, int time) {
        TecKey key = new TecKey(track.keyChunk);
        key.setInt(TecKey.TIME, time);
        if (track.isSpatial()) {
            key.setFloat(TecKey.POSITION, 0, 0);
            key.setFloat(TecKey.VECTOR, 0, 0);
            key.setFloat(TecKey.OFFSET, 0, 0);
            key.setInt(TecKey.MODE, TecKey.Mode.SPLINE.ordinal());
            key.setInt(TecKey.OBJECT, -1);
            key.setInt(TecKey.INDEX, 0);
            key.setFloat(TecKey.TENSION, 0, 0.5f);
            key.setFloat(TecKey.CONTINUITY, 0, 0);
            key.setFloat(TecKey.BIAS, 0, 0);
            key.setFloat(TecKey.EASE_OUT, 0, 0);
            key.setFloat(TecKey.EASE_IN, 0, 0);
            key.setInt(TecKey.ORBIT_PERIOD, 300);
            key.setBoolean(TecKey.ORBIT_REVERSE, false);
        } else if (track == Track.SHAKE) {
            key.setFloat(TecKey.SHAKE_A, 0, 0);
            key.setFloat(TecKey.SHAKE_B, 0, 100);
            key.setFloat(TecKey.SHAKE_C, 0, 10);
            key.setFloat(TecKey.SHAKE_D, 0, 10);
            key.setFloat(TecKey.EASE_IN, 0, 0);
            key.setFloat(TecKey.EASE_OUT, 0, 0);
        } else {
            key.setInt(TecKey.MODE, TecKey.Mode.ARC.ordinal());
            key.setFloat(TecKey.VALUE, 0, track == Track.FIELD_OF_VIEW ? 55 : 0);
            key.setFloat(TecKey.EASE_OUT, 0, 0);
            key.setFloat(TecKey.EASE_IN, 0, 0);
        }
        return key;
    }

    /**
     * The game expects the keys of every track in the order of their times.
     */
    public void sortByTime(Track track) {
        keys(track).sort(Comparator.comparingInt(TecKey::time));
    }

    /**
     * The time of the last camera key in steps.
     */
    public int duration() {
        int duration = 0;
        for (TecKey key : keys(Track.CAMERA)) {
            duration = Math.max(duration, key.time());
        }
        return duration;
    }
}
