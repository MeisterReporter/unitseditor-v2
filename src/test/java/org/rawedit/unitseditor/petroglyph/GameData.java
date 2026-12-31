package org.rawedit.unitseditor.petroglyph;

import org.junit.jupiter.api.Assumptions;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Finds the original game and mod files for the bulk tests, loose ones as well as those in MEG archives. The folders can
 * be set with the system property {@code unitseditor.testdata} (separated like a class path); tests are skipped where no
 * data exists. Nothing is ever written there.
 */
public final class GameData {

    private static final List<Path> ROOTS = roots();
    private static List<Entry> entries;

    /**
     * A file, either on disk ({@code offset} is -1) or inside an archive.
     */
    public record Entry(Path container, String name, long offset, int size) {

        public byte[] read() {
            try {
                if (offset < 0) {
                    return Files.readAllBytes(container);
                }
                try (RandomAccessFile in = new RandomAccessFile(container.toFile(), "r")) {
                    byte[] data = new byte[size];
                    in.seek(offset);
                    in.readFully(data);
                    return data;
                }
            } catch (IOException e) {
                throw new RuntimeException(toString(), e);
            }
        }

        public String fileName() {
            return name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        }

        @Override
        public String toString() {
            return offset < 0 ? container.toString() : container + "!" + name;
        }
    }

    private GameData() {
    }

    private static List<Path> roots() {
        // Several folders, separated like a class path
        String variable = System.getenv("UE_TEST_DATA");
        List<String> folders = variable == null ? List.of() : Arrays.asList(variable.split(File.pathSeparator));
        return folders.stream().map(Path::of).filter(Files::isDirectory).toList();
    }

    /**
     * All files with one of the extensions (without dot, lower case). Skips the calling test if there are none.
     */
    public static List<Entry> find(String... extensions) {
        List<String> wanted = Arrays.asList(extensions);
        List<Entry> found = find(entry -> {
            String name = entry.fileName().toLowerCase(Locale.ROOT);
            return wanted.contains(name.substring(name.lastIndexOf('.') + 1));
        });
        Assumptions.assumeFalse(found.isEmpty(), "No game data with the extensions " + wanted);
        return found;
    }

    public static synchronized List<Entry> find(Predicate<Entry> filter) {
        if (entries == null) {
            entries = new ArrayList<>();
            for (Path root : ROOTS) {
                try (Stream<Path> files = Files.walk(root)) {
                    for (Path file : files.filter(Files::isRegularFile).toList()) {
                        if (file.toString().contains("/.git/")) continue;
                        entries.add(new Entry(file, file.toString(), -1, (int) Files.size(file)));
                        if (file.toString().toLowerCase(Locale.ROOT).endsWith(".meg")) {
                            readArchive(file);
                        }
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return entries.stream().filter(filter).toList();
    }

    private static void readArchive(Path file) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            byte[] table = new byte[(int) Math.min(in.length(), 8 * 1024 * 1024)];
            in.readFully(table);
            ByteBuffer buffer = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN);
            int nameCount = buffer.getInt();
            int fileCount = buffer.getInt();
            if (nameCount < 0) return; // encrypted or newer version
            String[] names = new String[nameCount];
            for (int i = 0; i < nameCount; i++) {
                byte[] name = new byte[buffer.getShort() & 0xFFFF];
                buffer.get(name);
                names[i] = new String(name, StandardCharsets.ISO_8859_1);
            }
            for (int i = 0; i < fileCount; i++) {
                buffer.getInt();
                buffer.getInt();
                int size = buffer.getInt();
                long offset = buffer.getInt() & 0xFFFFFFFFL;
                entries.add(new Entry(file, names[buffer.getInt()], offset, size));
            }
        }
    }

    /**
     * A folder below {@code build/} for files written by a test.
     */
    public static Path workFolder(String name) throws IOException {
        return Files.createDirectories(Path.of("build", "test-work", name).toAbsolutePath());
    }

    /**
     * Runs ffmpeg and returns what it wrote to stdout. Skips the test if it is not installed.
     */
    public static byte[] ffmpeg(String... arguments) throws Exception {
        Assumptions.assumeTrue(Files.isExecutable(Path.of("/usr/bin/ffmpeg")), "ffmpeg is not installed");
        List<String> command = new ArrayList<>(List.of("/usr/bin/ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin", "-y"));
        command.addAll(Arrays.asList(arguments));
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        byte[] output = process.getInputStream().readAllBytes();
        process.waitFor(1, TimeUnit.MINUTES);
        return output;
    }
}
