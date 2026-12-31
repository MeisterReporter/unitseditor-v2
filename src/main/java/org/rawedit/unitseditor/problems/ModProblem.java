package org.rawedit.unitseditor.problems;

import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Severity;

import java.io.File;
import java.util.ResourceBundle;

/**
 * Something wrong in a file of the mod.
 *
 * @param line    the line it is in, 1 for the first, 0 if it concerns the whole file
 * @param column  the character in the line, 0 for the first
 * @param finding what the check of a text found, or null
 * @param detail  if there is no finding: what completes the message, such as the name of a texture
 */
public record ModProblem(File file, int line, int column, Severity severity, Category category, Finding finding,
                         String detail) {

    public enum Category {
        /** Cannot be read by the game. */
        SYNTAX,
        /** A name leads to nothing. */
        REFERENCE,
        /** Unknown tags and values. */
        CONTENT,
        /** Nothing in the data uses the file. */
        UNUSED,
        /** Neither listed nor mentioned, so that the game does not load it. */
        NOT_LOADED,
        /** The file itself is damaged. */
        UNREADABLE
    }

    /**
     * @param texts the bundle {@code org/rawedit/unitseditor/bundle/editors/docs}
     */
    public String message(ResourceBundle texts) {
        if (finding != null) return finding.message(texts);
        return switch (category) {
            case SYNTAX -> texts.getString("problems.lua_syntax").formatted(detail);
            case REFERENCE -> texts.getString("problems.missing_texture").formatted(detail);
            case CONTENT -> detail;
            case UNUSED -> texts.getString("problems.unused");
            case NOT_LOADED -> texts.getString("problems.not_loaded");
            case UNREADABLE -> texts.getString("problems.unreadable").formatted(detail);
        };
    }
}
