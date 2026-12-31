package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Assumptions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Access to the published XML and Lua files of the game for tests. They are not part of the repository: the folder
 * with {@code Base/Data} and {@code FoC/Data} is given by the environment variable {@code EAW_GAME_DATA}. Without it
 * the tests are skipped.
 */
final class GameData {

    private GameData() {
    }

    static List<Path> files(String edition, String folder, String extension) throws IOException {
        String root = System.getenv("EAW_GAME_DATA");
        Assumptions.assumeTrue(root != null, "EAW_GAME_DATA is not set");
        Path path = Path.of(root, edition, "Data", folder);
        Assumptions.assumeTrue(Files.isDirectory(path), "No game data in " + path);
        try (Stream<Path> stream = Files.walk(path)) {
            return stream.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension))
                    .sorted().toList();
        }
    }

    static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.ISO_8859_1);
    }
}
