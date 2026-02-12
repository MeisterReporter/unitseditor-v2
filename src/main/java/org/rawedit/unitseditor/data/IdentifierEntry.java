package org.rawedit.unitseditor.data;

import java.io.File;

/**
 * Data class representing an identifier occurrence in a file. This class stores info relevant when searching from XML
 * files.
 * <p>
 * If you need to search inside source code files use {@link DefinitionLocation} instead.
 *
 * @param query          The query with which this entry was searched
 * @param line           The line where the entry was found
 * @param file           The file where the entry was found
 * @param caresAboutCase If the search was case-sensitive
 */
public record IdentifierEntry(String query, int line, File file, boolean caresAboutCase) {

    public IdentifierEntry(String query, int line, File file, boolean caresAboutCase) {
        // Convert to lower case if case is not important
        this.query = caresAboutCase ? query : query.toLowerCase();
        this.line = line;
        this.file = file;
        this.caresAboutCase = caresAboutCase;
    }
}
