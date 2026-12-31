package org.rawedit.unitseditor.petroglyph.files.bink;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BinkTest {

    /**
     * All movies, each content only once.
     */
    private static List<Map.Entry<String, byte[]>> movies() throws Exception {
        Map<String, Map.Entry<String, byte[]>> unique = new LinkedHashMap<>();
        for (GameData.Entry entry : GameData.find("bik")) {
            byte[] data = entry.read();
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(data);
            unique.putIfAbsent(Arrays.toString(hash), Map.entry(entry.fileName(), data));
        }
        return List.copyOf(unique.values());
    }

    @Test
    void videoEqualsFfmpeg() throws Exception {
        assumeTrue(Files.isExecutable(Path.of("/usr/bin/ffmpeg")));
        Path folder = GameData.workFolder("bink");
        AtomicInteger movies = new AtomicInteger();
        AtomicLong frames = new AtomicLong();
        List<String> errors = movies().parallelStream().map(movie -> {
            Path file = folder.resolve("v" + movies.incrementAndGet() + ".bik");
            try {
                Files.write(file, movie.getValue());
                BinkFile bink = BinkFile.parse(movie.getValue());
                BinkVideoDecoder decoder = new BinkVideoDecoder(bink);
                Process process = new ProcessBuilder("/usr/bin/ffmpeg", "-loglevel", "quiet", "-nostdin",
                        "-i", file.toString(), "-an", "-fps_mode", "passthrough", "-f", "rawvideo", "-")
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                try (InputStream in = new BufferedInputStream(process.getInputStream(), 1 << 20)) {
                    for (int frame = 0; frame < bink.frameCount(); frame++) {
                        decoder.decodeFrame(frame, null);
                        for (int plane = 0; plane < (bink.hasAlpha() ? 4 : 3); plane++) {
                            byte[] own = decoder.copyPlane(plane);
                            byte[] expected = in.readNBytes(own.length);
                            if (!Arrays.equals(own, expected)) {
                                process.destroy();
                                return movie.getKey() + " differs in frame " + frame + " plane " + plane
                                        + " (" + expected.length + " of " + own.length + " bytes)";
                            }
                        }
                        frames.incrementAndGet();
                    }
                }
                return "";
            } catch (Exception e) {
                return movie.getKey() + ": " + e;
            } finally {
                file.toFile().delete();
            }
        }).filter(error -> !error.isEmpty()).toList();
        System.out.println("Bink video: " + movies + " movies, " + frames + " frames compared with ffmpeg");
        assertEquals(List.of(), errors);
    }

    @Test
    void audioEqualsFfmpeg() throws Exception {
        Path file = GameData.workFolder("bink").resolve("audio.bik");
        int tracks = 0;
        double worst = 0;
        for (var movie : movies()) {
            BinkFile bink = BinkFile.parse(movie.getValue());
            if (bink.audioTracks().isEmpty()) continue;
            Files.write(file, movie.getValue());
            BinkAudioDecoder decoder = new BinkAudioDecoder(bink.audioTracks().getFirst(), bink.revision());
            byte[] output = GameData.ffmpeg("-i", file.toString(), "-vn", "-f", "f32le", "-");
            ByteBuffer expected = ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN);
            long samples = 0;
            for (int frame = 0; frame < bink.frameCount(); frame++) {
                for (float sample : decoder.decodePacket(bink.data(), bink.audioPacket(frame, 0))) {
                    if (expected.remaining() < 4) break;
                    worst = Math.max(worst, Math.abs(sample - expected.getFloat()));
                    samples++;
                }
            }
            assertTrue(samples > 0 && samples >= output.length / 4 - 8192, movie.getKey() + " is too short: " + samples + " of " + output.length / 4);
            tracks++;
        }
        System.out.println("Bink audio: " + tracks + " tracks, largest difference to ffmpeg " + worst);
        assertTrue(worst < 1e-3, "Largest difference " + worst);
    }

    @Test
    void seekingEqualsLinearDecoding() throws Exception {
        var movie = movies().stream().filter(m -> m.getValue().length > 1_000_000).findFirst();
        assumeTrue(movie.isPresent());
        BinkFile bink = BinkFile.parse(movie.get().getValue());
        int size = bink.width() * bink.height();
        BinkVideoDecoder linear = new BinkVideoDecoder(bink);
        int[][] expected = new int[Math.min(bink.frameCount(), 250)][];
        for (int i = 0; i < expected.length; i++) {
            int[] frame = new int[size];
            linear.decodeFrame(i, frame);
            expected[i] = i % 7 == 0 ? frame : null;
        }
        BinkVideoDecoder seeking = new BinkVideoDecoder(bink);
        int[] actual = new int[size];
        for (int frame : new int[]{210, 7, 98, 98, 91, 189, 0, 182}) {
            if (frame >= expected.length) continue;
            seeking.decodeFrame(frame, actual);
            assertArrayEquals(expected[frame], actual, "frame " + frame);
        }
    }

    @Test
    void damagedFilesAreRejected() throws Exception {
        assertThrows(java.io.IOException.class, () -> BinkFile.parse(new byte[100]));
        // Damaged packets must end in an IOException, never in an endless loop or another exception
        byte[] damaged = movies().getFirst().getValue().clone();
        for (int i = damaged.length / 2; i < damaged.length; i += 97) {
            damaged[i] ^= 0x55;
        }
        try {
            BinkFile bink = BinkFile.parse(damaged);
            BinkVideoDecoder decoder = new BinkVideoDecoder(bink);
            for (int frame = 0; frame < bink.frameCount(); frame++) {
                decoder.decodeFrame(frame, null);
            }
        } catch (java.io.IOException expected) {
            // The only exception that may occur
        }
    }
}
