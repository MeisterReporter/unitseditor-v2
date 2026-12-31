package org.rawedit.unitseditor.unit;

import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The smallest changes of an XML text that set, add or remove a tag. Comments, order and formatting of everything else
 * stay as they are.
 */
public final class XmlEdits {

    /** What separates the names of a list in the game's files. */
    private static final Pattern LIST_ITEM = Pattern.compile("[^\\s,|]+");
    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");

    /**
     * Replaces the text from {@code start} to {@code end}.
     */
    public record Edit(int start, int end, String text) {
    }

    /** A tag with its value, unescaped. */
    public record Tag(String name, String value) {
    }

    private XmlEdits() {
    }

    /** Applies edits that do not overlap. */
    public static String apply(String text, List<Edit> edits) {
        StringBuilder result = new StringBuilder(text);
        fromBehind(edits).forEach(e -> result.replace(e.start, e.end, e.text));
        return result.toString();
    }

    /** The last edit first, so that none moves the place of those that follow. */
    public static List<Edit> fromBehind(List<Edit> edits) {
        return edits.stream().sorted(Comparator.comparingInt(Edit::start).thenComparingInt(Edit::end).reversed())
                .toList();
    }

    // ---------
    // Values --
    // ---------

    /** The value of a tag as the user sees it: on one line, without comments and entities. */
    public static String valueOf(String text, Element element) {
        return unescape(element.value(text));
    }

    /** Sets the value of a tag. The space and comments around the old value stay. */
    public static Edit setValue(String text, Element element, String value) {
        String content = escape(value);
        if (element.selfClosing(text)) {
            // The attributes and the way the tag is written stay
            int slash = element.contentStart() - 2;
            while (Character.isWhitespace(text.charAt(slash - 1))) slash--;
            return new Edit(slash, element.end(), ">" + content + "</" + element.tag() + ">");
        }
        int[] range = valueRange(text, element);
        return new Edit(range[0], range[1], content);
    }

    /** Where the value is, without the space around it. Everything inside of the tag if comments split it. */
    private static int[] valueRange(String text, Element element) {
        int start = element.contentStart(), end = element.contentEnd();
        String content = text.substring(start, end);
        if (content.contains("<!--")) {
            int[] only = null;
            for (int[] part : partsOutsideComments(content)) {
                if (content.substring(part[0], part[1]).isBlank()) continue;
                if (only != null) return new int[]{start, end};
                only = part;
            }
            if (only == null) return new int[]{start, start};
            end = start + only[1];
            start += only[0];
        } else if (content.isBlank()) {
            return new int[]{start, end};
        }
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
        return new int[]{start, end};
    }

    private static List<int[]> partsOutsideComments(String content) {
        List<int[]> parts = new ArrayList<>();
        Matcher comments = COMMENT.matcher(content);
        int from = 0;
        while (comments.find()) {
            parts.add(new int[]{from, comments.start()});
            from = comments.end();
        }
        parts.add(new int[]{from, content.length()});
        return parts;
    }

    // --------
    // Lists --
    // --------

    /** The names in a list, whatever separates them. */
    public static List<String> items(String value) {
        return LIST_ITEM.matcher(value).results().map(r -> r.group()).toList();
    }

    /**
     * Sets the names of a list. Names that stay keep their place, lines and comments.
     *
     * @param separator used if the list has none yet
     */
    public static Edit setItems(String text, Element element, List<String> items, String separator) {
        List<int[]> old = new ArrayList<>();
        if (!element.selfClosing(text)) {
            String content = element.content(text);
            for (int[] part : partsOutsideComments(content)) {
                Matcher matcher = LIST_ITEM.matcher(content.substring(part[0], part[1]));
                while (matcher.find()) {
                    int offset = element.contentStart() + part[0];
                    old.add(new int[]{offset + matcher.start(), offset + matcher.end()});
                }
            }
        }
        if (old.isEmpty()) return setValue(text, element, String.join(separator, items));
        String between = separatorOf(text, old, separator);
        int prefix = 0, suffix = 0;
        int shorter = Math.min(old.size(), items.size());
        while (prefix < shorter && same(text, old.get(prefix), items.get(prefix))) prefix++;
        while (suffix < shorter - prefix && same(text, old.get(old.size() - 1 - suffix),
                items.get(items.size() - 1 - suffix))) suffix++;
        List<String> added = items.subList(prefix, items.size() - suffix).stream().map(XmlEdits::escape).toList();
        int removed = old.size() - prefix - suffix;
        String joined = String.join(between, added);
        if (removed == 0) {
            if (added.isEmpty()) return new Edit(old.getFirst()[0], old.getFirst()[0], "");
            if (prefix > 0) return new Edit(old.get(prefix - 1)[1], old.get(prefix - 1)[1], between + joined);
            return new Edit(old.getFirst()[0], old.getFirst()[0], joined + between);
        }
        int start = old.get(prefix)[0], end = old.get(prefix + removed - 1)[1];
        if (added.isEmpty()) {
            // One separator goes with the names
            if (suffix > 0) while (isSeparator(text.charAt(end))) end++;
            else if (prefix > 0) while (isSeparator(text.charAt(start - 1))) start--;
        }
        return new Edit(start, end, joined);
    }

    private static boolean same(String text, int[] item, String name) {
        return text.substring(item[0], item[1]).equals(escape(name));
    }

