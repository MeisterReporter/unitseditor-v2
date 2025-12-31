package org.rawedit.unitseditor.components.filters;

import java.io.File;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public class TextSearchFilter implements FileFilter {

    private final String searchText;
    private final SearchMode mode;
    private final boolean caseSensitive;
    private Pattern regexPattern;

    public TextSearchFilter(String searchText, SearchMode mode, boolean caseSensitive) {
        this.searchText = searchText;
        this.mode = mode;
        this.caseSensitive = caseSensitive;

        if (mode == SearchMode.REGEX) {
            try {
                int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
                this.regexPattern = Pattern.compile(searchText, flags);
            } catch (PatternSyntaxException e) {
                // Ungültiger Regex → fallback zu contains
                System.err.println("Invalid regex pattern: " + searchText);
                this.regexPattern = null;
            }
        }
    }

    @Override
    public boolean accepts(File file) {
        if (file.isDirectory()) return true;
        return switch (mode) {
            case CONTAINS -> acceptsContains(file);
            case REGEX -> acceptsRegex(file);
            case PATH -> acceptsPath(file);
        };
    }

    /**
     * Contains-Modus: Suche nur im Dateinamen
     */
    private boolean acceptsContains(File file) {
        String fileName = file.getName();
        String search = searchText;

        if (!caseSensitive) {
            fileName = fileName.toLowerCase();
            search = search.toLowerCase();
        }

        return fileName.contains(search);
    }

    /**
     * Regex-Modus: Pattern-Matching auf Dateinamen
     */
    private boolean acceptsRegex(File file) {
        if (regexPattern == null) {
            // Fallback zu contains bei ungültigem Regex
            return acceptsContains(file);
        }

        return regexPattern.matcher(file.getName()).find();
    }

    /**
     * Path-Modus: Suche im vollständigen Pfad
     */
    private boolean acceptsPath(File file) {
        String fullPath = file.getAbsolutePath();
        String search = searchText;

        if (!caseSensitive) {
            fullPath = fullPath.toLowerCase();
            search = search.toLowerCase();
        }

        return fullPath.contains(search);
    }

    /**
     * Validiert ob ein Regex-Pattern gültig ist
     */
    public static boolean isValidRegex(String pattern) {
        try {
            Pattern.compile(pattern);
            return true;
        } catch (PatternSyntaxException e) {
            return false;
        }
    }
}