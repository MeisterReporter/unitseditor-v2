package org.rawedit.unitseditor.util;

import org.fxmisc.richtext.CodeArea;
import org.rawedit.unitseditor.data.XmlContext;

public final class EditorUtil {

    public static String getLuaWordAtPosition(CodeArea codeArea, int pos) {
        String text = codeArea.getText();
        if (text == null || text.isEmpty()) return "";
        int start = pos;
        int end = pos;
        if (start > 0 && start == text.length()) start = text.length() - 1;
        while (start > 0 && isLuaIdChar(text.charAt(start - 1))) start--;
        while (end < text.length() && isLuaIdChar(text.charAt(end))) end++;
        if (start >= end) return "";
        return text.substring(start, end);
    }

    public static String getXmlWordAtPosition(CodeArea codeArea, int position) {
        String text = codeArea.getText();
        int start = position;
        int end = position;

        while (start > 0 && !isXMLDelimiter(text.charAt(start - 1))) {
            start--;
        }
        while (end < text.length() && !isXMLDelimiter(text.charAt(end))) {
            end++;
        }

        return text.substring(start, end);
    }

    public static String getWordAtPosition(CodeArea codeArea, int position) {
        String text = codeArea.getText();
        int start = position;
        int end = position;

        while (start > 0 && Character.isJavaIdentifierPart(text.charAt(start - 1))) {
            start--;
        }
        while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) {
            end++;
        }

