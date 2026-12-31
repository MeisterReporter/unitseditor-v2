package org.rawedit.unitseditor.petroglyph.files.alamo;

import org.junit.jupiter.api.Assumptions;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Gives tests access to the files of the game and of mods, loose ones and those in MEG archives. They are only read.
 * <p>
 * The folders come from the environment variable UE_TEST_DATA, separated like a class path. Tests that need them are
 * skipped if it is not set.
 */
final class GameFiles {

    interface Visitor {
        void visit(String name, byte[] bytes) throws Exception;
    }

    private GameFiles() {
    }

    static void forEach(String extension, Visitor visitor) throws Exception {
        String folders = System.getenv("UE_TEST_DATA");
        Assumptions.assumeTrue(folders != null && !folders.isBlank(), "UE_TEST_DATA is not set");
        for (String folder : folders.split(File.pathSeparator)) {
            List<Path> files;
            try (Stream<Path> stream = Files.walk(Path.of(folder))) {
                files = stream.filter(Files::isRegularFile).sorted().toList();
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
            for (Path file : files) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(extension)) {
                    visitor.visit(file.toString(), Files.readAllBytes(file));
                } else if (name.endsWith(".meg")) {
                    visitArchive(file, extension, visitor);
                }
            }
        }
    }

    private static void visitArchive(Path archive, String extension, Visitor visitor) throws Exception {
        try (RandomAccessFile file = new RandomAccessFile(archive.toFile(), "r")) {
            ByteBuffer data = file.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, file.length())
                    .order(ByteOrder.LITTLE_ENDIAN);
            int nameCount = data.getInt();
            int fileCount = data.getInt();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < nameCount; i++) {
                byte[] name = new byte[data.getShort() & 0xFFFF];
                data.get(name);
                names.add(new String(name, StandardCharsets.ISO_8859_1));
            }
            int records = data.position();
            for (int i = 0; i < fileCount; i++) {
                int record = records + i * 20;
                String name = names.get(data.getInt(record + 16));
                if (!name.toLowerCase(Locale.ROOT).endsWith(extension)) continue;
                byte[] bytes = new byte[data.getInt(record + 8)];
                data.get(data.getInt(record + 12), bytes);
                visitor.visit(archive.getFileName() + ":" + name, bytes);
            }
        } catch (IOException e) {
            throw new IOException("Cannot read " + archive, e);
        }
    }
}
