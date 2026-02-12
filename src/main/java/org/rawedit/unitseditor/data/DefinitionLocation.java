package org.rawedit.unitseditor.data;

import java.io.File;

/**
 * Data class representing the location of a definition in a source file.
 * <p>
 * This is used to indicate where a particular symbol (e.g., variable, function) is defined for source files. If you
 * need to find identifiers from XML Files use {@link IdentifierEntry} instead.
 *
 * @param file        the file where the definition is located
 * @param line        the line number of the definition (1\-based)
 * @param column      the column number of the definition (1\-based)
 * @param startOffset the 0\-based start offset (character index) of the definition in the file (inclusive)
 * @param endOffset   the 0\-based end offset (character index) of the definition in the file (exclusive)
 */
public record DefinitionLocation(File file, int line, int column, int startOffset, int endOffset) {
}
