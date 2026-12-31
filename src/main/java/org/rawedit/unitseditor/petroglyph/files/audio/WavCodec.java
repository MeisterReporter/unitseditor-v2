package org.rawedit.unitseditor.petroglyph.files.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Reads WAV files (PCM with 8 to 32 bits, float, Microsoft and IMA ADPCM) and writes 16-bit PCM, the format of all sounds
 * of the original games.
 */
public final class WavCodec {

    private static final int FORMAT_PCM = 1;
    private static final int FORMAT_MS_ADPCM = 2;
    private static final int FORMAT_FLOAT = 3;
    private static final int FORMAT_IMA_ADPCM = 0x11;
    private static final int FORMAT_EXTENSIBLE = 0xFFFE;

    private static final int[] IMA_INDEX = {-1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] IMA_STEPS = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97,
            107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
            876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428,
            4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350,
            22385, 24623, 27086, 29794, 32767
    };
    private static final int[] MS_ADAPTION = {
            230, 230, 230, 230, 307, 409, 512, 614, 768, 614, 512, 409, 307, 230, 230, 230
    };
    private static final int[] MS_COEFFICIENTS = {256, 0, 512, -256, 0, 0, 192, 64, 240, 0, 460, -208, 392, -232};

    private WavCodec() {
    }

    static boolean isWav(byte[] data) {
        return data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'A' && data[10] == 'V' && data[11] == 'E';
    }

    public static AudioFile read(byte[] data) throws IOException {
        if (!isWav(data)) {
            throw new IOException("Not a WAV file");
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int formatOffset = -1;
        int formatSize = 0;
        int dataOffset = -1;
        int dataSize = 0;
        long declaredFrames = -1;
        long position = 12;
        // Files of the game contain many foreign chunks, some with odd sizes that were not padded
        while (position + 8 <= data.length) {
            int offset = (int) position;
            int id = in.getInt(offset);
            long size = in.getInt(offset + 4) & 0xFFFFFFFFL;
            int available = (int) Math.min(size, data.length - offset - 8);
            if (id == 0x20746D66) { // "fmt "
                formatOffset = offset + 8;
                formatSize = available;
            } else if (id == 0x74636166 && available >= 4) { // "fact"
                declaredFrames = in.getInt(offset + 8) & 0xFFFFFFFFL;
            } else if (id == 0x61746164 && dataOffset < 0) { // "data"
                dataOffset = offset + 8;
                dataSize = available;
            }
            position += 8 + size + (size & 1);
        }
        if (formatOffset < 0 || formatSize < 14 || dataOffset < 0) {
            throw new IOException("The WAV file has no format or data chunk");
        }
        int format = in.getShort(formatOffset) & 0xFFFF;
        int channels = in.getShort(formatOffset + 2) & 0xFFFF;
        int sampleRate = in.getInt(formatOffset + 4);
        int bytesPerSecond = in.getInt(formatOffset + 8);
        int blockSize = in.getShort(formatOffset + 12) & 0xFFFF;
        int bits = formatSize >= 16 ? in.getShort(formatOffset + 14) & 0xFFFF : 8;
        if (format == FORMAT_EXTENSIBLE && formatSize >= 26) {
            format = in.getShort(formatOffset + 24) & 0xFFFF;
        }
        if (channels < 1 || channels > 8 || sampleRate < 1 || sampleRate > 384000) {
            throw new IOException("Implausible WAV format: %d channels, %d Hz".formatted(channels, sampleRate));
        }

        float[][] samples;
        String codec;
        switch (format) {
            case FORMAT_PCM -> {
                codec = "PCM " + bits + " bit";
                samples = readPcm(in, dataOffset, dataSize, channels, bits);
            }
            case FORMAT_FLOAT -> {
                codec = "Float " + bits + " bit";
                samples = readFloat(in, dataOffset, dataSize, channels, bits);
            }
            case FORMAT_IMA_ADPCM -> {
                codec = "IMA ADPCM";
                samples = trim(readIma(data, dataOffset, dataSize, channels, blockSize), declaredFrames);
            }
            case FORMAT_MS_ADPCM -> {
                codec = "MS ADPCM";
                samples = trim(readMs(in, formatOffset, formatSize, dataOffset, dataSize, channels, blockSize),
                        declaredFrames);
            }
            default -> throw new IOException("Unsupported WAV codec 0x%X".formatted(format));
        }
        boolean ready = format != FORMAT_FLOAT && (format != FORMAT_PCM || bits <= 16) && channels <= 2;
        return new AudioFile(AudioFile.Type.WAV, codec, bytesPerSecond * 8,
                new AudioData(sampleRate, samples), ready);
    }

    private static float[][] readPcm(ByteBuffer in, int offset, int size, int channels, int bits) throws IOException {
        int bytes = (bits + 7) / 8;
        if (bytes < 1 || bytes > 4) {
            throw new IOException("Unsupported PCM format with %d bits".formatted(bits));
        }
        int frames = size / (bytes * channels);
        float[][] samples = new float[channels][frames];
        for (int frame = 0; frame < frames; frame++) {
            for (int channel = 0; channel < channels; channel++, offset += bytes) {
                samples[channel][frame] = switch (bytes) {
                    case 1 -> ((in.get(offset) & 0xFF) - 128) / 128f;
                    case 2 -> in.getShort(offset) / 32768f;
                    case 3 -> ((in.get(offset + 2) << 16) | (in.getShort(offset) & 0xFFFF)) / 8388608f;
                    default -> in.getInt(offset) / 2147483648f;
                };
            }
        }
        return samples;
    }

    private static float[][] readFloat(ByteBuffer in, int offset, int size, int channels, int bits) throws IOException {
        if (bits != 32 && bits != 64) {
            throw new IOException("Unsupported float format with %d bits".formatted(bits));
        }
        int bytes = bits / 8;
        int frames = size / (bytes * channels);
        float[][] samples = new float[channels][frames];
        for (int frame = 0; frame < frames; frame++) {
            for (int channel = 0; channel < channels; channel++, offset += bytes) {
                float value = bits == 32 ? in.getFloat(offset) : (float) in.getDouble(offset);
                samples[channel][frame] = Float.isFinite(value) ? value : 0;
            }
        }
        return samples;
    }

    /**
     * Cuts off the padding of the last ADPCM block.
     */
    private static float[][] trim(float[][] samples, long frames) {
        if (frames <= 0 || frames >= samples[0].length) {
            return samples;
        }
        float[][] result = new float[samples.length][];
        for (int i = 0; i < samples.length; i++) {
            result[i] = Arrays.copyOf(samples[i], (int) frames);
        }
        return result;
    }

    private static float[][] readIma(byte[] data, int offset, int size, int channels, int blockSize)
            throws IOException {
        if (blockSize <= 4 * channels) {
            throw new IOException("Invalid ADPCM block size " + blockSize);
        }
        int framesPerBlock = (blockSize - 4 * channels) / (4 * channels) * 8 + 1;
        int blocks = (size + blockSize - 1) / blockSize;
        float[][] samples = new float[channels][blocks * framesPerBlock];
        int written = 0;
        for (int block = 0; block < blocks; block++) {
            int start = offset + block * blockSize;
            int length = Math.min(blockSize, offset + size - start);
            int groups = (length - 4 * channels) / (4 * channels);
            if (groups < 0) break;
            for (int channel = 0; channel < channels; channel++) {
                int header = start + channel * 4;
                int predictor = (short) ((data[header] & 0xFF) | data[header + 1] << 8);
                int index = Math.max(0, Math.min(88, data[header + 2] & 0xFF));
                float[] out = samples[channel];
                int target = written;
                out[target++] = predictor / 32768f;
                for (int group = 0; group < groups; group++) {
                    // Each channel in turn holds four bytes = eight samples
                    int source = start + 4 * channels + (group * channels + channel) * 4;
                    for (int i = 0; i < 8; i++) {
                        int nibble = data[source + i / 2] >> (i & 1) * 4 & 15;
                        int step = IMA_STEPS[index];
                        int difference = step >> 3;
                        if ((nibble & 1) != 0) difference += step >> 2;
                        if ((nibble & 2) != 0) difference += step >> 1;
                        if ((nibble & 4) != 0) difference += step;
                        predictor += (nibble & 8) != 0 ? -difference : difference;
                        predictor = Math.max(-32768, Math.min(32767, predictor));
                        index = Math.max(0, Math.min(88, index + IMA_INDEX[nibble & 7]));
                        out[target++] = predictor / 32768f;
                    }
                }
            }
            written += groups * 8 + 1;
        }
        return trim(samples, written);
    }

    private static float[][] readMs(ByteBuffer in, int formatOffset, int formatSize, int offset, int size, int channels,
                                    int blockSize) throws IOException {
        if (blockSize <= 7 * channels || channels > 2) {
            throw new IOException("Invalid ADPCM block size " + blockSize);
        }
        int[] coefficients = MS_COEFFICIENTS;
        if (formatSize >= 22) {
            int count = in.getShort(formatOffset + 20) & 0xFFFF;
            if (count > 0 && formatSize >= 22 + count * 4) {
                coefficients = new int[count * 2];
                for (int i = 0; i < coefficients.length; i++) {
                    coefficients[i] = in.getShort(formatOffset + 22 + i * 2);
                }
            }
        }
        int framesPerBlock = (blockSize - 7 * channels) * 2 / channels + 2;
        int blocks = (size + blockSize - 1) / blockSize;
        float[][] samples = new float[channels][blocks * framesPerBlock];
        int[] predictor = new int[channels];
        int[] delta = new int[channels];
        int[] last = new int[channels];
        int[] beforeLast = new int[channels];
        int written = 0;
        for (int block = 0; block < blocks; block++) {
            int position = offset + block * blockSize;
            int end = Math.min(position + blockSize, offset + size);
            if (end - position < 7 * channels) break;
            for (int c = 0; c < channels; c++) {
                predictor[c] = Math.min(in.get(position++) & 0xFF, coefficients.length / 2 - 1);
            }
            for (int c = 0; c < channels; c++, position += 2) {
                delta[c] = in.getShort(position);
            }
            for (int c = 0; c < channels; c++, position += 2) {
                last[c] = in.getShort(position);
            }
            for (int c = 0; c < channels; c++, position += 2) {
                beforeLast[c] = in.getShort(position);
            }
            for (int c = 0; c < channels; c++) {
                samples[c][written] = beforeLast[c] / 32768f;
                samples[c][written + 1] = last[c] / 32768f;
            }
            written += 2;
            int nibbles = (end - position) * 2 / channels * channels;
            for (int i = 0; i < nibbles; i++) {
                int c = i % channels;
                int nibble = in.get(position + i / 2) >> ((i & 1) == 0 ? 4 : 0) & 15;
                int signed = nibble >= 8 ? nibble - 16 : nibble;
                int value = (last[c] * coefficients[predictor[c] * 2]
                        + beforeLast[c] * coefficients[predictor[c] * 2 + 1]) / 256 + signed * delta[c];
                value = Math.max(-32768, Math.min(32767, value));
                beforeLast[c] = last[c];
                last[c] = value;
                delta[c] = Math.max(16, MS_ADAPTION[nibble] * delta[c] >> 8);
                samples[c][written + i / channels] = value / 32768f;
            }
            written += nibbles / channels;
        }
        return trim(samples, written);
    }

    /**
     * Writes 16-bit PCM.
     */
    public static byte[] write(AudioData audio) {
        int channels = audio.channelCount();
        int frames = audio.frameCount();
        int dataSize = Math.multiplyExact(Math.multiplyExact(frames, channels), 2);
        ByteBuffer out = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        out.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + dataSize);
        out.put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '}).putInt(16);
        out.putShort((short) FORMAT_PCM).putShort((short) channels);
        out.putInt(audio.sampleRate()).putInt(audio.sampleRate() * channels * 2);
        out.putShort((short) (channels * 2)).putShort((short) 16);
        out.put(new byte[]{'d', 'a', 't', 'a'}).putInt(dataSize);
        for (int frame = 0; frame < frames; frame++) {
            for (float[] channel : audio.channels()) {
                out.putShort(toShort(channel[frame]));
            }
        }
        return out.array();
    }

    static short toShort(float sample) {
        return (short) Math.max(-32768, Math.min(32767, Math.round(sample * 32768f)));
    }
}
