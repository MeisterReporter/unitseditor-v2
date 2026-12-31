package org.rawedit.unitseditor.petroglyph.files.audio;

import org.rawedit.logging.Logger;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays {@link AudioData} on its own daemon thread and serves as the clock of movies.
 * <p>
 * Without sound data, without a usable output device or with the system property {@code unitseditor.audio.silent} it
 * keeps running silently on the system clock, so callers do not have to distinguish these cases. All methods may be
 * called from any thread; the callback runs on the player's thread.
 */
public final class PcmPlayer implements AutoCloseable {

    /** Frames per write; short enough that pausing and volume changes react at once. */
    private static final int CHUNK_FRAMES = 1024;

    private final Object lock = new Object();
    private AudioData audio;
    private double duration;
    private Runnable onFinished = () -> {
    };

    private boolean playing = false;
    private boolean closed = false;
    /** Changes with every seek, pause or new sound: the thread discards what it was doing. */
    private int generation = 0;
    /** Position in seconds at which the current playback started. */
    private double startPosition = 0;
    private double endPosition;
    private volatile float volume = 1f;

    // The clock: either the line or the system time
    private SourceDataLine line;
    private long lineStart;
    private long clockStart;
    private Thread thread;

    /**
     * @param audio    the sound, null for silence
     * @param duration length in seconds, used without sound
     */
    public PcmPlayer(AudioData audio, double duration) {
        this.audio = audio;
        this.duration = audio != null ? audio.duration() : duration;
        this.endPosition = this.duration;
    }

    /**
     * Replaces the sound after an edit. Stops the playback, the position is kept as far as possible.
     */
    public void setAudio(AudioData audio) {
        synchronized (lock) {
            double position = position();
            stopPlayback();
            closeLine();
            this.audio = audio;
            this.duration = audio.duration();
            this.endPosition = duration;
            this.startPosition = Math.min(position, duration);
        }
    }

    /**
     * Called when the playback reached its end by itself.
     */
    public void setOnFinished(Runnable onFinished) {
        this.onFinished = onFinished;
    }

    /**
     * Plays from the current position to the end.
     */
    public void play() {
        synchronized (lock) {
            play(position() >= duration - 0.001 ? 0 : position(), duration);
        }
    }

    /**
     * Plays a range given in seconds.
     */
    public void play(double from, double to) {
        synchronized (lock) {
            if (closed) return;
            stopPlayback();
            startPosition = clamp(from);
            endPosition = clamp(to);
            playing = true;
            lineStart = -1;
            clockStart = System.nanoTime();
            if (thread == null) {
                thread = new Thread(this::run, "PCM player");
                thread.setDaemon(true);
                thread.start();
            }
            lock.notifyAll();
        }
    }

    public void pause() {
        synchronized (lock) {
            startPosition = position();
            stopPlayback();
        }
    }

    /**
     * Moves to a position in seconds, playing on if a playback is running.
     */
    public void seek(double seconds) {
        synchronized (lock) {
            if (playing) {
                play(seconds, duration);
            } else {
                startPosition = clamp(seconds);
            }
        }
    }

    public boolean isPlaying() {
        synchronized (lock) {
            return playing;
        }
    }

    /**
     * The audible position in seconds.
     */
    public double position() {
        synchronized (lock) {
            if (!playing) {
                return startPosition;
            }
            double elapsed;
            if (line != null) {
                elapsed = lineStart < 0 ? 0 : (line.getLongFramePosition() - lineStart) / (double) audio.sampleRate();
            } else {
                elapsed = (System.nanoTime() - clockStart) / 1e9;
            }
            return Math.max(startPosition, Math.min(endPosition, startPosition + elapsed));
        }
    }

    public double duration() {
        return duration;
    }

    /**
     * @param volume linear factor from 0 to 1
     */
    public void setVolume(double volume) {
        this.volume = (float) Math.max(0, Math.min(1, volume));
    }

    private double clamp(double seconds) {
        return Math.max(0, Math.min(duration, seconds));
    }

    /**
     * Ends the current playback; the line is silenced at once. Needs the lock.
     */
    private void stopPlayback() {
        playing = false;
        generation++;
        if (line != null) {
            line.stop();
            line.flush();
        }
        lock.notifyAll();
    }

    private void closeLine() {
        if (line != null) {
            line.close();
            line = null;
        }
    }

    private void openLine() {
        if (line != null || audio == null || Boolean.getBoolean("unitseditor.audio.silent")) {
            return;
        }
        int channels = Math.min(audio.channelCount(), 2);
        AudioFormat format = new AudioFormat(audio.sampleRate(), 16, channels, true, false);
        try {
            SourceDataLine opened = AudioSystem.getSourceDataLine(format);
            opened.open(format, Math.max(audio.sampleRate() / 8, CHUNK_FRAMES * 2) * channels * 2);
            line = opened;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            Logger.getClientInstance().warning("No audio output available: " + e.getMessage());
        }
    }

    private void run() {
        while (true) {
            int own;
            AudioData data;
            SourceDataLine output;
            int frame;
            int end;
            synchronized (lock) {
                while (!playing && !closed) {
                    try {
                        lock.wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                if (closed) {
                    closeLine();
                    return;
                }
                own = generation;
                openLine();
                data = audio;
                output = line;
                if (output != null) {
                    lineStart = output.getLongFramePosition();
                    output.start();
                }
                clockStart = System.nanoTime();
                int rate = data == null ? 1000 : data.sampleRate();
                frame = (int) (startPosition * rate);
                end = (int) Math.round(endPosition * rate);
            }
            boolean finished = output == null ? waitSilently(own) : write(own, data, output, frame, end);
            synchronized (lock) {
                if (!finished || own != generation) {
                    continue;
                }
                startPosition = endPosition;
                stopPlayback();
            }
            onFinished.run();
        }
    }

    private boolean waitSilently(int own) {
        synchronized (lock) {
            while (own == generation) {
                long remaining = (long) ((endPosition - position()) * 1000);
                if (remaining <= 0) {
                    return true;
                }
                try {
                    lock.wait(remaining + 1);
                } catch (InterruptedException e) {
                    return false;
                }
            }
            return false;
        }
    }

    private boolean write(int own, AudioData data, SourceDataLine output, int frame, int end) {
        int channels = output.getFormat().getChannels();
        byte[] buffer = new byte[CHUNK_FRAMES * channels * 2];
        long target = lineStart + (end - frame);
        while (frame < end) {
            int count = Math.min(CHUNK_FRAMES, end - frame);
            float factor = volume * volume; // closer to the perceived loudness than a linear factor
            int position = 0;
            for (int i = 0; i < count; i++) {
                for (int channel = 0; channel < channels; channel++) {
                    short sample = WavCodec.toShort(data.channels()[channel][frame + i] * factor);
                    buffer[position++] = (byte) sample;
                    buffer[position++] = (byte) (sample >> 8);
                }
            }
            // A stopped line returns early, therefore no lock is needed here
            output.write(buffer, 0, position);
            synchronized (lock) {
                if (own != generation) {
                    return false;
                }
            }
            frame += count;
        }
        // Let the buffered rest play
        synchronized (lock) {
            long deadline = System.nanoTime() + 1_000_000_000L;
            while (own == generation && output.getLongFramePosition() < target && System.nanoTime() < deadline) {
                try {
                    lock.wait(10);
                } catch (InterruptedException e) {
                    return false;
                }
            }
            return own == generation;
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            stopPlayback();
            closed = true;
            if (thread == null) {
                closeLine();
            }
            lock.notifyAll();
        }
    }
}
