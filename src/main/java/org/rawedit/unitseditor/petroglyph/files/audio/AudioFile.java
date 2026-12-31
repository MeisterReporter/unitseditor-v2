package org.rawedit.unitseditor.petroglyph.files.audio;

import java.io.IOException;
import java.io.InputStream;

/**
 * A decoded sound file.
 *
 * @param type          the file type
 * @param codec         display name of the codec, e.g. "PCM 16 bit"
 * @param bitRate       average bit rate in bits per second
 * @param audio         the samples
 * @param readyForGame  whether the file can be used by the game as it is
 */
public record AudioFile(Type type, String codec, int bitRate, AudioData audio, boolean readyForGame) {

    public enum Type {
        WAV, MP3
    }

    /**
     * Reads a WAV or MP3 file; the type is detected by content.
     *
     * @throws IOException if the data is neither of them or damaged
     */
    public static AudioFile read(byte[] data) throws IOException {
        if (WavCodec.isWav(data)) {
            return WavCodec.read(data);
        }
        return Mp3Decoder.read(data);
    }

    public static AudioFile read(InputStream in) throws IOException {
        return read(in.readAllBytes());
    }
}