        return text.substring(start, end);
    }

    public static Object[] findOuterTag(CodeArea codeArea, int index) {
        String text = codeArea.getText();
        int len = text.length();
        if (index < 0) index = 0;
        if (index > len) index = len;

        java.util.Deque<String> nameStack = new java.util.ArrayDeque<>();
        java.util.Deque<Integer> startStack = new java.util.ArrayDeque<>();

        int pos = 0;
        while (true) {
            int open = text.indexOf('<', pos);
            if (open == -1 || open >= index) break;

            // handle comments, CDATA and processing instructions and doctypes
            if (text.startsWith("<!--", open)) {
                int end = text.indexOf("-->", open + 4);
                pos = (end == -1) ? len : end + 3;
                continue;
            }
            if (text.startsWith("<![CDATA[", open)) {
                int end = text.indexOf("]]>", open + 9);
                pos = (end == -1) ? len : end + 3;
                continue;
            }
            if (text.startsWith("<?", open) || text.startsWith("<!DOCTYPE", open) || text.startsWith("<!")) {
                int j = open + 1;
                boolean inQuote = false;
                char quote = 0;
                while (j < len) {
                    char c = text.charAt(j);
                    if (inQuote) {
                        if (c == quote) inQuote = false;
                    } else {
                        if (c == '"' || c == '\'') {
                            inQuote = true;
                            quote = c;
                        } else if (c == '>') break;
                    }
                    j++;
                }
                pos = (j < len) ? j + 1 : len;
                continue;
            }

            // find tag end respecting quotes
            int j = open + 1;
            boolean inQuote = false;
            char quote = 0;
            while (j < len) {
                char c = text.charAt(j);
                if (inQuote) {
                    if (c == quote) inQuote = false;
                } else {
                    if (c == '"' || c == '\'') {
                        inQuote = true;
                        quote = c;
                    } else if (c == '>') {
                        break;
                    }
                }
                j++;
            }
            int tagEnd = (j < len) ? j : len - 1; // index of '>' or last char

            if (open + 1 <= tagEnd) {
                char next = text.charAt(open + 1);
                if (next == '/') {
                    // closing tag
                    int nameStart = open + 2;
                    int nameEnd = nameStart;
                    while (nameEnd <= tagEnd) {
                        char c = text.charAt(nameEnd);
                        if (Character.isWhitespace(c) || c == '>') break;
                        nameEnd++;
                    }
                    String name = text.substring(nameStart, Math.max(nameStart, Math.min(nameEnd, len)));
                    // pop matching open tag (well-formed assumption: top should match)
                    if (!nameStack.isEmpty()) {
                        // pop until match (robust)
                        while (!nameStack.isEmpty()) {
                            String top = nameStack.peekLast();
                            nameStack.pollLast();
                            startStack.pollLast();
                            if (top.equals(name)) break;
                        }
                    }
                } else {
                    // opening tag (could be self-closing)
                    int nameStart = open + 1;
                    while (nameStart <= tagEnd && Character.isWhitespace(text.charAt(nameStart))) nameStart++;
                    int nameEnd = nameStart;
                    while (nameEnd <= tagEnd) {
                        char c = text.charAt(nameEnd);
                        if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                        nameEnd++;
                    }
                    if (nameEnd > nameStart) {
                        // check self-closing (look before tagEnd for '/')
                        boolean selfClosing = false;
                        int scan = tagEnd - 1;
                        while (scan > open && Character.isWhitespace(text.charAt(scan))) scan--;
                        if (scan > open && text.charAt(scan) == '/') selfClosing = true;

                        if (!selfClosing) {
                            String name = text.substring(nameStart, Math.min(nameEnd, len));
                            nameStack.addLast(name);
                            startStack.addLast(open);
                        }
                    }
                }
            }

            pos = tagEnd + 1;
        }

        if (nameStack.isEmpty()) {
            return new Object[]{null, new int[]{-1, -1}};
        }

        // innermost open tag that contains the index
        String targetName = nameStack.peekLast();
        int openIndex = startStack.peekLast();

        // find matching closing tag after index, taking nesting of same-name tags into account
        int searchPos = index;
        int depth = 1;
        while (searchPos < len) {
            int open = text.indexOf('<', searchPos);
            if (open == -1) break;

            // skip comments/CDATA/PI/doctype like above
            if (text.startsWith("<!--", open)) {
                int end = text.indexOf("-->", open + 4);
                searchPos = (end == -1) ? len : end + 3;
                continue;
            }
            if (text.startsWith("<![CDATA[", open)) {
                int end = text.indexOf("]]>", open + 9);
                searchPos = (end == -1) ? len : end + 3;
                continue;
            }
            if (text.startsWith("<?", open) || text.startsWith("<!DOCTYPE", open) || text.startsWith("<!")) {
                int j = open + 1;
                boolean inQuote2 = false;
                char quote2 = 0;
                while (j < len) {
                    char c = text.charAt(j);
                    if (inQuote2) {
                        if (c == quote2) inQuote2 = false;
                    } else {
                        if (c == '"' || c == '\'') {
                            inQuote2 = true;
                            quote2 = c;
                        } else if (c == '>') break;
                    }
                    j++;
                }
                searchPos = (j < len) ? j + 1 : len;
                continue;
            }

            // determine if this is open or close tag and get name
            if (open + 1 < len) {
                char next = text.charAt(open + 1);
                // find tag end respecting quotes
                int j = open + 1;
                boolean inQuote3 = false;
                char quote3 = 0;
                while (j < len) {
                    char c = text.charAt(j);
                    if (inQuote3) {
                        if (c == quote3) inQuote3 = false;
                    } else {
                        if (c == '"' || c == '\'') {
                            inQuote3 = true;
                            quote3 = c;
                        } else if (c == '>') break;
                    }
                    j++;
                }
                int tagEnd = (j < len) ? j : len - 1;

                if (next == '/') {
                    int nameStart = open + 2;
                    int nameEnd = nameStart;
                    while (nameEnd <= tagEnd) {
                        char c = text.charAt(nameEnd);
                        if (Character.isWhitespace(c) || c == '>') break;
                        nameEnd++;
                    }
                    String name = text.substring(nameStart, Math.max(nameStart, Math.min(nameEnd, len)));
                    if (name.equals(targetName)) {
                        depth--;
                        if (depth == 0) {
                            // return open start and closing tag end (inclusive -> exclusive)
                            int closeEnd = (j < len) ? j + 1 : len;
                            return new Object[]{targetName, new int[]{openIndex, closeEnd}};
                        }
                    }
                } else {
                    // opening: get name and check for self-closing
                    int nameStart = open + 1;
                    while (nameStart <= tagEnd && Character.isWhitespace(text.charAt(nameStart))) nameStart++;
                    int nameEnd = nameStart;
                    while (nameEnd <= tagEnd) {
                        char c = text.charAt(nameEnd);
                        if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                        nameEnd++;
                    }
                    if (nameEnd > nameStart) {
                        String name = text.substring(nameStart, Math.min(nameEnd, len));
                        // check self-closing
                        int scan = tagEnd - 1;
                        while (scan > open && Character.isWhitespace(text.charAt(scan))) scan--;
                        boolean selfClosing = scan > open && text.charAt(scan) == '/';
                        if (!selfClosing && name.equals(targetName)) {
                            depth++;
                        }
                    }
                }
                searchPos = tagEnd + 1;
            } else {
                searchPos = open + 1;
            }
        }

        // no closing tag found
        return new Object[]{targetName, new int[]{openIndex, -1}};
    }

    /**
     * Determine context at the given insertion index in the CodeArea. The algorithm is used to determine if the
     * insertion point is inside a tag or attribute.
     * <p>
     * <b>The algorithm:</b>
     * <ol>
     *     <li>Clamp index into valid range.</li>
     *     <li>Find the word start and end by scanning until a delimiter is found (quote, '<', '>').</li>
     *     <li>Inspect the immediate relevant characters left of the word and right of the word.</li>
     *     <li>
     *         Apply simple rules:
     *         <ul>
     *             <li>if both adjacent delimiters are quotes -> inside attribute value</li>
     *             <li>if left is '>' and right is '<' -> between tags</li>
     *             <li>if left is '<' or right is '>' -> inside tag markup</li>
     *             <li>otherwise fallback to "text"</li>
     *         </ul>
     *     </li>
     *     <li></li>
     * </ol>
     *
     * @param codeArea The CodeArea to analyze.
     * @param index    The insertion index.
     *
     * @return The detected XmlContext either {@link XmlContext#TEXT}, {@link XmlContext#ATTRIBUTE},
     *         {@link XmlContext#TAG}.
     */
    public static XmlContext detectXMLContext(CodeArea codeArea, int index) {
        String text = codeArea.getText();
        int len = text.length();
        if (index < 0) index = 0;
        if (index > len) index = len;

        // find word start (stop at quote, <, > or whitespace)
        int start = index;
        while (start > 0) {
            char c = text.charAt(start - 1);
            if (c == '"' || c == '\'' || c == '<' || c == '>') break;
            start--;
        }

        // find word end (stop at quote, <, > or whitespace)
        int end = index;
        while (end < len) {
            char c = text.charAt(end);
            if (c == '"' || c == '\'' || c == '<' || c == '>') break;
            end++;
        }

        // immediate relevant characters
        char left = '\0';
        int li = start - 1;
        if (li >= 0) left = text.charAt(li);

        char right = '\0';
        if (end < len) right = text.charAt(end);

        // rules:
        // - between two quotes -> attribute value
        // - between '>' and '<' -> text content between tags
        // - left is '<' or right is '>' -> inside tag markup
        if ((left == '"' && right == '"') || (left == '\'' && right == '\'')) {
            return XmlContext.ATTRIBUTE;
        }
        if (left == '>' && right == '<') {
            return XmlContext.TAG;
        }
        if (left == '<' || right == '>') {
            return XmlContext.TEXT;
        }

        // fallback
        return XmlContext.TEXT;
    }

    public static boolean isXMLDelimiter(char c) {
        return Character.isWhitespace(c) || c == '<' || c == '>' || c == '=' || c == '"' || c == ',';
    }

    public static boolean isLuaIdChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
