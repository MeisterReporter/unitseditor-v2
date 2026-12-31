package org.rawedit.unitseditor.references;

import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.XmlScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A name in a file that stands for something defined elsewhere.
 *
 * @param offset where the name begins in the text
 */
public record Reference(RefKind kind, String name, int offset) {

    /** Words that mean that nothing is named. */
    private static final Set<String> NOTHING = Set.of("none", "null", "yes", "no", "true", "false", "text_none",
            "text_dummy");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)f?%?");

    /** The kind of the names at one position of a list: all, every first of a pair or every second. */
    private record Rule(RefKind kind, int position) {
        boolean matches(int index) {
            return position < 0 || index % 2 == position;
        }
    }

    private static List<Rule> rules(DocEntry tag, String context) {
        String spec = tag == null ? null : tag.references(context);
        if (spec == null) return List.of();
        List<Rule> rules = new ArrayList<>(2);
        for (String part : spec.split(" ")) {
            String[] parts = part.split(":");
            RefKind kind = RefKind.of(parts[0]);
            if (kind != null) rules.add(new Rule(kind, parts.length < 2 ? -1 : parts[1].equals("even") ? 0 : 1));
        }
        return rules;
    }

    /** Whether the values of a tag name something. */
    public static boolean isReference(DocEntry tag, String context) {
        return !rules(tag, context).isEmpty();
    }

    /** What the item at a position of the tag's value names, or null. */
    public static RefKind kindAt(DocEntry tag, String context, int index) {
        for (Rule rule : rules(tag, context)) if (rule.matches(index)) return rule.kind;
        return null;
    }

    /** The names in the value of a tag. */
    public static List<Reference> in(DocEntry tag, String context, List<XmlScanner.Item> items) {
        List<Rule> rules = rules(tag, context);
        if (rules.isEmpty()) return List.of();
        List<Reference> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            XmlScanner.Item item = items.get(i);
            if (!isName(item.text())) continue;
            for (Rule rule : rules) {
                if (rule.matches(i)) result.add(new Reference(rule.kind, item.text(), item.offset()));
            }
        }
        return result;
    }

    public static boolean isName(String text) {
        return !NOTHING.contains(text.toLowerCase(Locale.ROOT)) && !NUMBER.matcher(text).matches();
    }
}
