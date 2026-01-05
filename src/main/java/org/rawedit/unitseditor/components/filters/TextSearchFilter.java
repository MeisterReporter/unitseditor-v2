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
                // Invalid regex → fallback to contains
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
     * Contains mode: search only in the file name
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
     * Regex mode: pattern matching on the file name
     */
    private boolean acceptsRegex(File file) {
        if (regexPattern == null) {
            // Fallback to contains on invalid regex
            return acceptsContains(file);
        }

        return regexPattern.matcher(file.getName()).find();
    }

    /**
     * Path mode: search in the full path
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
     * Validates whether a regex pattern is valid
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