package org.rawedit.unitseditor.petroglyph.files.texture;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class TextureTest {

    /** The root mean square difference of the channels. */
    private static double difference(TextureImage first, TextureImage second, boolean alpha) {
        long sum = 0;
        int count = first.width() * first.height();
        for (int i = 0; i < count; i++) {
            int a = first.pixels()[i];
            int b = second.pixels()[i];
            for (int shift = 0; shift < (alpha ? 32 : 24); shift += 8) {
                int d = (a >>> shift & 0xFF) - (b >>> shift & 0xFF);
                sum += (long) d * d;
            }
        }
        return Math.sqrt(sum / (double) count / (alpha ? 4 : 3));
    }

    @Test
    void everyTextureDecodes() {
        List<GameData.Entry> files = GameData.find("dds", "tga", "png", "jpg", "bmp");
        Map<String, Long> formats = new TreeMap<>();
        List<String> errors = new ArrayList<>();
        files.parallelStream().forEach(file -> {
            try {
                TextureFile texture = TextureFile.read(file.read());
                synchronized (formats) {
                    formats.merge(texture.container() + " " + texture.formatName() + (texture.volume() ? " volume" : ""), 1L, Long::sum);
                }
            } catch (Exception e) {
                synchronized (formats) {
                    errors.add(file + ": " + e);
                }
            }
        });
        System.out.println("Textures: " + files.size() + " files, " + formats);
        errors.forEach(System.out::println);
        assertEquals(List.of(), errors);
    }

    @Test
    void decodingEqualsFfmpeg() throws Exception {
        // One file per format, ffmpeg rounds interpolated colours differently by up to a few steps
        Path file = GameData.workFolder("texture").resolve("compare.dds");
        Map<String, GameData.Entry> samples = GameData.find("dds").stream()
                .collect(Collectors.toMap(e -> e.size() / 100_000 + "", e -> e, (a, b) -> a));
        int compared = 0;
        for (GameData.Entry entry : samples.values()) {
            byte[] data = entry.read();
            TextureFile texture = TextureFile.read(data);
            if (texture.container() != TextureContainer.DDS || !texture.isEditable()) continue;
            Files.write(file, data);
            byte[] raw = GameData.ffmpeg("-i", file.toString(), "-f", "rawvideo", "-pix_fmt", "bgra", "-");
            if (raw.length != texture.width() * texture.height() * 4) continue;
            int[] pixels = new int[raw.length / 4];
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels);
            double difference = difference(texture.image(), new TextureImage(texture.width(), texture.height(), pixels), true);
            assertTrue(difference < 1.5, entry + " " + texture.formatName() + " differs by " + difference);
            compared++;
        }
        System.out.println("Textures compared with ffmpeg: " + compared);
        assertTrue(compared > 5);
    }

    @Test
    void encoderQuality() throws Exception {
        Map<TextureFormat, double[]> sums = new TreeMap<>();
        List<GameData.Entry> files = GameData.find("tga", "png").stream()
                .filter(f -> f.size() > 20_000 && f.size() < 6_000_000).limit(60).toList();
        for (GameData.Entry file : files) {
            TextureImage image = TextureFile.read(file.read()).image();
            for (TextureFormat format : List.of(TextureFormat.DXT1, TextureFormat.DXT3, TextureFormat.DXT5)) {
                TextureImage source = image;
                if (format == TextureFormat.DXT1) {
                    int[] opaque = image.pixels().clone();
                    for (int i = 0; i < opaque.length; i++) opaque[i] |= 0xFF000000;
                    source = new TextureImage(image.width(), image.height(), opaque);
                }
                TextureFile result = TextureFile.read(DdsCodec.write(source, format, true));
                assertEquals(format, result.format());
                assertEquals(32 - Integer.numberOfLeadingZeros(Math.max(image.width(), image.height())), result.mipCount());
                double rms = difference(source, result.image(), true);
                double[] sum = sums.computeIfAbsent(format, f -> new double[2]);
                sum[0] += rms;
                sum[1]++;
            }
        }
        sums.forEach((format, sum) -> {
            System.out.printf("%s: average RMS error %.2f over %d images%n", format, sum[0] / sum[1], (int) sum[1]);
            assertTrue(sum[0] / sum[1] < 6, format + " error " + sum[0] / sum[1]);
        });
    }

    @Test
    void recompressingIsStable() throws Exception {
        // A decoded DXT texture holds only colours the format can express, so little may get lost
        double worst = 0;
        String worstName = "";
        int count = 0;
        for (GameData.Entry file : GameData.find("dds")) {
            if (file.size() < 1000 || file.size() > 400_000 || count >= 400) continue;
            TextureFile texture = TextureFile.read(file.read());
            if (!texture.format().isCompressed() || !texture.isEditable()) continue;
            TextureFile again = TextureFile.read(DdsCodec.write(texture.image(), texture.format(), false));
            double rms = difference(texture.image(), again.image(), true);
            if (rms > worst) {
                worst = rms;
                worstName = file.fileName();
            }
            count++;
        }
        System.out.printf("Recompressed %d textures, worst RMS error %.2f (%s)%n", count, worst, worstName);
        assertTrue(worst < 6, worstName);
    }

    @Test
    void losslessFormatsRoundTrip() throws Exception {
        Random random = new Random(7);
        for (int size : new int[]{1, 3, 64, 200}) {
            int[] pixels = new int[size * (size + 5)];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = random.nextInt(4) == 0 || i == 0 ? random.nextInt() : pixels[i - 1];
            }
            TextureImage image = new TextureImage(size, size + 5, pixels);
            for (TextureContainer container : List.of(TextureContainer.DDS, TextureContainer.TGA, TextureContainer.PNG)) {
                for (boolean flag : new boolean[]{true, false}) {
                    var options = new TextureFile.WriteOptions(container, TextureFormat.ARGB8, flag, flag, !flag);
                    TextureFile result = TextureFile.read(TextureFile.write(image, options));
                    assertEquals(container, result.container());
                    assertArrayEquals(pixels, result.image().pixels(), container + " " + size);
                }
            }
            assertArrayEquals(pixels, image.rotate(true).rotate(false).pixels());
            assertArrayEquals(pixels, image.rotate(true).rotate(true).flipVertically().flipHorizontally().pixels());
        }
    }

    @Test
    void ffmpegReadsWrittenFiles() throws Exception {
        TextureFile source = TextureFile.read(GameData.find("tga").stream()
                .filter(f -> f.size() > 50_000 && f.size() < 5_000_000).findFirst().orElseThrow().read());
        Path file = GameData.workFolder("texture").resolve("written.dds");
        for (TextureFormat format : TextureFormat.values()) {
            if (format == TextureFormat.OTHER) continue;
            Files.write(file, DdsCodec.write(source.image(), format, true));
            byte[] raw = GameData.ffmpeg("-i", file.toString(), "-f", "rawvideo", "-pix_fmt", "bgra", "-");
            assertEquals(source.width() * source.height() * 4, raw.length, format + " is not readable");
        }
    }

    @Test
    void uniformBlocksAreExact() {
        // Single colours must survive as exactly as two mixed end points allow
        Random random = new Random(3);
        for (int i = 0; i < 2000; i++) {
            int color = 0xFF000000 | random.nextInt();
            int[] pixels = new int[16];
            java.util.Arrays.fill(pixels, color);
            byte[] data = BlockCompression.encode(TextureFormat.DXT1, new TextureImage(4, 4, pixels));
            int result = BlockCompression.decode(TextureFormat.DXT1, data, 0, 4, 4)[5];
            for (int shift = 0; shift < 24; shift += 8) {
                assertTrue(Math.abs((color >> shift & 0xFF) - (result >> shift & 0xFF)) <= 2,
                        Integer.toHexString(color) + " " + Integer.toHexString(result));
            }
            assertEquals(0xFF, result >>> 24);
        }
        int[] transparent = new int[16];
        transparent[3] = 0xFFFF0000;
        byte[] data = BlockCompression.encode(TextureFormat.DXT1, new TextureImage(4, 4, transparent));
        int[] result = BlockCompression.decode(TextureFormat.DXT1, data, 0, 4, 4);
        assertEquals(0xFFFF0000, result[3]);
        assertEquals(0, result[0] >>> 24);
    }
}
