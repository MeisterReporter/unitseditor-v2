package org.rawedit.ai.llm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Claude, through Anthropic's Messages API.
 */
public final class AnthropicModel extends HttpModel {

    private static final String URL = "https://api.anthropic.com/v1/messages";

    private final String model;
    private final String apiKey;
    private final int contextSize;
    private JSONArray lastTools;

    public AnthropicModel(String model, String apiKey, int contextSize) {
        this.model = model;
        this.apiKey = apiKey;
        this.contextSize = contextSize;
    }

    @Override
    public Reply chat(String system, List<Message> messages, JSONArray tools, Listener listener) throws IOException {
        JSONArray sent = new JSONArray();
        for (Message m : messages) {
            String role = m.role() == Role.ASSISTANT ? "assistant" : "user";
            JSONArray content = new JSONArray();
            if (m.role() == Role.TOOL) {
                content.put(new JSONObject().put("type", "tool_result").put("tool_use_id", m.callId())
                        .put("content", m.text()));
            } else if (!m.text().isBlank()) {
                content.put(new JSONObject().put("type", "text").put("text", m.text()));
            }
            for (Call c : m.calls()) {
                content.put(new JSONObject().put("type", "tool_use").put("id", c.id()).put("name", c.name())
                        .put("input", c.arguments()));
            }
            if (content.isEmpty()) continue;
            // Roles must alternate, and all results of one round belong into one message
            JSONObject last = sent.isEmpty() ? null : sent.getJSONObject(sent.length() - 1);
            if (last != null && last.getString("role").equals(role)) {
                last.getJSONArray("content").putAll(content);
            } else {
                sent.put(new JSONObject().put("role", role).put("content", content));
            }
        }
        JSONObject body = new JSONObject().put("model", model).put("max_tokens", 8192).put("stream", true)
                .put("messages", sent)
                .put("system", new JSONArray().put(new JSONObject().put("type", "text").put("text", system)
                        .put("cache_control", new JSONObject().put("type", "ephemeral"))));
        if (tools != null) lastTools = convert(tools);
        if (lastTools != null) {
            body.put("tools", lastTools);
            // The definitions are required as long as the conversation contains calls
            if (tools == null) body.put("tool_choice", new JSONObject().put("type", "none"));
        }

        StringBuilder text = new StringBuilder();
        Map<Integer, JSONObject> blocks = new TreeMap<>();
        Map<Integer, StringBuilder> inputs = new TreeMap<>();
        post(URL, Map.of("x-api-key", apiKey == null ? "" : apiKey, "anthropic-version", "2023-06-01"), body, line -> {
            if (!line.startsWith("data:")) return true;
            JSONObject event = new JSONObject(line.substring(5).trim());
            switch (event.optString("type")) {
                case "error" -> throw new IOException(event.getJSONObject("error").optString("message"));
                case "content_block_start" -> {
                    JSONObject block = event.getJSONObject("content_block");
                    if (block.optString("type").equals("tool_use")) {
                        blocks.put(event.getInt("index"), block);
                        inputs.put(event.getInt("index"), new StringBuilder());
                    }
                }
                case "content_block_delta" -> {
                    JSONObject delta = event.getJSONObject("delta");
                    if (delta.has("text")) {
                        text.append(delta.getString("text"));
                        listener.onText(delta.getString("text"));
                    } else if (delta.has("thinking")) {
                        listener.onThinking(delta.getString("thinking"));
                    } else if (delta.has("partial_json") && inputs.containsKey(event.getInt("index"))) {
                        inputs.get(event.getInt("index")).append(delta.getString("partial_json"));
                    }
                }
                case "message_stop" -> {
                    return false;
                }
                default -> {
                }
            }
            return true;
        });
        List<Call> calls = new ArrayList<>();
        blocks.forEach((i, b) -> calls.add(new Call(b.getString("id"), b.getString("name"),
                arguments(inputs.get(i).toString()), null)));
        return new Reply(text.toString(), calls);
    }

    private static JSONArray convert(JSONArray tools) {
        JSONArray converted = new JSONArray();
        for (int i = 0; i < tools.length(); i++) {
            JSONObject f = tools.getJSONObject(i).getJSONObject("function");
            converted.put(new JSONObject().put("name", f.getString("name"))
                    .put("description", f.getString("description")).put("input_schema", f.get("parameters")));
        }
        return converted;
    }

    @Override
    public String name() {
        return model;
    }

    @Override
    public int contextSize() {
        return contextSize;
    }
}
