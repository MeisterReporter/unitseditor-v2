package org.rawedit.unitseditor.docs.core;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Objects;

/**
 * Represents a documentation entry (indexed or external).
 *
 * @param type optional type (language specific)
 * @param doc  multiline doc text (markdown/html allowed)
 * @param line 1-based or -1 if unknown
 */
public record DocumentationEntry(String name, String type, String doc, File sourceFile, int line,
                                 boolean caseSensitive) {

    public DocumentationEntry(String name, String type, String doc, File sourceFile, int line) {
        this(name, type, doc == null ? "" : doc, sourceFile, line, true);
    }

    @Override
    public @NotNull String toString() {
        return "DocumentationEntry{name=" + name + ", type=" + type + ", file=" + sourceFile + ", line=" + line + "}";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DocumentationEntry(
                String name1, String type1, String doc1, File file, int line1, boolean caseSensitive1
        )))
            return false;
        return line == line1 &&
                Objects.equals(name, name1) &&
                Objects.equals(type, type1) &&
                Objects.equals(doc, doc1) &&
                Objects.equals(sourceFile, file) &&
                caseSensitive == caseSensitive1;
    }

}

