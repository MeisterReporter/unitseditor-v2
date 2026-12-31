package org.rawedit.unitseditor.petroglyph.files.bink;

import java.io.IOException;
import java.util.Arrays;

/**
 * Decodes one audio track of a Bink 1 movie into interleaved float samples in [-1, 1].
 * <p>
 * Bink audio is a transform codec: every packet holds blocks of quantised frequency coefficients coded in bands. A track
 * uses either a DCT per channel or an inverse real FFT over the interleaved channels. The first sixteenth of a block is
 * cross-faded with the end of the previous one, so packets must be decoded in order. Ported from <i>EaW Advanced</i>.
 */
public final class BinkAudioDecoder {

    /** Band edges in Hz; a track uses those below half its sample rate. */
    private static final int[] CRITICAL_FREQUENCIES = {
            100, 200, 300, 400, 510, 630, 770, 920, 1080, 1270, 1480, 1720, 2000, 2320, 2700, 3150, 3700, 4400, 5300,
            6400, 7700, 9500, 12000, 15500, 24500
    };

    /** Run lengths (x 8 coefficients) of a group with a common bit width. */
    private static final int[] RUN_LENGTHS = {2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 13, 14, 15, 16, 32, 64};

    private static final double QUANT_STEP = 0.15289164787221953823;

    private final int channels;
    private final int transformChannels;
    private final boolean useDct;
    private final boolean legacy;
    private final int frameLength;
    private final int overlapLength;
    private final int blockFrames;
    private final float root;
    private final int[] bands;
    private final float[] quantTable = new float[96];
    private final float[] quantizers = new float[25];

    private final float[] coefficients;
    /** One block per transform channel. */
    private final float[] transformed;
    /** The last samples of each transform channel's previous block. */
    private final float[] previous;
    private boolean first = true;

    // Complex FFT and its tables (twice the frame length for the DCT)
    private final float[] fftReal;
    private final float[] fftImaginary;
    private final float[] twiddleReal;
    private final float[] twiddleImaginary;
    private final int[] bitReverse;
    private final float[] rotationReal;
    private final float[] rotationImaginary;

    public BinkAudioDecoder(BinkFile.AudioTrack track, char revision) {
        int sampleRate = Math.max(track.sampleRate(), 1);
        channels = track.channels();
        useDct = track.usesDct();
        legacy = revision == 'b';
        int frameBits = sampleRate < 22050 ? 9 : sampleRate < 44100 ? 10 : 11;
        int effectiveRate = sampleRate;
        if (useDct) {
            transformChannels = channels;
        } else {
            // The FFT variant transforms the interleaved channels as one signal of twice the rate and length
            transformChannels = 1;
            effectiveRate *= channels;
            if (!legacy && channels == 2) {
                frameBits++;
            }
        }
        frameLength = 1 << frameBits;
        overlapLength = frameLength / 16;
        blockFrames = (frameLength - overlapLength) * transformChannels / channels;
        root = (float) ((useDct ? frameLength : 2.0) / (Math.sqrt(frameLength) * 32768.0));
        for (int i = 0; i < quantTable.length; i++) {
            quantTable[i] = (float) (Math.exp(i * QUANT_STEP) * root);
        }

        int halfRate = (effectiveRate + 1) / 2;
        int bandCount = 1;
        while (bandCount < 25 && halfRate > CRITICAL_FREQUENCIES[bandCount - 1]) {
            bandCount++;
        }
        bands = new int[bandCount + 1];
        bands[0] = 2;
        for (int band = 1; band < bandCount; band++) {
            bands[band] = (int) ((long) CRITICAL_FREQUENCIES[band - 1] * frameLength / halfRate) & ~1;
        }
        bands[bandCount] = frameLength;

        coefficients = new float[frameLength];
        transformed = new float[frameLength * transformChannels];
        previous = new float[overlapLength * transformChannels];

        int fftSize = useDct ? frameLength * 2 : frameLength;
        fftReal = new float[fftSize];
        fftImaginary = new float[fftSize];
        twiddleReal = new float[fftSize / 2];
        twiddleImaginary = new float[fftSize / 2];
        for (int i = 0; i < fftSize / 2; i++) {
            double angle = 2.0 * Math.PI * i / fftSize;
            twiddleReal[i] = (float) Math.cos(angle);
            twiddleImaginary[i] = (float) Math.sin(angle);
        }
        int fftBits = Integer.numberOfTrailingZeros(fftSize);
        bitReverse = new int[fftSize];
        for (int i = 0; i < fftSize; i++) {
            bitReverse[i] = Integer.reverse(i) >>> (32 - fftBits);
        }
        rotationReal = new float[useDct ? frameLength : 0];
        rotationImaginary = new float[useDct ? frameLength : 0];
        for (int i = 0; i < rotationReal.length; i++) {
            double angle = Math.PI * i / (2.0 * frameLength);
            rotationReal[i] = (float) Math.cos(angle);
            rotationImaginary[i] = (float) Math.sin(angle);
        }
    }

