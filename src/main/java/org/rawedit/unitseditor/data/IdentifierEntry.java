package org.rawedit.unitseditor.data;

import java.io.File;
import java.util.Locale;

/**
 * Data class representing an identifier occurrence in a file. This class stores info relevant when searching from XML
 * files.
 * <p>
 * If you need to search inside source code files use {@link DefinitionLocation} instead.
 *
 * @param query The name in the spelling of the file
 * @param line  The line where the entry was found, or -1
 * @param file  The file where the entry was found
 */
public record IdentifierEntry(String query, int line, File file) {

    /**
     * The form in which names are compared. The game ignores the case of every name.
     */
    public String key() {
        return key(query);
    }

    public static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
