package org.rawedit.unitseditor.petroglyph.files.audio;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AudioTest {

    @Test
    void everySoundDecodes() {
        List<GameData.Entry> files = GameData.find("wav", "mp3");
        Map<String, Integer> codecs = new TreeMap<>();
        List<String> errors = new ArrayList<>();
        files.parallelStream().forEach(file -> {
            String error = null;
            String codec = "";
            try {
                AudioFile audio = AudioFile.read(file.read());
                codec = audio.codec() + " " + audio.audio().channelCount() + "ch";
                if (audio.audio().frameCount() == 0) error = "empty";
            } catch (Exception e) {
                error = e.toString();
            }
            synchronized (codecs) {
                if (error != null) errors.add(file + ": " + error);
                else codecs.merge(codec, 1, Integer::sum);
            }
        });
        System.out.println("Sounds: " + files.size() + " files, " + codecs);
        errors.forEach(System.out::println);
        assertEquals(List.of(), errors);
    }

    private static float[] ffmpegSamples(Path file) throws Exception {
        byte[] raw = GameData.ffmpeg("-i", file.toString(), "-f", "s16le", "-");
        float[] samples = new float[raw.length / 2];
        ByteBuffer in = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < samples.length; i++) samples[i] = in.getShort() / 32768f;
        return samples;
    }

    /**
     * The largest difference to interleaved reference samples.
     */
    private static double compare(AudioData audio, float[] expected) {
        int channels = audio.channelCount();
        double worst = 0;
        for (int i = 0; i < Math.min(expected.length, audio.frameCount() * channels); i++) {
            worst = Math.max(worst, Math.abs(expected[i] - audio.channels()[i % channels][i / channels]));
        }
        return worst;
    }

    @Test
    void adpcmEqualsFfmpeg() throws Exception {
        Path folder = GameData.workFolder("audio");
        AudioData source = AudioFile.read(GameData.find("wav").stream()
                .filter(f -> f.size() > 200_000 && f.size() < 900_000).findFirst().orElseThrow().read()).audio();
        Path original = folder.resolve("source.wav");
        for (AudioData audio : List.of(AudioEdits.toMono(source), AudioEdits.toStereo(source))) {
            Files.write(original, WavCodec.write(audio));
            for (String codec : List.of("adpcm_ms", "adpcm_ima_wav", "pcm_u8", "pcm_s24le", "pcm_s32le", "pcm_f32le", "pcm_f64le")) {
                Path file = folder.resolve(codec + ".wav");
                GameData.ffmpeg("-i", original.toString(), "-c:a", codec, file.toString());
                AudioFile result = AudioFile.read(Files.readAllBytes(file));
                float[] expected = ffmpegSamples(file);
                assertTrue(Math.abs(expected.length / audio.channelCount() - result.audio().frameCount()) <= 2048, codec);
                assertTrue(compare(result.audio(), expected) <= 1.01 / 32768, codec + " " + audio.channelCount() + "ch differs: " + compare(result.audio(), expected));
            }
        }
    }

    @Test
    void mp3EqualsFfmpeg() throws Exception {
        Path file = GameData.workFolder("audio").resolve("compare.mp3");
        int compared = 0;
        for (GameData.Entry entry : GameData.find("mp3")) {
            if (entry.size() > 200_000 || entry.size() % 37 != 0 || compared == 25) continue;
            Files.write(file, entry.read());
            AudioData audio = AudioFile.read(entry.read()).audio();
            float[] expected = ffmpegSamples(file);
            // Decoders treat the start delay differently: search the shift
            int channels = audio.channelCount();
            double best = Double.MAX_VALUE;
            int length = Math.min(expected.length / channels, audio.frameCount()) - 3000;
            if (length < 1000) continue;
            for (int shift = 0; shift <= 2400; shift++) {
                double error = 0;
                for (int i = 0; i < Math.min(length, 20_000); i += 7) {
                    double d = expected[i * channels] - audio.channels()[0][i + shift];
                    error += d * d;
                }
                best = Math.min(best, Math.sqrt(error / (Math.min(length, 20_000) / 7.0)));
            }
            assertTrue(best < 2e-3, entry + " differs by " + best);
            compared++;
        }
        System.out.println("MP3 files compared with ffmpeg: " + compared);
    }

    @Test
    void writingPcmIsLossless() throws Exception {
        int count = 0;
        for (GameData.Entry entry : GameData.find("wav")) {
            AudioFile file = AudioFile.read(entry.read());
            if (!file.codec().equals("PCM 16 bit") || count++ > 500) continue;
            AudioData again = AudioFile.read(WavCodec.write(file.audio())).audio();
            assertEquals(file.audio().sampleRate(), again.sampleRate());
            for (int i = 0; i < again.channelCount(); i++) {
                assertArrayEquals(file.audio().channels()[i], again.channels()[i], entry.toString());
            }
        }
    }

    @Test
    void resamplingKeepsATone() {
        float[] tone = new float[44100];
        for (int i = 0; i < tone.length; i++) tone[i] = (float) Math.sin(2 * Math.PI * 1000 * i / 44100) * 0.5f;
        AudioData audio = new AudioData(44100, new float[][]{tone});
        for (int rate : new int[]{22050, 11025, 48000}) {
            AudioData result = AudioEdits.resample(audio, rate);
            assertEquals(rate, result.frameCount());
            for (int i = 200; i < rate - 200; i++) {
                assertEquals(Math.sin(2 * Math.PI * 1000 * i / rate) * 0.5, result.channels()[0][i], 0.004);
            }
        }
        assertEquals(1, AudioEdits.normalize(audio, 0, 44100, 0).peak(), 1e-4);
        assertEquals(100, AudioEdits.trim(audio, 50, 150).frameCount());
        assertEquals(44000, AudioEdits.delete(audio, 50, 150).frameCount());
    }

    @Test
    void silentPlayerActsAsClock() throws Exception {
        assertTrue(Boolean.getBoolean("unitseditor.audio.silent"));
        AudioData audio = new AudioData(1000, new float[][]{new float[600]});
        CountDownLatch finished = new CountDownLatch(1);
        try (PcmPlayer player = new PcmPlayer(audio, 0)) {
            player.setOnFinished(finished::countDown);
            player.play();
            Thread.sleep(200);
            double position = player.position();
            assertTrue(position > 0.1 && position < 0.5, "position " + position);
            player.pause();
            double paused = player.position();
            Thread.sleep(50);
            assertEquals(paused, player.position());
            player.seek(0.5);
            player.play();
            assertTrue(finished.await(2, TimeUnit.SECONDS));
            assertFalse(player.isPlaying());
            assertEquals(0.6, player.position(), 1e-6);
        }
    }
}
