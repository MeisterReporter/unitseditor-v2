package org.rawedit.unitseditor.components.editors.common;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class TextContentTest {

    @Test
    void filesAreWrittenIdentically() throws IOException {
        var files = GameData.find("xml", "lua", "txt", "fx", "fxh", "h", "rc", "vdf");
        assumeFalse(files.isEmpty());
        Map<TextContent.Encoding, Integer> encodings = new EnumMap<>(TextContent.Encoding.class);
        int mixed = 0;
        for (GameData.Entry entry : files) {
            byte[] data = entry.read();
            TextContent content = TextContent.read(data);
            assertArrayEquals(data, content.write(content.text()), entry.fileName());
            encodings.merge(content.encoding(), 1, Integer::sum);
            if (content.isMixed()) mixed++;
        }
        System.out.printf("%d text files are identical, %s, mixed line endings: %d%n", files.size(), encodings, mixed);
    }

    @Test
    void anyBytesSurvive() throws IOException {
        byte[] data = new byte[1024];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (i * 7 + i / 256);
        }
        for (int start = 0; start < 300; start++) {
            byte[] part = Arrays.copyOfRange(data, start, data.length);
            TextContent content = TextContent.read(part);
            assertArrayEquals(part, content.write(content.text()));
        }
    }

    @Test
    void changedLinesKeepTheOtherEndings() throws IOException {
        TextContent content = TextContent.read("a\r\nb\nc\r\nd\ne\r\n".getBytes(StandardCharsets.UTF_8));
        assertTrue(content.isMixed());
        assertEquals("a\r\nb\nnew\r\nX\r\nd\ne\r\n",
                new String(content.write("a\nb\nnew\nX\nd\ne\n"), StandardCharsets.UTF_8));
        assertEquals("a\r\nb\ne\r\n", new String(content.write("a\nb\ne\n"), StandardCharsets.UTF_8));
        assertEquals("", new String(content.write(""), StandardCharsets.UTF_8));
        assertEquals("x\r\ny", new String(content.write("x\ny"), StandardCharsets.UTF_8));
    }

    @Test
    void missingCharactersAreReported() {
        TextContent content = TextContent.read(new byte[]{'a', (byte) 0xE4});
        assertEquals(TextContent.Encoding.ANSI, content.encoding());
        assertEquals("aä", content.text());
        assertFalse(content.encoding().canEncode("ж"));
        assertThrows(CharacterCodingException.class, () -> content.write("ж"));
    }
}
