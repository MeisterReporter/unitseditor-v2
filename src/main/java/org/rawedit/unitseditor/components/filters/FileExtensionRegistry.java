package org.rawedit.unitseditor.components.filters;

import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * Registers all found file extensions
 */
public class FileExtensionRegistry {

    private final ObservableSet<String> extensions = FXCollections.observableSet(new TreeSet<>());
    private final Map<String, Integer> extensionCounts = new HashMap<>();

    /**
     * Registers a file and its extension
     */
    public void registerFile(File file) {
        if (file.isDirectory()) return;

        String ext = getExtension(file);
        if (ext != null && !ext.isEmpty()) {
            extensions.add(ext);
            extensionCounts.merge(ext, 1, Integer::sum);
        }
    }

    /**
     * Registers all files in a directory (recursive)
     */
    public void scanDirectory(File directory) {
        if (!directory.isDirectory()) return;

        File[] files = directory.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isHidden()) continue;

            if (file.isDirectory()) {
                scanDirectory(file);
            } else {
                registerFile(file);
            }
        }
    }

    /**
     * Returns the number of files with this extension
     */
    public int getCount(String extension) {
        return extensionCounts.getOrDefault(extension, 0);
    }

    /**
     * Returns all registered extensions
     */
    public ObservableSet<String> getExtensions() {
        return extensions;
    }

    /**
     * Clears all registered extensions
     */
    public void clear() {
        extensions.clear();
        extensionCounts.clear();
    }

    /**
     * Extracts extension from file
     */
    private String getExtension(File file) {
        String name = file.getName();
        int lastDot = name.lastIndexOf('.');

        if (lastDot > 0 && lastDot < name.length() - 1) {
            return name.substring(lastDot).toLowerCase(); // With dot: ".xml"
        }

        return null;
    }

    /**
     * Returns extension without dot
     */
    public static String getExtensionWithoutDot(String extension) {
        return extension.startsWith(".") ? extension.substring(1).toUpperCase() : extension.toUpperCase();
    }
}