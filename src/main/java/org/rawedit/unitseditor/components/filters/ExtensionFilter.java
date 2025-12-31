package org.rawedit.unitseditor.components.filters;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

public class ExtensionFilter implements FileFilter {

    private final Set<String> extensions;
    private final boolean showDirectories;

    public ExtensionFilter(boolean showDirectories, String... extensions) {
        this.showDirectories = showDirectories;
        this.extensions = new HashSet<>();

        // Normalisieren (lowercase, mit Punkt)
        for (String ext : extensions) {
            String normalized = ext.toLowerCase();
            if (!normalized.startsWith(".")) {
                normalized = "." + normalized;
            }
            this.extensions.add(normalized);
        }
    }

    public ExtensionFilter(String... extensions) {
        this(true, extensions);
    }

    @Override
    public boolean accepts(File file) {
        // Ordner immer zeigen (oder basierend auf showDirectories)
        if (file.isDirectory()) return showDirectories;

        String name = file.getName().toLowerCase();

        return extensions.stream().anyMatch(name::endsWith);
    }
}