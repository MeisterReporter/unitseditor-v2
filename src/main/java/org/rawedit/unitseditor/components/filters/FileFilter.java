package org.rawedit.unitseditor.components.filters;

import java.io.File;

@FunctionalInterface
public interface FileFilter {
    boolean accepts(File file);
}