    /**
     * Decodes a packet as returned by {@link BinkFile#audioPacket(int, int)}.
     *
     * @return the interleaved samples, empty if the packet holds no audio
     *
     * @throws IOException if the packet is damaged
     */
    public float[] decodePacket(byte[] data, BinkFile.Packet packet) throws IOException {
        if (packet.size() < 4) {
            return new float[0];
        }
        int offset = packet.offset();
        int decodedBytes = (data[offset] & 0xFF) | (data[offset + 1] & 0xFF) << 8
                | (data[offset + 2] & 0xFF) << 16 | (data[offset + 3] & 0xFF) << 24;
        // The declared size counts 16-bit samples of all channels
        if (decodedBytes < 0 || decodedBytes > (1 << 28) || decodedBytes % (2 * channels) != 0) {
            throw new IOException("A Bink audio packet declares an invalid size of " + decodedBytes + " bytes");
        }
        float[] samples = new float[decodedBytes / 2];
        int written = 0;
        BinkBitReader reader = new BinkBitReader(data, offset + 4, packet.size() - 4);
        while (!reader.isAtEnd()) {
            decodeBlock(reader);
            if (reader.isOverrun()) {
                throw new IOException("A Bink audio packet ends inside a block");
            }
            int count = Math.min(blockFrames * channels, samples.length - written);
            if (useDct) {
                for (int i = 0; i < count; i++) {
                    samples[written + i] = transformed[(i % channels) * frameLength + i / channels];
                }
            } else {
                System.arraycopy(transformed, 0, samples, written, count);
            }
            written += count;
            reader.alignTo32Bits();
        }
        if (written < samples.length) {
            throw new IOException("A Bink audio packet declares %d samples but holds %d"
                    .formatted(samples.length, written));
        }
        return samples;
    }

    private void decodeBlock(BinkBitReader reader) {
        if (useDct) {
            reader.skip(2);
        }
        for (int channel = 0; channel < transformChannels; channel++) {
            readCoefficients(reader);
            if (useDct) {
                inverseDct(channel * frameLength);
            } else {
                inverseRealFft();
            }
        }
        // The weights of the cross-fade run over the interleaved samples of all transform channels
        float count = overlapLength * transformChannels;
        for (int channel = 0; channel < transformChannels; channel++) {
            int output = channel * frameLength;
            int last = channel * overlapLength;
            if (!first) {
                float weight = channel;
                for (int i = 0; i < overlapLength; i++, weight += transformChannels) {
                    transformed[output + i] =
                            (previous[last + i] * (count - weight) + transformed[output + i] * weight) / count;
                }
            }
            System.arraycopy(transformed, output + frameLength - overlapLength, previous, last, overlapLength);
        }
        first = false;
    }

    private static float readFloat(BinkBitReader reader) {
        int exponent = reader.read(5);
        float value = Math.scalb((float) reader.read(23), exponent - 23);
        return reader.readBit() ? -value : value;
    }

