package org.rawedit.unitseditor.util.file;

import org.xml.sax.InputSource;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * A text file with everything that must stay the same when it is saved again: its encoding, its byte order mark and its
 * line ends. The original's files are mostly Windows-1252 with CRLF, while an editor works with LF.
 *
 * @param text the content with LF as line end
 */
public record TextFile(String text, Charset charset, boolean bom, boolean crlf) {

    private static final Charset WINDOWS = Charset.forName("windows-1252");

    public static TextFile read(File file) throws IOException {
        return of(Files.readAllBytes(file.toPath()));
    }

    public static TextFile of(byte[] bytes) {
        String text;
        Charset charset = StandardCharsets.UTF_8;
        try {
            text = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            charset = WINDOWS;
            text = new String(bytes, charset);
        }
        boolean bom = text.startsWith("\uFEFF");
        if (bom) text = text.substring(1);
        boolean crlf = text.contains("\r\n");
        return new TextFile(text.replace("\r\n", "\n").replace('\r', '\n'), charset, bom, crlf);
    }

    /**
     * A file for an XML parser. Many of the game's files are Windows-1252 without saying so, which a parser refuses.
     */
    public static InputSource xml(File file) throws IOException {
        InputSource source = new InputSource(new StringReader(read(file).text()));
        source.setSystemId(file.toURI().toString());
        return source;
    }

    /** The same file with another content. */
    public TextFile with(String newText) {
        return new TextFile(newText.replace("\r\n", "\n"), charset, bom, crlf);
    }

    public byte[] bytes() {
        String content = crlf ? text.replace("\n", "\r\n") : text;
        if (bom) content = "\uFEFF" + content;
        CharsetEncoder encoder = charset.newEncoder();
        // A character the old encoding does not have is worth more than the encoding
        return content.getBytes(encoder.canEncode(content) ? charset : StandardCharsets.UTF_8);
    }

    public void write(File file) throws IOException {
        Files.write(file.toPath(), bytes());
    }
}
