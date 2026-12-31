package org.rawedit.ai.llm;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextCallsTest {

    private static final Set<String> TOOLS = Set.of("read_file", "set_tag");

    private static ChatModel.Reply parse(String text) {
        return TextCalls.parse(text, TOOLS);
    }

    @Test
    void readsTheFormsModelsWrite() {
        for (String text : List.of(
                "{\"tool\": \"read_file\", \"arguments\": {\"path\": \"a}b\"}}",
                "```json\n{\"name\": \"read_file\", \"parameters\": {\"path\": \"a}b\"}}\n```",
                "<tool_call>\n{\"name\":\"read_file\",\"arguments\":\"{\\\"path\\\":\\\"a}b\\\"}\"}\n</tool_call>",
                "{\"tool\": \"read_file\", \"path\": \"a}b\"}")) {
            ChatModel.Reply reply = parse(text);
            assertEquals(1, reply.calls().size(), text);
            assertEquals("a}b", reply.calls().getFirst().arguments().getString("path"), text);
            assertEquals("", reply.text(), text);
        }
        assertEquals(2, parse("Ok.\n{\"tool\":\"read_file\",\"arguments\":{}}\n{\"tool\":\"set_tag\"}").calls().size());
    }

    @Test
    void leavesOtherTextAlone() {
        String text = "Use {\"name\": \"other\"} or function() { return }";
        assertEquals(text, parse(text).text());
        assertEquals(0, parse(text).calls().size());
    }

    @Test
    void showsWordsButNoCalls() {
        StringBuilder shown = new StringBuilder();
        TextGate gate = new TextGate(new ChatModel.Listener() {
            @Override
            public void onText(String delta) {
                shown.append(delta);
            }

            @Override
            public void onThinking(String delta) {
            }
        });
        String text = "I look. {\"tool\":\"read_file\"}";
        for (char c : text.toCharArray()) gate.add(String.valueOf(c));
        gate.finish(parse(text));
        assertEquals("I look. ", shown.toString());
    }
}
