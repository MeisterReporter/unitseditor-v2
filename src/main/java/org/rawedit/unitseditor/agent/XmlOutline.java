package org.rawedit.unitseditor.agent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * The objects of an EaW XML file and their tags with their positions in the text.
 * <p>
 * Edits are made in the text at these positions, so comments, order and formatting of everything else stay as they are.
 * The scanner is more tolerant than an XML parser, as the game's own files are not always well-formed: an unclosed tag
 * ends where its parent ends.
 */
public final class XmlOutline {

    /**
     * An element.
     *
     * @param tag          its name as written
     * @param name         the value of its {@code Name} attribute, or {@code null}
     * @param start        offset of {@code <}
     * @param contentStart offset after the start tag
     * @param contentEnd   offset of the end tag, equal to {@code contentStart} for an empty element
     * @param end          offset after the end tag
     * @param children     the child elements, only filled down to an object's tags
     */
    public record Element(String tag, String name, int start, int contentStart, int contentEnd, int end,
                          List<Element> children) {

        public String content(String text) {
            return text.substring(contentStart, contentEnd);
        }

        /**
         * The value without comments and surrounding space, with lists on one line.
         */
        public String value(String text) {
            return content(text).replaceAll("(?s)<!--.*?-->", "").trim().replaceAll("\\s*[\\r\\n]+\\s*", " ");
        }

        public List<Element> childrenNamed(String tag) {
            return children.stream().filter(c -> c.tag.equalsIgnoreCase(tag)).toList();
        }

        public boolean selfClosing(String text) {
            return end == contentStart && text.startsWith("/>", contentStart - 2);
        }
    }

    private static final class Open {
        final String tag;
        final String name;
        final int start;
        final int contentStart;
        final List<Element> children = new ArrayList<>();

        Open(String tag, String name, int start, int contentStart) {
            this.tag = tag;
            this.name = name;
            this.start = start;
            this.contentStart = contentStart;
        }

        Element close(int contentEnd, int end) {
            return new Element(tag, name, start, contentStart, contentEnd, end, children);
        }
    }

    private final List<Element> roots = new ArrayList<>();

    private XmlOutline() {
    }

    public static XmlOutline of(String text) {
        XmlOutline outline = new XmlOutline();
        Deque<Open> open = new ArrayDeque<>();
        int i = 0;
        while ((i = text.indexOf('<', i)) >= 0) {
            if (text.startsWith("<!--", i)) {
                i = after(text, "-->", i + 4);
            } else if (text.startsWith("<![CDATA[", i)) {
                i = after(text, "]]>", i + 9);
            } else if (text.startsWith("<?", i) || text.startsWith("<!", i)) {
                i = after(text, ">", i + 2);
            } else if (text.startsWith("</", i)) {
                int end = after(text, ">", i + 2);
                String tag = text.substring(i + 2, Math.max(i + 2, end - 1)).trim();
                if (open.stream().anyMatch(o -> o.tag.equalsIgnoreCase(tag))) {
                    while (true) {
                        Open last = open.pop();
                        boolean match = last.tag.equalsIgnoreCase(tag);
                        outline.add(open, last.close(i, match ? end : i));
                        if (match) break;
                    }
                }
                i = end;
            } else {
                int end = endOfTag(text, i + 1);
                boolean empty = end >= 2 && text.charAt(end - 1) == '>' && text.charAt(end - 2) == '/';
                String inner = text.substring(i + 1, Math.max(i + 1, end - (empty ? 2 : 1)));
                int space = 0;
                while (space < inner.length() && !Character.isWhitespace(inner.charAt(space))) space++;
                if (space == 0) {
                    i++; // A stray <
                    continue;
                }
                Open element = new Open(inner.substring(0, space), nameAttribute(inner), i, end);
                if (empty) outline.add(open, element.close(end, end));
                else open.push(element);
                i = end;
            }
        }
        while (!open.isEmpty()) {
            Open last = open.pop();
            outline.add(open, last.close(text.length(), text.length()));
        }
        return outline;
    }

    private void add(Deque<Open> open, Element element) {
        if (open.isEmpty()) roots.add(element);
        else open.peek().children.add(element);
    }

    private static int after(String text, String token, int from) {
        int i = text.indexOf(token, from);
        return i < 0 ? text.length() : i + token.length();
    }

    /** The offset after the {@code >} that closes a tag, ignoring those inside of quotes. */
    private static int endOfTag(String text, int from) {
        char quote = 0;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i + 1;
            }
        }
        return text.length();
    }

    private static String nameAttribute(String inner) {
        java.util.regex.Matcher m = NAME.matcher(inner);
        return m.find() ? (m.group(1) != null ? m.group(1) : m.group(2)).trim() : null;
    }

    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile(
            "\\sname\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * The root element, or {@code null} for a text without one.
     */
    public Element root() {
        return roots.isEmpty() ? null : roots.getFirst();
    }

    /**
     * The named objects of the file in their order.
     */
    public List<Element> objects() {
        List<Element> result = new ArrayList<>();
        for (Element root : roots) {
            for (Element child : root.children) if (child.name != null) result.add(child);
        }
        return result;
    }

    /**
     * Finds an object by its name without case.
     *
     * @return the object or {@code null}
     */
    public Element object(String name) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        for (Element object : objects()) if (object.name.toLowerCase(Locale.ROOT).equals(key)) return object;
        return null;
    }

    public static int lineOf(String text, int offset) {
        int line = 1;
        for (int i = 0; i < offset; i++) if (text.charAt(i) == '\n') line++;
        return line;
    }
}
