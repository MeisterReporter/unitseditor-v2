package org.rawedit.unitseditor.docs;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Finds tags that are not closed or closed twice. The game reads such files up to the mistake or puts everything behind
 * it into the wrong object.
 */
final class XmlStructure {

    /**
     * @param offset  the place of the name in the text
     * @param closing whether it is an end tag without a start, else a start without an end
     */
    record Mistake(String tag, int offset, boolean closing) {
    }

    private record Open(String name, int offset) {
    }

    private static final int MAX = 20;

    private XmlStructure() {
    }

    static List<Mistake> check(String text) {
        List<Mistake> mistakes = new ArrayList<>();
        Deque<Open> open = new ArrayDeque<>();
        int i = 0;
        while (mistakes.size() < MAX && (i = text.indexOf('<', i)) >= 0) {
            if (text.startsWith("<!--", i)) {
                int end = text.indexOf("-->", i + 4);
                if (end < 0) {
                    mistakes.add(new Mistake("!--", i, false));
                    return mistakes;
                }
                i = end + 3;
                continue;
            }
            char next = i + 1 < text.length() ? text.charAt(i + 1) : ' ';
            if (next == '?' || next == '!') {
                i = after(text, i);
                continue;
            }
            boolean closing = next == '/';
            int start = i + (closing ? 2 : 1), end = start;
            while (end < text.length() && isNameChar(text.charAt(end))) end++;
            if (end == start) {
                i++;
                continue;
            }
            String name = text.substring(start, end);
            int tagEnd = after(text, i);
            if (!closing) {
                if (text.charAt(tagEnd - 2) != '/' || text.charAt(tagEnd - 1) != '>') open.push(new Open(name, start));
            } else {
                close(open, name, start, mistakes);
            }
            i = tagEnd;
        }
        while (!open.isEmpty() && mistakes.size() < MAX) {
            Open left = open.pop();
            mistakes.add(new Mistake(left.name, left.offset, false));
        }
        return mistakes;
    }

    private static void close(Deque<Open> open, String name, int offset, List<Mistake> mistakes) {
        if (!open.isEmpty() && open.peek().name.equalsIgnoreCase(name)) {
            open.pop();
            return;
        }
        String wanted = name.toLowerCase(Locale.ROOT);
        if (open.stream().noneMatch(o -> o.name.toLowerCase(Locale.ROOT).equals(wanted))) {
            // <Max_Speed>1</Max_Sped>: one mistake, not two
            if (!open.isEmpty() && TagValidator.nearest(name, List.of(open.peek().name)) != null) open.pop();
            mistakes.add(new Mistake(name, offset, true));
            return;
        }
        while (!open.peek().name.equalsIgnoreCase(name)) {
            Open left = open.pop();
            mistakes.add(new Mistake(left.name, left.offset, false));
        }
        open.pop();
    }

    /** The position behind a tag, or behind its name if it has no end. */
    private static int after(String text, int start) {
        char quote = 0;
        for (int i = start + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '>') {
                return i + 1;
            } else if (c == '<') {
                return i;
            }
        }
        return text.length();
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == ':';
    }
}
