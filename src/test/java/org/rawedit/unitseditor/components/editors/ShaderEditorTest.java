package org.rawedit.unitseditor.components.editors;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class ShaderEditorTest {

    private static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        int position = 0;
        for (var span : ShaderEditor.styles(text)) {
            if (!span.getStyle().isEmpty()) {
                tokens.add(span.getStyle().iterator().next() + ":"
                        + text.substring(position, position + span.getLength()).trim());
            }
            position += span.getLength();
        }
        return tokens;
    }

    @Test
    void tokensAreRecognised() {
        assertEquals(List.of("preprocessor:#include", "string:\"a.fxh\"", "type:float4", "semantic:TEXCOORD0",
                        "comment:// x : POSITION", "keyword:Technique", "keyword:VertexShader", "keyword:compile",
                        "function:main", "number:0xFF", "number:1.5f", "comment:/* open"),
                tokens("#include \"a.fxh\"\nfloat4 a : TEXCOORD0; // x : POSITION\nTechnique t { VertexShader = compile "
                        + "vs_1_1 main(0xFF, 1.5f); /* open"));
    }

    @Test
    void allShadersAreColoured() throws IOException {
        var files = GameData.find("fx", "fxh");
        assumeFalse(files.isEmpty());
        long started = System.nanoTime();
        for (GameData.Entry entry : files) {
            String text = new String(entry.read(), StandardCharsets.ISO_8859_1);
            assertEquals(text.length(), ShaderEditor.styles(text).length());
        }
        System.out.printf("%d shaders in %d ms%n", files.size(), (System.nanoTime() - started) / 1_000_000);
    }
}
