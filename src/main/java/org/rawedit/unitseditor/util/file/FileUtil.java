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
     * @param offsprings
     * @return
     */
    public static File findSubFile(File parent, String... offsprings) {
        String name = findSubFileName(parent, offsprings);
        if (name == null) return new File(parent, offsprings[0]);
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
}
