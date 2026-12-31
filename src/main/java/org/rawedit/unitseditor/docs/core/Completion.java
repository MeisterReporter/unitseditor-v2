package org.rawedit.unitseditor.docs.core;

import java.util.function.Supplier;

/**
 * A suggestion for the text that is being written.
 *
 * @param label   text shown in the list
 * @param insert  text that replaces the range
 * @param caret   position of the caret inside {@code insert} afterwards
 * @param detail  short addition such as the type, may be empty
 * @param start   start of the replaced range in the text
 * @param end     end of the replaced range
 * @param doc     creates the documentation as Markdown, null if there is none. Only called for the selected suggestion.
 * @param special whether the suggestion works in EAW Advanced only
 */
public record Completion(String label, String insert, int caret, String detail, int start, int end,
                         Supplier<String> doc, boolean special) {

    /**
     * A suggestion that inserts its label.
     */
    public Completion(String label, int start, int end) {
        this(label, label, label.length(), "", start, end, null, false);
    }
}
