package org.rawedit.unitseditor.util.file;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class FileUtil {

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
}
