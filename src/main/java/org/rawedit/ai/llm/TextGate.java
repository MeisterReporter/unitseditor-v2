package org.rawedit.ai.llm;

/**
 * Passes an answer on while it is written, but holds back what may turn out to be a tool call in the text.
 */
final class TextGate {

    private final ChatModel.Listener listener;
    private final StringBuilder all = new StringBuilder();
    private int shown;
    private boolean held;

    TextGate(ChatModel.Listener listener) {
        this.listener = listener;
    }

    void add(String delta) {
        all.append(delta);
        if (held) return;
        String text = all.toString();
        int stop = first(text, "{\"", "{ \"", "{\n", "<tool", "<function", "```json", "```tool");
        if (stop >= 0) {
            held = true;
            show(stop);
        } else if (!text.stripLeading().matches("(?s)[{`<].{0,8}") && !text.endsWith("{") && !text.endsWith("`")
                && !text.endsWith("<")) {
            show(text.length());
        }
    }

    /** Shows what was held back and was no call after all. */
    void finish(ChatModel.Reply reply) {
        if (reply.calls().isEmpty()) show(all.length());
    }

    private void show(int end) {
        if (end > shown) listener.onText(all.substring(shown, end));
        shown = Math.max(shown, end);
    }

    private static int first(String text, String... tokens) {
        int result = -1;
        for (String token : tokens) {
            int i = text.indexOf(token);
            if (i >= 0 && (result < 0 || i < result)) result = i;
        }
        return result;
    }
}
