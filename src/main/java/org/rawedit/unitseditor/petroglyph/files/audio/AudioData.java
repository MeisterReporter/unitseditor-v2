package org.rawedit.unitseditor.petroglyph.files.audio;

/**
 * Decoded sound: one array of samples in [-1, 1] per channel, all of the same length. The arrays are shared between
 * instances and never changed; every edit creates new ones.
 */
public record AudioData(int sampleRate, float[][] channels) {

    public AudioData {
        if (sampleRate <= 0 || channels.length == 0) {
            throw new IllegalArgumentException("Audio needs a sample rate and at least one channel");
        }
    }

    public int channelCount() {
        return channels.length;
    }

    /**
     * Samples per channel.
     */
    public int frameCount() {
        return channels[0].length;
    }

    /**
     * Length in seconds.
     */
    public double duration() {
        return (double) frameCount() / sampleRate;
    }

    /**
     * Memory used by the samples in bytes.
     */
    public long memory() {
        return 4L * channels.length * frameCount();
    }

    /**
     * The largest absolute value of all samples.
     */
    public float peak() {
        float peak = 0;
        for (float[] channel : channels) {
            for (float sample : channel) {
                peak = Math.max(peak, Math.abs(sample));
            }
        }
        return peak;
    }
}
