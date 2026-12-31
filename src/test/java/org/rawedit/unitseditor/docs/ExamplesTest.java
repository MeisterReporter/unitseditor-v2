package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The examples are given to language models, so they must follow the documentation.
 */
class ExamplesTest {

    private static List<String> blocks(String language) throws IOException {
        try (InputStream in = DocsService.class.getResourceAsStream("/org/rawedit/unitseditor/docs/examples.md")) {
            Matcher m = Pattern.compile("```" + language + "\\n(.*?)```", Pattern.DOTALL)
                    .matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            List<String> blocks = new ArrayList<>();
            while (m.find()) blocks.add(m.group(1));
            assertFalse(blocks.isEmpty());
            return blocks;
        }
    }

    @Test
    void xmlExamplesAreValid() throws IOException {
        for (String block : blocks("xml")) {
            assertEquals(List.of(), new TagValidator(TagValidator.Target.ORIGINAL).reportIgnored(true)
                    .validate("<Root>" + block + "</Root>"));
        }
    }

    @Test
    void luaExamplesOnlyCallKnownFunctions() throws IOException {
        DocsService docs = DocsService.getInstance();
        for (String block : blocks("lua")) {
            Matcher call = Pattern.compile("([.]?)([A-Z]\\w+)\\(").matcher(block.replaceAll("--.*", ""));
            while (call.find()) {
                String name = call.group(2);
                if (call.group(1).isEmpty()) {
                    assertTrue(docs.lookupLua(name).isPresent() || block.contains("function " + name), name);
                } else {
                    String type = new LuaTypes(docs, block).typeBefore(block.indexOf(call.group()));
                    assertTrue(type != null && docs.lookupMethod(type, name).isPresent(), type + "." + name);
                }
            }
        }
    }
}
