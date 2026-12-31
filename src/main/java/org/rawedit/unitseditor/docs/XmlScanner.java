package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads XML the way the game does: tolerant to unclosed elements, wrong nesting and stray characters, and with the
 * position of everything it finds. It is used where a normal parser would refuse a file that is being edited.
 */
public final class XmlScanner {

    /**
     * What stands at a position of the text.
     */
    public enum Place {
        TAG_NAME, CLOSING_TAG, ATTRIBUTE_NAME, ATTRIBUTE_VALUE, TEXT, COMMENT, OTHER
    }

    /**
     * @param path      enclosing elements, the root first. For a tag name or attribute without the element itself, for
     *                  text including the element that holds it.
     * @param element   element the position belongs to, or null
     * @param word      word at the position, possibly empty
     * @param start     start of the word
     * @param end       end of the word
     * @param attribute name of the attribute the position belongs to, or null
     */
    public record Location(Place place, List<String> path, String element, String word, int start, int end,
                           String attribute) {
        /**
         * The part of the word before the position.
         */
        public String prefix(int position) {
            return word.substring(0, Math.max(0, Math.min(word.length(), position - start)));
        }
    }

    /**
     * An element of the text.
     *
     * @param path        enclosing elements, the root first
     * @param value       text of the element without comments, stripped
     * @param valueStart  position of the first character of the value, or of the end of the opening tag
     * @param hasChildren whether it holds other elements
     * @param start       position of the opening angle bracket
     */
    public record Element(List<String> path, String name, Map<String, String> attributes, String value, int start,
                          int valueStart, boolean hasChildren) {
    }

    public interface Handler {
        void element(Element element);

        /**
         * @param start position of the comment
         * @param end   position behind the comment
         */
        default void comment(String text, int start, int end) {
        }
    }

    private static final class Open {
        final String name;
        final int start;
        final List<String> path;
        final Map<String, String> attributes;
        final StringBuilder text = new StringBuilder();
        int valueStart = -1;
        boolean children;

        Open(String name, int start, List<String> path, Map<String, String> attributes) {
            this.name = name;
            this.start = start;
            this.path = path;
            this.attributes = attributes;
        }
    }

    private XmlScanner() {
    }

    /**
     * Reports every element when it is closed, so children come before their parent.
     */
    public static void scan(String text, Handler handler) {
        List<Open> stack = new ArrayList<>();
        List<String> path = List.of();
        // Most elements share their path with the one before, so the lists are reused
        Map<List<String>, List<String>> paths = new HashMap<>();
        int length = text.length();
        int pos = 0;
        while (pos < length) {
            int open = text.indexOf('<', pos);
            if (open < 0) open = length;
            if (open > pos && !stack.isEmpty()) addText(stack.getLast(), text, pos, open);
            if (open == length) break;
            if (text.startsWith("<!--", open)) {
                int end = text.indexOf("-->", open + 4);
                int next = end < 0 ? length : end + 3;
                handler.comment(text.substring(open + 4, end < 0 ? length : end), open, next);
                pos = next;
            } else if (text.startsWith("<![CDATA[", open)) {
                int end = text.indexOf("]]>", open + 9);
                if (!stack.isEmpty()) addText(stack.getLast(), text, open + 9, end < 0 ? length : end);
                pos = end < 0 ? length : end + 3;
            } else if (text.startsWith("<?", open) || text.startsWith("<!", open)) {
                pos = tagEnd(text, open) + 1;
            } else if (text.startsWith("</", open)) {
                int end = tagEnd(text, open);
                if (!stack.isEmpty()) {
                    // The game closes the innermost element whatever the name says
                    Open element = stack.removeLast();
                    report(handler, element);
                    path = element.path;
                }
                pos = end + 1;
            } else if (open + 1 < length && isNameStart(text.charAt(open + 1))) {
                int end = tagEnd(text, open);
                int nameEnd = open + 1;
                while (nameEnd < end && isNameChar(text.charAt(nameEnd))) nameEnd++;
                String name = text.substring(open + 1, nameEnd);
                boolean closed = end > open && end <= length && text.charAt(Math.min(end, length) - 1) == '/';
                if (!stack.isEmpty()) stack.getLast().children = true;
                Open element = new Open(name, open, path, attributes(text, nameEnd, Math.min(end, length)));
                if (closed) {
                    element.valueStart = Math.min(end + 1, length);
                    report(handler, element);
                } else {
                    stack.add(element);
                    List<String> inner = new ArrayList<>(path.size() + 1);
                    inner.addAll(path);
                    inner.add(name);
                    path = paths.computeIfAbsent(inner, List::copyOf);
                }
                pos = end + 1;
            } else {
                if (!stack.isEmpty()) addText(stack.getLast(), text, open, open + 1);
                pos = open + 1;
            }
        }
        while (!stack.isEmpty()) report(handler, stack.removeLast());
    }

