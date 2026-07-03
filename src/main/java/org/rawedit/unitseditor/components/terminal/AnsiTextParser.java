package org.rawedit.unitseditor.components.terminal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a minimal subset of ANSI SGR escape codes (the ones {@link org.rawedit.logging.Logger} actually emits:
 * reset, bold/italic/underline and the 8 standard + 8 bright foreground colors) into styled text segments, so the
 * read-only terminal log view can render {@code System.out} with colors like a real terminal would. Style classes
 * are defined in {@code assets/css/terminal-log.css}.
 * <p>
 * This is intentionally not a full terminal emulator (no cursor addressing) - see {@link TerminalConsole} for why.
 */
public final class AnsiTextParser {

    // The regex must consume the leading ESC ("") control character together with the "[...m" part,
    // otherwise ESC stays in the plain text and renders as a stray box/replacement glyph in front of every line.
    private static final Pattern SGR = Pattern.compile("\\[([0-9;]*)m");

    private static final String[] FG_CLASS = {
            "ansi-fg-black", "ansi-fg-red", "ansi-fg-green", "ansi-fg-yellow",
            "ansi-fg-blue", "ansi-fg-magenta", "ansi-fg-cyan", "ansi-fg-white"
    };
    private static final String[] BRIGHT_FG_CLASS = {
            "ansi-fg-bright-black", "ansi-fg-bright-red", "ansi-fg-bright-green", "ansi-fg-bright-yellow",
            "ansi-fg-bright-blue", "ansi-fg-bright-magenta", "ansi-fg-bright-cyan", "ansi-fg-bright-white"
    };

    private AnsiTextParser() {
    }

    public record StyledSegment(String text, Collection<String> styleClasses) {
    }

    /**
     * Parses the given raw text (which may contain ANSI SGR escape sequences and stray carriage returns from
     * progress-style updates) into styled segments. Consecutive segments with the same style are not merged since
     * the caller (RichTextFX) merges adjacent equal style spans on its own.
     */
    public static List<StyledSegment> parse(String raw) {
        // A stray '\r' not part of '\r\n' is used by Logger for in-place progress updates; since this is a plain
        // scrolling log (not a real terminal grid), treat it like a newline instead of trying to emulate overwrite.
        String text = raw.replace("\r\n", "\n").replace('\r', '\n');

        List<StyledSegment> segments = new ArrayList<>();
        String fgClass = null;
        boolean bold = false;
        boolean italic = false;
        boolean underline = false;

        Matcher matcher = SGR.matcher(text);
        int lastEnd = 0;
        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                appendSegment(segments, text.substring(lastEnd, matcher.start()), fgClass, bold, italic, underline);
            }
            for (String code : matcher.group(1).split(";", -1)) {
                if (code.isEmpty()) continue;
                int n = Integer.parseInt(code);
                if (n == 0) {
                    fgClass = null;
                    bold = false;
                    italic = false;
                    underline = false;
                } else if (n == 1) {
                    bold = true;
                } else if (n == 3) {
                    italic = true;
                } else if (n == 4) {
                    underline = true;
                } else if (n == 22) {
                    bold = false;
                } else if (n == 23) {
                    italic = false;
                } else if (n == 24) {
                    underline = false;
                } else if (n == 39) {
                    fgClass = null;
                } else if (n >= 30 && n <= 37) {
                    fgClass = FG_CLASS[n - 30];
                } else if (n >= 90 && n <= 97) {
                    fgClass = BRIGHT_FG_CLASS[n - 90];
                }
            }
            lastEnd = matcher.end();
        }
        if (lastEnd < text.length()) {
            appendSegment(segments, text.substring(lastEnd), fgClass, bold, italic, underline);
        }
        return segments;
    }

    private static void appendSegment(List<StyledSegment> segments, String text, String fgClass, boolean bold,
                                       boolean italic, boolean underline) {
        if (text.isEmpty()) return;
        Collection<String> styleClasses = new LinkedHashSet<>();
        if (fgClass != null) styleClasses.add(fgClass);
        if (bold) styleClasses.add("ansi-bold");
        if (italic) styleClasses.add("ansi-italic");
        if (underline) styleClasses.add("ansi-underline");
        segments.add(new StyledSegment(text, styleClasses));
    }
}
