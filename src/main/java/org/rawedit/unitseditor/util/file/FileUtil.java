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

    /**
     * 
     * @param parent
     * @param offspring
     * @return
     */
    public static File findSubFile(File parent, String offspring) {
        String name = findSubFileName(parent, offspring);
        if (name == null) return new File(parent, offspring);
        return new File(parent, name);
    }

    public static String findSubFileName(File parent, String offspring) {
        if (!parent.exists()) {
            throw new IllegalArgumentException("Parent does not exist");
        }
        File[] files = parent.listFiles();
        if (files == null) {
            return null;
        }
        for (File f : files) {
            if (f.getName().equalsIgnoreCase(offspring)) {
                return f.getName();
            }
        }

        return null;
    }
}
