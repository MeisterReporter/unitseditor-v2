package org.rawedit.unitseditor.petroglyph.files.audio;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Decodes MP3 files with JLayer, a decoder in pure Java.
 */
public final class Mp3Decoder {

    private Mp3Decoder() {
    }

    public static AudioFile read(byte[] data) throws IOException {
        int start = findFirstFrame(data);
        if (start < 0) {
            throw new IOException("Neither a WAV nor an MP3 file");
        }
        Bitstream stream = new Bitstream(new ByteArrayInputStream(data, start, data.length - start));
        try {
            Decoder decoder = new Decoder();
            float[][] samples = null;
            int frames = 0;
            int sampleRate = 0;
            Header header;
            while ((header = readFrame(stream)) != null) {
                SampleBuffer buffer;
                try {
                    buffer = (SampleBuffer) decoder.decodeFrame(header, stream);
                } catch (DecoderException | ArrayIndexOutOfBoundsException e) {
                    stream.closeFrame(); // skip damaged frames like players do
                    continue;
                }
                int channels = buffer.getChannelCount();
                if (samples == null) {
                    sampleRate = buffer.getSampleFrequency();
                    samples = new float[channels][Math.max(data.length / 100, 1152) * 4];
                }
                int count = buffer.getBufferLength() / channels;
                if (frames + count > samples[0].length) {
                    for (int i = 0; i < samples.length; i++) {
                        samples[i] = Arrays.copyOf(samples[i], samples[i].length * 2);
                    }
                }
                short[] values = buffer.getBuffer();
                for (int channel = 0; channel < samples.length; channel++) {
                    int source = Math.min(channel, channels - 1);
                    for (int i = 0; i < count; i++) {
                        samples[channel][frames + i] = values[i * channels + source] / 32768f;
                    }
                }
                frames += count;
                stream.closeFrame();
            }
            if (samples == null) {
                throw new IOException("The MP3 file contains no sound");
            }
            for (int i = 0; i < samples.length; i++) {
                samples[i] = Arrays.copyOf(samples[i], frames);
            }
            AudioData audio = new AudioData(sampleRate, samples);
            int bitRate = (int) ((data.length - start) * 8 / audio.duration());
            return new AudioFile(AudioFile.Type.MP3, "MP3", bitRate, audio, true);
        } finally {
            try {
                stream.close();
            } catch (BitstreamException ignored) {
                // Only memory is read
            }
        }
    }

    private static Header readFrame(Bitstream stream) {
        try {
            return stream.readFrame();
        } catch (BitstreamException e) {
            return null; // damaged or foreign data at the end, e.g. a tag
        }
    }

    /**
     * The offset of the first of two consecutive frame headers behind an ID3 tag, -1 if there is none.
     */
    private static int findFirstFrame(byte[] data) {
        int position = 0;
        if (data.length > 10 && data[0] == 'I' && data[1] == 'D' && data[2] == '3') {
            position = 10 + ((data[6] & 0x7F) << 21 | (data[7] & 0x7F) << 14 | (data[8] & 0x7F) << 7 | data[9] & 0x7F);
        }
        int limit = Math.min(data.length - 4, position + 64 * 1024);
        for (; position < limit; position++) {
            int length = frameLength(data, position);
            if (length > 0 && (position + length + 4 > data.length || frameLength(data, position + length) > 0)) {
                return position;
            }
        }
        return -1;
    }

    /**
     * The length of the Layer III frame at a position, 0 if there is no valid header.
     */
    private static int frameLength(byte[] data, int position) {
        if ((data[position] & 0xFF) != 0xFF || (data[position + 1] & 0xE0) != 0xE0) {
            return 0;
        }
        int version = data[position + 1] >> 3 & 3; // 0 = 2.5, 2 = 2, 3 = 1
        int layer = data[position + 1] >> 1 & 3;
        int bitRate = data[position + 2] >> 4 & 15;
        int rate = data[position + 2] >> 2 & 3;
        if (version == 1 || layer != 1 || bitRate == 0 || bitRate == 15 || rate == 3) {
            return 0;
        }
        int[] rates = version == 3
                ? new int[]{0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320}
                : new int[]{0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
        int sampleRate = new int[]{44100, 48000, 32000}[rate] >> (version == 3 ? 0 : version == 2 ? 1 : 2);
        int padding = data[position + 2] >> 1 & 1;
        return (version == 3 ? 144 : 72) * rates[bitRate] * 1000 / sampleRate + padding;
    }
}