    private void readCoefficients(BinkBitReader reader) {
        Arrays.fill(coefficients, 0f);
        if (legacy) {
            coefficients[0] = Float.intBitsToFloat(reader.read(32)) * root;
            coefficients[1] = Float.intBitsToFloat(reader.read(32)) * root;
        } else {
            coefficients[0] = readFloat(reader) * root;
            coefficients[1] = readFloat(reader) * root;
        }
        for (int band = 0; band < bands.length - 1; band++) {
            quantizers[band] = quantTable[Math.min(reader.read(8), 95)];
        }
        int band = 0;
        float quantizer = quantizers[0];
        int index = 2;
        while (index < frameLength) {
            int end;
            if (legacy) {
                end = index + 16;
            } else if (reader.readBit()) {
                end = index + RUN_LENGTHS[reader.read(4)] * 8;
            } else {
                end = index + 8;
            }
            end = Math.min(end, frameLength);
            int width = reader.read(4);
            if (width == 0) {
                index = end;
                while (bands[band] < index) {
                    quantizer = quantizers[band++];
                }
                continue;
            }
            for (; index < end; index++) {
                if (bands[band] == index) {
                    quantizer = quantizers[band++];
                }
                int magnitude = reader.read(width);
                if (magnitude != 0) {
                    coefficients[index] = reader.applySign(magnitude) * quantizer;
                }
            }
        }
    }

    /**
     * DCT-III by a complex FFT of twice the length.
     */
    private void inverseDct(int output) {
        int size = frameLength * 2;
        fftReal[0] = coefficients[0] * 2f;
        fftImaginary[0] = 0f;
        fftReal[frameLength] = 0f;
        fftImaginary[frameLength] = 0f;
        for (int i = 1; i < frameLength; i++) {
            float real = coefficients[i] * rotationReal[i];
            float imaginary = coefficients[i] * rotationImaginary[i];
            fftReal[i] = real;
            fftImaginary[i] = imaginary;
            fftReal[size - i] = real;
            fftImaginary[size - i] = -imaginary;
        }
        inverseFft();
        float scale = 2f / size;
        for (int i = 0; i < frameLength; i++) {
            transformed[output + i] = fftReal[i] * scale;
        }
    }

    /**
     * The coefficients are the half spectrum: DC, Nyquist, then real and negated imaginary part of each bin.
     */
    private void inverseRealFft() {
        int half = frameLength / 2;
        fftReal[0] = coefficients[0];
        fftImaginary[0] = 0f;
        fftReal[half] = coefficients[1];
        fftImaginary[half] = 0f;
        for (int bin = 1; bin < half; bin++) {
            float real = coefficients[bin * 2];
            float imaginary = -coefficients[bin * 2 + 1];
            fftReal[bin] = real;
            fftImaginary[bin] = imaginary;
            fftReal[frameLength - bin] = real;
            fftImaginary[frameLength - bin] = -imaginary;
        }
        inverseFft();
        for (int i = 0; i < frameLength; i++) {
            transformed[i] = fftReal[i] * 0.5f;
        }
    }

    /**
     * Iterative radix-2, not normalised.
     */
    private void inverseFft() {
        int size = fftReal.length;
        float[] real = fftReal;
        float[] imaginary = fftImaginary;
        for (int i = 0; i < size; i++) {
            int reversed = bitReverse[i];
            if (i < reversed) {
                float swap = real[i];
                real[i] = real[reversed];
                real[reversed] = swap;
                swap = imaginary[i];
                imaginary[i] = imaginary[reversed];
                imaginary[reversed] = swap;
            }
        }
        for (int length = 2; length <= size; length <<= 1) {
            int half = length / 2;
            int step = size / length;
            for (int start = 0; start < size; start += length) {
                for (int offset = 0; offset < half; offset++) {
                    float tr = twiddleReal[offset * step];
                    float ti = twiddleImaginary[offset * step];
                    int even = start + offset;
                    int odd = even + half;
                    float oddReal = real[odd] * tr - imaginary[odd] * ti;
                    float oddImaginary = real[odd] * ti + imaginary[odd] * tr;
                    real[odd] = real[even] - oddReal;
                    imaginary[odd] = imaginary[even] - oddImaginary;
                    real[even] += oddReal;
                    imaginary[even] += oddImaginary;
                }
            }
        }
    }
}
