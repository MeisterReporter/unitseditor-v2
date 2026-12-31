package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Read-only access to game data for tests: loose files and MEG (version 1) archives of one or more {@code Data}
 * folders. The folders come from the environment variable {@code EAW_TEST_DATA} (base game first, separated like
 * {@code PATH}); tests are skipped when it is not set.
 */
public final class GameData implements ResourceProvider {

    private interface Entry {
        byte[] read() throws IOException;
    }

    private final Map<String, Entry> entries = new TreeMap<>();
    private final String name;

    private GameData(String name) {
        this.name = name;
    }

    /** The folders tests may read, lowest data tier first. */
    public static List<Path> roots() {
        List<Path> candidates = new ArrayList<>();
        String configured = System.getenv("EAW_TEST_DATA");
        if (configured != null) {
            for (String path : configured.split(java.io.File.pathSeparator)) {
                candidates.add(Path.of(path));
            }
        }
        return candidates.stream().filter(Files::isDirectory).toList();
    }

    /**
     * A {@code Data} folder with the published shader sources, below the folder in {@code EAW_GAME_DATA}.
     *
     * @param game Base or FoC
     */
    public static Path sources(String game) {
        String root = System.getenv("EAW_GAME_DATA");
        return Path.of(root == null ? "not-set" : root, game, "Data");
    }

    /** Opens one folder. */
    public static GameData open(Path root) throws IOException {
        GameData data = new GameData(root.toString());
        data.add(root);
        return data;
    }

    /** Opens all folders; files of a later one win. */
    public static GameData openAll() throws IOException {
        GameData data = new GameData("all");
        for (Path root : roots()) {
            data.add(root);
        }
        return data;
    }

    /** Opens the folders of the game, without the last one if there are more than two: that is a mod. */
    public static GameData openGame() throws IOException {
        GameData data = new GameData("game");
        List<Path> roots = roots();
        for (Path root : roots.subList(0, Math.min(roots.size(), 2))) {
            data.add(root);
        }
        return data;
    }

    private void add(Path root) throws IOException {
        List<Path> archives;
        try (Stream<Path> files = Files.list(root)) {
            archives = files.filter(f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".meg"))
                    .sorted(java.util.Comparator.comparing((Path f) ->
                            f.getFileName().toString().toLowerCase(Locale.ROOT).contains("patch"))
                            .thenComparing(f -> f.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
        for (Path archive : archives) {
            String file = archive.getFileName().toString().toLowerCase(Locale.ROOT);
            if (Stream.of("speech", "music", "movies", "maps").noneMatch(file::contains)) {
                addArchive(archive);
            }
        }
        Path art = root.resolve("Art");
        if (Files.isDirectory(art)) {
            try (Stream<Path> files = Files.walk(art)) {
                files.filter(Files::isRegularFile).forEach(f ->
                        entries.put(normalize("data/" + root.relativize(f)), () -> Files.readAllBytes(f)));
            }
        }
    }

    private void addArchive(Path archive) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(archive.toFile(), "r")) {
            byte[] head = new byte[(int) Math.min(file.length(), 16 << 20)];
            file.readFully(head);
            ByteBuffer buffer = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
            int nameCount = buffer.getInt();
            int fileCount = buffer.getInt();
            String[] names = new String[nameCount];
            for (int i = 0; i < nameCount; i++) {
                byte[] text = new byte[buffer.getShort() & 0xFFFF];
                buffer.get(text);
                names[i] = new String(text, StandardCharsets.ISO_8859_1);
            }
            for (int i = 0; i < fileCount; i++) {
                buffer.getInt();
                buffer.getInt();
                int size = buffer.getInt();
                long offset = buffer.getInt() & 0xFFFFFFFFL;
                String path = normalize(names[buffer.getInt()]);
                entries.put(path, () -> {
                    try (RandomAccessFile source = new RandomAccessFile(archive.toFile(), "r")) {
                        byte[] content = new byte[size];
                        source.seek(offset);
                        source.readFully(content);
                        return content;
                    }
                });
            }
        }
    }

    private static String normalize(String path) {
        return path.replace('\\', '/').toLowerCase(Locale.ROOT);
    }

    @Override
    public byte[] read(String path) {
        Entry entry = entries.get(normalize(path));
        try {
            return entry == null ? null : entry.read();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Override
    public boolean exists(String path) {
        return entries.containsKey(normalize(path));
    }

    /** Paths with this suffix, sorted. */
    public List<String> list(String suffix) {
        return entries.keySet().stream().filter(path -> path.endsWith(suffix)).toList();
    }

    @Override
    public String toString() {
        return name;
    }
}
