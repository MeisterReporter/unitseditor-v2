package org.rawedit.unitseditor.util.file;

import org.rawedit.logging.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class FileUtil {

    private static final Logger log = Logger.getClientInstance();

    private FileUtil() {
    }

    public static List<File> listFilesRecursively(File dir, String extension) {
        if (dir == null || !dir.isDirectory()) return Collections.emptyList();
        // Without an extension every file counts
        String ext = extension == null || extension.isEmpty() ? ""
                : extension.startsWith(".") ? extension.toLowerCase() : "." + extension.toLowerCase();

        try (Stream<Path> stream = Files.walk(dir.toPath(), FileVisitOption.FOLLOW_LINKS)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(ext))
                    .map(Path::toFile)
                    .collect(Collectors.toList());
        } catch (IOException | UncheckedIOException e) {
            log.warning("Cannot list " + dir + ": " + e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Searches a subfile of a given parent file, which should be a folder. The search is case-insensitive, because
     * Empire at War is developed for Windows, which has a case-insensitive file system. To ensure easy compatibility
     * with Unix systems, the method searches case-insensitive.
     * <p>
     * If the file is not found, the method returns the path at which it would be, with the existing folders in their
     * spelling on disk. It never throws, so check {@link File#exists()}.
     *
     * @param parent     The folder to search in. It does not have to exist.
     * @param offsprings The path to the subfile, relative to the parent. Each element is a level in the path; elements
     *                   with separators, as they occur in the game's files, are split.
     *
     * @return The found subfile, or a new File with the given path if the file is not found in the parent.
     */
    public static File findSubFile(File parent, String... offsprings) {
        File current = parent;
        for (String offspring : split(offsprings)) {
            File exact = new File(current, offspring);
            File found = exact.exists() ? exact : findIgnoreCase(current, offspring);
            // Keep the spelling on disk for the part that exists, so that a new file lands in the right folder
            current = found != null ? found : exact;
        }
        return current;
    }

    private static File findIgnoreCase(File folder, String name) {
        String[] names = folder.list();
        if (names == null) return null;
        for (String candidate : names) {
            if (candidate.equalsIgnoreCase(name)) return new File(folder, candidate);
        }
        return null;
    }

    private static List<String> split(String... paths) {
        List<String> result = new ArrayList<>();
        for (String path : paths) {
            for (String part : path.trim().split("[/\\\\]+")) {
                if (!part.isEmpty()) result.add(part);
            }
        }
        return result;
    }

    /**
     * Copies a Jar resource into a directory.
     *
     * @param resourcePath classpath file to copy
     * @param targetDir    destination directory on disk (created if it doesn't exist)
     */
    public static void extractResource(String resourcePath, Path targetDir) throws IOException {
        try (InputStream resourceUrl = FileUtil.class.getResourceAsStream(resourcePath)) {
            if (resourceUrl == null) {
                throw new IOException("Resource not found: " + resourcePath);
            }
            Files.createDirectories(targetDir);
            Files.copy(
                    resourceUrl,
                    targetDir.resolve(List.of(resourcePath.split("/")).getLast()),
                    StandardCopyOption.REPLACE_EXISTING
            );
            log.debug("Extracted resource: %s to %s".formatted(resourcePath, targetDir));
        }
    }
}