    private static String separatorOf(String text, List<int[]> items, String standard) {
        // The last one is the closest to where names are usually added
        for (int i = items.size() - 1; i > 0; i--) {
            String between = text.substring(items.get(i - 1)[1], items.get(i)[0]);
            if (!between.isEmpty() && between.chars().allMatch(c -> isSeparator((char) c))) return between;
        }
        int line = text.lastIndexOf('\n', items.getFirst()[0]) + 1;
        String before = text.substring(line, items.getFirst()[0]);
        // A single name on a line of its own
        return line > 0 && before.isBlank() ? standard.stripTrailing() + "\n" + before : standard;
    }

    private static boolean isSeparator(char c) {
        return c == ',' || c == '|' || Character.isWhitespace(c);
    }

    // -------
    // Tags --
    // -------

    /**
     * Adds tags to an object, behind the last tag of the same name or else at the end.
     *
     * @param object any element that holds other elements
     */
    public static List<Edit> addTags(String text, Element object, List<Tag> tags) {
        String indent = childIndent(text, object);
        List<Edit> edits = new ArrayList<>();
        StringBuilder atEnd = new StringBuilder();
        for (Tag tag : tags) {
            List<Element> same = object.childrenNamed(tag.name);
            String line = "\n" + indent + element(tag.name, escape(tag.value));
            if (same.isEmpty()) atEnd.append(line);
            else edits.add(new Edit(same.getLast().end(), same.getLast().end(), line));
        }
        if (!atEnd.isEmpty()) edits.add(addContent(text, object, atEnd.toString()));
        return edits;
    }

    /** Adds text at the end of an element, before the line of its end tag. */
    public static Edit addContent(String text, Element object, String content) {
        String closing = "\n" + indentOf(text, object.start());
        if (object.selfClosing(text)) {
            return new Edit(object.contentStart() - 2, object.contentStart(),
                    ">" + content + closing + "</" + object.tag() + ">");
        }
        int at = object.contentEnd();
        while (at > object.contentStart() && Character.isWhitespace(text.charAt(at - 1))) at--;
        boolean sameLine = !text.substring(at, object.contentEnd()).contains("\n");
        return new Edit(at, sameLine ? object.contentEnd() : at, sameLine ? content + closing : content);
    }

    /** Removes an element, with its line if there is nothing else on it. */
    public static Edit remove(String text, Element element) {
        int start = element.start(), end = element.end();
        while (start > 0 && isBlank(text.charAt(start - 1))) start--;
        while (end < text.length() && isBlank(text.charAt(end))) end++;
        boolean ownStart = start == 0 || text.charAt(start - 1) == '\n';
        boolean ownEnd = end == text.length() || text.charAt(end) == '\n';
        if (ownStart && ownEnd) return new Edit(Math.max(0, start - 1), end, "");
        return new Edit(element.start(), element.end(), "");
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t' || c == '\r';
    }

    // ----------
    // Objects --
    // ----------

    /** Changes the name of an object. */
    public static Edit rename(String text, Element object, String name) {
        Matcher attribute = Pattern.compile("(?i)\\sname\\s*=\\s*([\"'])(.*?)\\1", Pattern.DOTALL)
                .matcher(text).region(object.start(), object.contentStart());
        if (!attribute.find()) throw new IllegalArgumentException("No Name attribute in " + object.tag());
        return new Edit(attribute.start(2), attribute.end(2), escape(name).replace("\"", "&quot;"));
    }

    /** Changes the tag of an element. */
    public static List<Edit> changeTag(String text, Element element, String tag) {
        List<Edit> edits = new ArrayList<>();
        int length = element.tag().length();
        edits.add(new Edit(element.start() + 1, element.start() + 1 + length, tag));
        if (text.startsWith("</", element.contentEnd())) {
            int at = element.contentEnd() + 2;
            edits.add(new Edit(at, at + length, tag));
        }
        return edits;
    }

    /** The text of a new object, without the indentation of its first line. */
    public static String object(String tag, String name, List<Tag> tags, String indent) {
        StringBuilder object = new StringBuilder("<").append(tag).append(" Name=\"")
                .append(escape(name).replace("\"", "&quot;")).append("\">");
        for (Tag each : tags) {
            object.append('\n').append(indent).append('\t').append(element(each.name, escape(each.value)));
        }
        return object.append('\n').append(indent).append("</").append(tag).append('>').toString();
    }

    /** Adds the text of an object at the end of a file, or returns null if the file has no root element. */
    public static Edit addObject(String text, String object) {
        Element root = XmlOutline.of(text).root();
        return root == null ? null : addContent(text, root, "\n\n" + childIndent(text, root) + object);
    }

    // -------
    // Text --
    // -------

    /** The space in front of the tags of an element. */
    public static String childIndent(String text, Element object) {
        return object.children().isEmpty() ? indentOf(text, object.start()) + "\t"
                : indentOf(text, object.children().getFirst().start());
    }

    private static String indentOf(String text, int position) {
        int line = text.lastIndexOf('\n', position - 1) + 1;
        int end = line;
        while (end < position && isBlank(text.charAt(end))) end++;
        return text.substring(line, end);
    }

    private static String element(String tag, String content) {
        return "<" + tag + ">" + content + "</" + tag + ">";
    }

    public static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;");
    }

    private static String unescape(String value) {
        return !value.contains("&") ? value : value.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&amp;", "&");
    }
}