    /**
     * An item of a value and where it stands in the text.
     */
    public record Item(String text, int offset) {
    }

    /**
     * The items of a value that begins at a position, without the comments between them. A value ends at the next tag.
     */
    public static List<Item> items(String text, int valueStart) {
        List<Item> items = new ArrayList<>();
        int i = valueStart, length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            if (c == '<') {
                if (!text.startsWith("<!--", i)) break;
                int end = text.indexOf("-->", i + 4);
                i = end < 0 ? length : end + 3;
            } else if (Character.isWhitespace(c) || c == ',' || c == '|') {
                i++;
            } else {
                int start = i;
                while (i < length && !Character.isWhitespace(c = text.charAt(i)) && c != ',' && c != '|' && c != '<') i++;
                items.add(new Item(text.substring(start, i), start));
            }
        }
        return items;
    }

    private static void addText(Open element, String text, int start, int end) {
        if (element.valueStart < 0) {
            int i = start;
            while (i < end && Character.isWhitespace(text.charAt(i))) i++;
            if (i == end) return;
            element.valueStart = i;
        }
        element.text.append(text, start, end);
    }

    private static void report(Handler handler, Open e) {
        handler.element(new Element(e.path, e.name, e.attributes, e.text.toString().strip(), e.start,
                e.valueStart < 0 ? e.start : e.valueStart, e.children));
    }

    /**
     * Position of the closing bracket of the tag that starts at {@code open}. Brackets inside quotes do not count,
     * unless a line ends before the quote does.
     */
    private static int tagEnd(String text, int open) {
        char quote = 0;
        int quoteStart = 0;
        for (int i = open + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
                else if (c == '\n' || c == '<') {
                    // Unclosed quote: look again without it
                    int end = text.indexOf('>', quoteStart);
                    return end < 0 ? text.length() : end;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
                quoteStart = i;
            } else if (c == '>') {
                return i;
            } else if (c == '<') {
                return i - 1;
            }
        }
        return text.length();
    }

    private static Map<String, String> attributes(String text, int start, int end) {
        int i = start;
        while (i < end && Character.isWhitespace(text.charAt(i))) i++;
        if (i >= end || text.charAt(i) == '/') return Map.of();
        Map<String, String> result = new LinkedHashMap<>();
        while (i < end) {
            while (i < end && !isNameStart(text.charAt(i))) i++;
            int nameStart = i;
            while (i < end && isNameChar(text.charAt(i))) i++;
            if (nameStart == i) break;
            String name = text.substring(nameStart, i);
            while (i < end && Character.isWhitespace(text.charAt(i))) i++;
            String value = "";
            if (i < end && text.charAt(i) == '=') {
                i++;
                while (i < end && Character.isWhitespace(text.charAt(i))) i++;
                if (i < end && (text.charAt(i) == '"' || text.charAt(i) == '\'')) {
                    int close = text.indexOf(text.charAt(i), i + 1);
                    if (close < 0 || close > end) close = end;
                    value = text.substring(i + 1, close);
                    i = close + 1;
                }
            }
            result.put(name, value);
        }
        return result;
    }

    /**
     * Finds out what stands at a position. Works on incomplete text such as {@code <Max_Sp}.
     */
    public static Location locate(String text, int position) {
        int pos = Math.max(0, Math.min(position, text.length()));
        List<String> path = new ArrayList<>();
        int i = 0;
        while (true) {
            int open = text.indexOf('<', i);
            if (open < 0 || open >= pos) break;
            if (text.startsWith("<!--", open)) {
                int end = text.indexOf("-->", open + 4);
                if (end < 0 || end + 3 > pos) return word(text, pos, Place.COMMENT, path, last(path), null);
                i = end + 3;
                continue;
            }
            if (text.startsWith("<![CDATA[", open)) {
                int end = text.indexOf("]]>", open + 9);
                if (end < 0 || end >= pos) return word(text, pos, Place.TEXT, path, last(path), null);
                i = end + 3;
                continue;
            }
            int end = tagEnd(text, open);
            if (text.startsWith("<?", open) || text.startsWith("<!", open)) {
                if (end >= pos) return word(text, pos, Place.OTHER, path, null, null);
            } else if (text.startsWith("</", open)) {
                if (end >= pos) return word(text, pos, Place.CLOSING_TAG, path, last(path), null);
                if (!path.isEmpty()) path.removeLast();
            } else if (open + 1 == text.length() || !isNameStart(text.charAt(open + 1))) {
                if (open + 1 == pos) return new Location(Place.TAG_NAME, List.copyOf(path), "", "", pos, pos, null);
                i = open + 1;
                continue;
            } else {
                int nameEnd = open + 1;
                while (nameEnd < text.length() && isNameChar(text.charAt(nameEnd))) nameEnd++;
                String name = text.substring(open + 1, nameEnd);
                if (pos <= nameEnd) {
                    return new Location(Place.TAG_NAME, List.copyOf(path), name, name, open + 1, nameEnd, null);
                }
                if (end >= pos) return inTag(text, nameEnd, pos, path, name);
                if (end == 0 || text.charAt(Math.min(end, text.length()) - 1) != '/') path.add(name);
            }
            i = end + 1;
        }
        return word(text, pos, Place.TEXT, path, last(path), null);
    }

    private static Location inTag(String text, int nameEnd, int pos, List<String> path, String element) {
        char quote = 0;
        int nameStart = -1, nameStop = -1;
        for (int i = nameEnd; i < pos; i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (isNameChar(c)) {
                if (nameStart < 0 || nameStop >= 0) {
                    nameStart = i;
                    nameStop = -1;
                }
            } else if (nameStart >= 0 && nameStop < 0) {
                nameStop = i;
            }
        }
        if (quote == 0) return word(text, pos, Place.ATTRIBUTE_NAME, path, element, null);
        String attribute = nameStart < 0 ? null : text.substring(nameStart, nameStop < 0 ? pos : nameStop);
        return word(text, pos, Place.ATTRIBUTE_VALUE, path, element, attribute);
    }

    private static Location word(String text, int pos, Place place, List<String> path, String element,
                                 String attribute) {
        int start = pos, end = pos;
        while (start > 0 && !isDelimiter(text.charAt(start - 1))) start--;
        while (end < text.length() && !isDelimiter(text.charAt(end))) end++;
        return new Location(place, List.copyOf(path), element, text.substring(start, end), start, end, attribute);
    }

    private static String last(List<String> path) {
        return path.isEmpty() ? null : path.getLast();
    }

    /**
     * Characters between the items of a value. The game separates lists with commas, spaces or {@code |}.
     */
    public static boolean isDelimiter(char c) {
        return Character.isWhitespace(c) || c == '<' || c == '>' || c == '"' || c == '\'' || c == '=' || c == ','
                || c == '|';
    }

    private static boolean isNameStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == ':';
    }
}
