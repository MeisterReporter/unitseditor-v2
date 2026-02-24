package org.rawedit.unitseditor.util.file;

import org.rawedit.logging.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
        if (extension == null) extension = "";
        String ext = extension.startsWith(".") ? extension.toLowerCase() : "." + extension.toLowerCase();

        try (Stream<Path> stream = Files.walk(dir.toPath())) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(ext))
                    .map(Path::toFile)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }

    /**
     * Searches a subfile of a given parent file, which should be a folder. The search is case-insensitive, because
     * Empire at War is developed for Windows, which has a case-insensitive file system. To ensure easy compatibility
     * with Unix systems, the method searches case-insensitive.
     * <p>
     * If the file is not found in the parent, the method will return a new File with the given path, which may or may
     * not exist.
     *
     * @param parent     The parent file, which should be a folder. Must not be null and must exist.
     * @param offsprings The path to the subfile, relative to the parent. Each element of the array represents a level
     *                   in the path. Must not be null and must not contain path separators.
     *
     * @return The found subfile, or a new File with the given path if the file is not found in the parent.
     */
    public static File findSubFile(File parent, String... offsprings) {
        String name = findSubFileName(parent, offsprings);
        if (name == null) return new File(parent, String.join("/", offsprings));
        return new File(parent, name);
    }

    public static String findSubFileName(File parent, String... offsprings) {
        if (!parent.exists()) {
            throw new IllegalArgumentException("Parent does not exist");
        }
        File[] files = parent.listFiles();
        if (files == null) {
            return null;
        }
        StringBuilder path = new StringBuilder();
        for (int i = 0; i < offsprings.length; i++) {
            String offspring = offsprings[i];
            if (offspring.contains("/") || offspring.contains("\\")) {
                throw new IllegalArgumentException("Offsprings should not contain path separators: %s"
                        .formatted(offspring));
            }
            assert files != null : "FileUtil.findSubFileName: files is null, should never happen here. Method probably used incorrectly.";
            for (File f : files) {
                if (f.getName().equalsIgnoreCase(offspring)) {
                    path.append(f.getName());
                    if (i < offsprings.length - 1) path.append(File.separator);
                }
            }
            files = new File(parent, path.toString()).listFiles();
            if (files == null && i < offsprings.length - 1) {
                return null;
            }
        }

        return path.toString();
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
