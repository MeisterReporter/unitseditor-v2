package org.rawedit.unitseditor.components.editors.common;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The text of a file together with its encoding and line endings, so that it can be written back the way it was.
 * <p>
 * The files of the game are often encoded in Windows-1252 or UTF-8, with and without byte order mark, and some mix line
 * endings. Unchanged lines keep their own ending.
 */
public final class TextContent {

    public static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    /**
     * An encoding with or without byte order mark.
     */
    public enum Encoding {
        UTF_8("UTF-8", StandardCharsets.UTF_8),
        UTF_8_BOM("UTF-8 BOM", StandardCharsets.UTF_8, 0xEF, 0xBB, 0xBF),
        UTF_16_LE("UTF-16 LE", StandardCharsets.UTF_16LE, 0xFF, 0xFE),
        UTF_16_BE("UTF-16 BE", StandardCharsets.UTF_16BE, 0xFE, 0xFF),
        ANSI("Windows-1252", WINDOWS_1252),
        /** For files with bytes that Windows-1252 does not define. */
        LATIN_1("ISO-8859-1", StandardCharsets.ISO_8859_1);

        private final String label;
        private final Charset charset;
        private final byte[] mark;

        Encoding(String label, Charset charset, int... mark) {
            this.label = label;
            this.charset = charset;
            this.mark = new byte[mark.length];
            for (int i = 0; i < mark.length; i++) {
                this.mark[i] = (byte) mark[i];
            }
        }

        public String label() {
            return label;
        }

        private boolean marks(byte[] data) {
            if (mark.length == 0 || data.length < mark.length) {
                return false;
            }
            for (int i = 0; i < mark.length; i++) {
                if (data[i] != mark[i]) {
                    return false;
                }
            }
            return true;
        }

        public boolean canEncode(String text) {
            return charset.newEncoder().canEncode(text);
        }
    }

    public enum LineEnding {
        CRLF("\r\n"), LF("\n"), CR("\r");

        private final String characters;

        LineEnding(String characters) {
            this.characters = characters;
        }
    }

    private String text;
    private Encoding encoding;
    /** The ending of new lines; also of all others unless {@link #endings} is set. */
    private LineEnding lineEnding;
    /** The ending of each line if they differ, otherwise null. */
    private List<LineEnding> endings;

    private TextContent() {
    }

    /**
     * Decodes a file. Every file can be read, and is written back identically if its text is unchanged.
     */
    public static TextContent read(byte[] data) {
        TextContent content = new TextContent();
        content.encoding = detect(data);
        int start = content.encoding.marks(data) ? content.encoding.mark.length : 0;
        String raw = new String(data, start, data.length - start, content.encoding.charset);

        StringBuilder text = new StringBuilder(raw.length());
        List<LineEnding> endings = new ArrayList<>();
        int[] counts = new int[LineEnding.values().length];
        for (int i = 0; i < raw.length(); i++) {
            char character = raw.charAt(i);
            if (character != '\r' && character != '\n') {
                text.append(character);
                continue;
            }
            LineEnding ending = character == '\n' ? LineEnding.LF
                    : i + 1 < raw.length() && raw.charAt(i + 1) == '\n' ? LineEnding.CRLF : LineEnding.CR;
            if (ending == LineEnding.CRLF) {
                i++;
            }
            endings.add(ending);
            counts[ending.ordinal()]++;
            text.append('\n');
        }
        content.text = text.toString();
        // The files of the game come from Windows, so that is the choice for a file with a single line
        content.lineEnding = LineEnding.CRLF;
        for (LineEnding ending : LineEnding.values()) {
            if (counts[ending.ordinal()] > counts[content.lineEnding.ordinal()]) {
                content.lineEnding = ending;
            }
        }
        content.endings = counts[content.lineEnding.ordinal()] == endings.size() ? null : endings;
        return content;
    }

    private static Encoding detect(byte[] data) {
        for (Encoding encoding : Encoding.values()) {
            if (encoding.marks(data) && (encoding == Encoding.UTF_8_BOM || data.length % 2 == 0)
                    && decodes(data, encoding)) {
                return encoding;
            }
        }
        if (decodes(data, Encoding.UTF_8)) {
            return Encoding.UTF_8;
        }
        return decodes(data, Encoding.ANSI) ? Encoding.ANSI : Encoding.LATIN_1;
    }

    private static boolean decodes(byte[] data, Encoding encoding) {
        try {
            encoding.charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    /**
     * Encodes a changed text the way this one was stored, and remembers it.
     *
     * @param changed the text with {@code \n} as line ending
     * @throws CharacterCodingException if the encoding lacks a character of the text; see
     *                                  {@link Encoding#canEncode(String)}
     */
    public byte[] write(String changed) throws CharacterCodingException {
        List<LineEnding> newEndings = endings == null ? null : mergeEndings(changed);
        StringBuilder raw = new StringBuilder(changed.length() + changed.length() / 32);
        int line = 0;
        int start = 0;
        for (int end; (end = changed.indexOf('\n', start)) >= 0; start = end + 1) {
            raw.append(changed, start, end)
                    .append((newEndings == null ? lineEnding : newEndings.get(line)).characters);
            line++;
        }
        raw.append(changed, start, changed.length());
        ByteBuffer encoded = encoding.charset.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(raw));
        ByteArrayOutputStream out = new ByteArrayOutputStream(encoded.remaining() + 3);
        out.writeBytes(encoding.mark);
        out.write(encoded.array(), encoded.arrayOffset(), encoded.remaining());
        text = changed;
        endings = newEndings;
        return out.toByteArray();
    }

    /**
     * The endings for a changed text: the lines before and after the changed part keep theirs.
     */
    private List<LineEnding> mergeEndings(String changed) {
        String[] before = text.split("\n", -1);
        String[] after = changed.split("\n", -1);
        int limit = Math.min(before.length, after.length);
        int head = 0;
        while (head < limit && before[head].equals(after[head])) {
            head++;
        }
        int tail = 0;
        while (tail < limit - head && before[before.length - 1 - tail].equals(after[after.length - 1 - tail])) {
            tail++;
        }
        List<LineEnding> result = new ArrayList<>(after.length);
        for (int i = 0; i < after.length - 1; i++) {
            int fromEnd = after.length - 1 - i;
            if (i < head && i < before.length - 1) {
                result.add(endings.get(i));
            } else if (fromEnd < tail) {
                result.add(endings.get(before.length - 1 - fromEnd));
            } else {
                result.add(lineEnding);
            }
        }
        return result;
    }

    public String text() {
        return text;
    }

    public Encoding encoding() {
        return encoding;
    }

    public void setEncoding(Encoding encoding) {
        this.encoding = encoding;
    }

    public LineEnding lineEnding() {
        return lineEnding;
    }

    /**
     * Whether the file contains different line endings.
     */
    public boolean isMixed() {
        return endings != null;
    }

    /**
     * Gives all lines the same ending.
     */
    public void setLineEnding(LineEnding lineEnding) {
        this.lineEnding = lineEnding;
        endings = null;
    }
}
