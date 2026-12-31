package org.rawedit.unitseditor.components.editor;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Severity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Underlines findings in the highlighting of a code area: {@code problem}, and {@code problem-error} for mistakes.
 */
public final class FindingStyles {

    private FindingStyles() {
    }

    public static StyleSpans<Collection<String>> underline(StyleSpans<Collection<String>> highlighting,
                                                           List<Finding> findings) {
        if (findings.isEmpty()) return highlighting;
        StyleSpansBuilder<Collection<String>> marks = new StyleSpansBuilder<>();
        int end = 0;
        for (Finding finding : findings) {
            int start = finding.offset(), length = Math.min(finding.length(), highlighting.length() - start);
            if (start < end || length <= 0) continue;
            marks.add(List.of(), start - end);
            marks.add(List.of(finding.severity() == Severity.ERROR ? "problem-error" : "problem"), length);
            end = start + length;
        }
        marks.add(List.of(), highlighting.length() - end);
        return highlighting.overlay(marks.create(), (styles, mark) -> {
            if (mark.isEmpty()) return styles;
            List<String> both = new ArrayList<>(styles);
            both.addAll(mark);
            return both;
        });
    }
}
