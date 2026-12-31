package org.rawedit.unitseditor.util;

import org.fxmisc.richtext.CodeArea;
import org.rawedit.unitseditor.data.XmlContext;
import org.rawedit.unitseditor.docs.XmlScanner;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Finds out what stands at a position in the text editors. Every method exists for a plain text as well, so that it can
 * be used without the user interface.
 */
public final class EditorUtil {

    private EditorUtil() {
    }

    public static String getLuaWordAtPosition(CodeArea codeArea, int pos) {
        return getLuaWordAtPosition(codeArea.getText(), pos);
    }

    public static String getLuaWordAtPosition(String text, int pos) {
        if (text == null || text.isEmpty()) return "";
        int start = clamp(text, pos), end = start;
        while (start > 0 && isLuaIdChar(text.charAt(start - 1))) start--;
        while (end < text.length() && isLuaIdChar(text.charAt(end))) end++;
        return text.substring(start, end);
    }

    public static String getXmlWordAtPosition(CodeArea codeArea, int position) {
        return getXmlWordAtPosition(codeArea.getText(), position);
    }

    public static String getXmlWordAtPosition(String text, int position) {
        if (text == null || text.isEmpty()) return "";
        int start = clamp(text, position), end = start;
        while (start > 0 && !isXMLDelimiter(text.charAt(start - 1))) start--;
        while (end < text.length() && !isXMLDelimiter(text.charAt(end))) end++;
        return text.substring(start, end);
    }

    private static int clamp(String text, int position) {
        return Math.max(0, Math.min(position, text.length()));
    }

    /**
     * Finds the innermost element around a position.
     *
     * @return its name and an {@code int[]} with the start of the start tag and the end of the end tag. The name is
     *         null outside all elements, a position is -1 when the tag is missing.
     */
    public static Object[] findOuterTag(CodeArea codeArea, int index) {
        return findOuterTag(codeArea.getText(), index);
    }

    /**
     * Same as {@link #findOuterTag(CodeArea, int)} for a plain text.
     */
    public static Object[] findOuterTag(String text, int index) {
        index = clamp(text, index);
        Deque<String> names = new ArrayDeque<>();
        Deque<Integer> starts = new ArrayDeque<>();
        for (int open = nextTag(text, 0); open >= 0 && open < index; open = nextTag(text, tagEnd(text, open))) {
            String name = tagName(text, open);
            if (text.startsWith("/", open + 1)) {
                // Close everything up to the matching start tag. An end tag without one is ignored.
                while (names.contains(name)) {
                    starts.removeLast();
                    if (names.removeLast().equals(name)) break;
                }
            } else if (!isSelfClosing(text, open)) {
                names.addLast(name);
                starts.addLast(open);
            }
        }
        if (names.isEmpty()) return new Object[]{null, new int[]{-1, -1}};

        String target = names.getLast();
        int start = starts.getLast(), depth = 1;
        for (int open = nextTag(text, index); open >= 0; open = nextTag(text, tagEnd(text, open))) {
            if (!tagName(text, open).equals(target)) continue;
            if (!text.startsWith("/", open + 1)) {
                if (!isSelfClosing(text, open)) depth++;
            } else if (--depth == 0) {
                return new Object[]{target, new int[]{start, tagEnd(text, open)}};
            }
        }
        return new Object[]{target, new int[]{start, -1}};
    }

    /**
     * Start of the next start or end tag, or -1. Skips comments, CDATA and declarations.
     */
    private static int nextTag(String text, int from) {
        int open = text.indexOf('<', from);
        while (open >= 0) {
            int end;
            if (text.startsWith("<!--", open)) {
                end = text.indexOf("-->", open + 4);
            } else if (text.startsWith("<![CDATA[", open)) {
                end = text.indexOf("]]>", open + 9);
            } else if (text.startsWith("<?", open) || text.startsWith("<!", open)) {
                end = tagEnd(text, open);
            } else {
                return open;
            }
            if (end < 0) return -1;
            open = text.indexOf('<', end);
        }
        return -1;
    }

    /**
     * Position behind the closing bracket of a tag. A bracket in quotes does not count.
     */
    private static int tagEnd(String text, int open) {
        char quote = 0;
        for (int i = open + 1; i < text.length(); i++) {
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

    private static String tagName(String text, int open) {
        int start = open + (text.startsWith("/", open + 1) ? 2 : 1);
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) start++;
        int end = start;
        while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end))
                || "_:-.".indexOf(text.charAt(end)) >= 0)) end++;
        return text.substring(start, end);
    }

    private static boolean isSelfClosing(String text, int open) {
        int end = tagEnd(text, open);
        return end - 2 > open && text.charAt(end - 1) == '>' && text.charAt(end - 2) == '/';
    }

    /**
     * Determines what a position in an XML text belongs to.
     *
     * @return {@link XmlContext#ATTRIBUTE} inside the value of an attribute, {@link XmlContext#TAG} in the text between
     *         two tags and {@link XmlContext#TEXT} for everything else, such as the name of a tag or a comment
     */
    public static XmlContext detectXMLContext(CodeArea codeArea, int index) {
        return detectXMLContext(codeArea.getText(), index);
    }

    /**
     * Same as {@link #detectXMLContext(CodeArea, int)} for a plain text.
     */
    public static XmlContext detectXMLContext(String text, int index) {
        return switch (XmlScanner.locate(text, index).place()) {
            case ATTRIBUTE_VALUE -> XmlContext.ATTRIBUTE;
            case TEXT -> XmlContext.TAG;
            default -> XmlContext.TEXT;
        };
    }

    /**
     * Whether a character separates words. The game accepts commas, spaces and {@code |} between the items of a list.
     */
    public static boolean isXMLDelimiter(char c) {
        return XmlScanner.isDelimiter(c);
    }

    public static boolean isLuaIdChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
