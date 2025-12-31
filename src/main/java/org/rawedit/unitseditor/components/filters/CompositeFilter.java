package org.rawedit.unitseditor.components.filters;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/**
 * Kombiniert mehrere Filter mit AND/OR Logik
 */
public class CompositeFilter implements FileFilter {

    private final List<FileFilter> filters;
    private final FilterMode mode;

    public enum FilterMode {
        AND,
        OR
    }

    public CompositeFilter(FilterMode mode, FileFilter... filters) {
        this.mode = mode;
        this.filters = Arrays.asList(filters);
    }

    public CompositeFilter(FilterMode mode, List<FileFilter> filters) {
        this.mode = mode;
        this.filters = filters;
    }

    @Override
    public boolean accepts(File file) {
        if (filters.isEmpty()) return true;

        if (mode == FilterMode.AND) {
            return filters.stream().allMatch(f -> f.accepts(file));
        } else {
            return filters.stream().anyMatch(f -> f.accepts(file));
        }
    }
}