package org.rawedit.unitseditor.petroglyph.files.audio;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * The edit operations on sounds. All of them return new data and leave the source unchanged.
 */
public final class AudioEdits {

    private AudioEdits() {
    }

    private static AudioData map(AudioData audio, java.util.function.UnaryOperator<float[]> edit) {
        float[][] channels = new float[audio.channelCount()][];
        for (int i = 0; i < channels.length; i++) {
            channels[i] = edit.apply(audio.channels()[i]);
        }
        return new AudioData(audio.sampleRate(), channels);
    }

    /**
     * Keeps only the frames from {@code start} (inclusive) to {@code end} (exclusive).
     */
    public static AudioData trim(AudioData audio, int start, int end) {
        return map(audio, samples -> Arrays.copyOfRange(samples, start, end));
    }

    /**
     * Removes the frames from {@code start} (inclusive) to {@code end} (exclusive).
     */
    public static AudioData delete(AudioData audio, int start, int end) {
        return map(audio, samples -> {
            float[] result = Arrays.copyOf(samples, samples.length - (end - start));
            System.arraycopy(samples, end, result, start, samples.length - end);
            return result;
        });
    }

    /**
     * Changes the volume of a range by a factor.
     */
    public static AudioData gain(AudioData audio, int start, int end, float factor) {
        return map(audio, samples -> {
            float[] result = samples.clone();
            for (int i = start; i < end; i++) {
                result[i] *= factor;
            }
            return result;
        });
    }

    /**
     * Scales a range so that its loudest sample reaches the given level.
     *
     * @param decibels the wanted peak in dBFS, 0 is the maximum
     */
    public static AudioData normalize(AudioData audio, int start, int end, double decibels) {
        float peak = trim(audio, start, end).peak();
        if (peak == 0) {
            return audio;
        }
        return gain(audio, start, end, (float) (decibelsToFactor(decibels) / peak));
    }

    public static double decibelsToFactor(double decibels) {
        return Math.pow(10, decibels / 20);
    }

    /**
     * Fades a range linearly in or out.
     */
    public static AudioData fade(AudioData audio, int start, int end, boolean in) {
        return map(audio, samples -> {
            float[] result = samples.clone();
            float length = Math.max(end - start - 1, 1);
            for (int i = start; i < end; i++) {
                float position = (i - start) / length;
                result[i] *= in ? position : 1 - position;
            }
            return result;
        });
    }

    /**
     * Mixes all channels to one. The engine positions only mono sounds in the world.
     */
    public static AudioData toMono(AudioData audio) {
        if (audio.channelCount() == 1) {
            return audio;
        }
        float[] mono = new float[audio.frameCount()];
        for (float[] channel : audio.channels()) {
            for (int i = 0; i < mono.length; i++) {
                mono[i] += channel[i] / audio.channelCount();
            }
        }
        return new AudioData(audio.sampleRate(), new float[][]{mono});
    }

    /**
     * Two channels: doubles mono, otherwise keeps the first two.
     */
    public static AudioData toStereo(AudioData audio) {
        float[][] channels = audio.channels();
        return switch (channels.length) {
            case 1 -> new AudioData(audio.sampleRate(), new float[][]{channels[0], channels[0]});
            case 2 -> audio;
            default -> new AudioData(audio.sampleRate(), new float[][]{channels[0], channels[1]});
        };
    }

    /**
     * Converts the sample rate with a windowed sinc filter.
     */
    public static AudioData resample(AudioData audio, int sampleRate) {
        if (audio.sampleRate() == sampleRate) {
            return audio;
        }
        double step = (double) audio.sampleRate() / sampleRate;
        double cutoff = Math.min(1, 1 / step) * 0.97; // relative to the source, leaves room for the filter slope
        int radius = (int) Math.ceil(24 / cutoff);
        int phases = 512;
        float[][] filters = new float[phases + 1][radius * 2];
        for (int phase = 0; phase <= phases; phase++) {
            double sum = 0;
            for (int i = 0; i < radius * 2; i++) {
                double distance = i - radius + 1 - (double) phase / phases;
                double x = distance * cutoff * Math.PI;
                double sinc = Math.abs(x) < 1e-9 ? 1 : Math.sin(x) / x;
                double window = Math.abs(distance) >= radius ? 0
                        : 0.42 + 0.5 * Math.cos(Math.PI * distance / radius)
                        + 0.08 * Math.cos(2 * Math.PI * distance / radius);
                filters[phase][i] = (float) (sinc * window);
                sum += filters[phase][i];
            }
            for (int i = 0; i < radius * 2; i++) {
                filters[phase][i] /= (float) sum;
            }
        }
        int frames = (int) Math.max(1, Math.round(audio.frameCount() / step));
        AudioData converted = map(audio, samples -> {
            float[] result = new float[frames];
            IntStream.range(0, frames).parallel().forEach(i -> {
                double position = i * step;
                int base = (int) position;
                float[] filter = filters[(int) Math.round((position - base) * phases)];
                float value = 0;
                int first = base - radius + 1;
                int from = Math.max(0, -first);
                int to = Math.min(filter.length, samples.length - first);
                for (int k = from; k < to; k++) {
                    value += samples[first + k] * filter[k];
                }
                result[i] = value;
            });
            return result;
        });
        return new AudioData(sampleRate, converted.channels());
    }
}
