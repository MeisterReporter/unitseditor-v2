package org.rawedit.unitseditor.docs.core;

import org.jetbrains.annotations.NotNull;

import java.io.File;

/**
 * Represents a documentation entry (indexed or external).
 *
 * @param type          optional type (language specific)
 * @param doc           multiline doc text (markdown/html allowed)
 * @param sourceFile    file of the project the entry comes from, null for the built-in documentation
 * @param line          1-based or -1 if unknown
 * @param caseSensitive whether the name has to be written exactly like this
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
}
