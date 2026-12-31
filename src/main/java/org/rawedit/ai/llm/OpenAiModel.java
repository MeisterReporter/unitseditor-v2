package org.rawedit.ai.llm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every server with OpenAI's chat interface: OpenAI itself, Gemini, and local ones such as LocalAI, LM Studio,
 * llama.cpp and vLLM.
 */
public final class OpenAiModel extends HttpModel {

    public static final String OPENAI_URL = "https://api.openai.com/v1";
    public static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai";
    public static final String LOCAL_URL = "http://localhost:8080/v1";

    private final String url;
    private final String model;
    private final String apiKey;
    private final int contextSize;

    public OpenAiModel(String url, String model, String apiKey, int contextSize) {
        this.url = trimUrl(url, LOCAL_URL);
        this.model = model;
        this.apiKey = apiKey;
        this.contextSize = contextSize;
    }

    @Override
    public Reply chat(String system, List<Message> messages, JSONArray tools, Listener listener) throws IOException {
        JSONArray sent = new JSONArray().put(new JSONObject().put("role", "system").put("content", system));
        for (Message m : messages) sent.put(asJson(m));
        JSONObject body = new JSONObject().put("messages", sent).put("stream", true);
        if (model != null && !model.isBlank()) body.put("model", model);
        if (tools != null) body.put("tools", tools);
        Map<String, String> headers = new HashMap<>();
        if (apiKey != null && !apiKey.isBlank()) headers.put("Authorization", "Bearer " + apiKey);

        StringBuilder text = new StringBuilder();
        // A call arrives in pieces that belong together by their index
        Map<Integer, JSONObject> parts = new TreeMap<>();
        TextGate gate = new TextGate(listener);
        post(url + "/chat/completions", headers, body, line -> {
            if (!line.startsWith("data:")) return true;
            String data = line.substring(5).trim();
            if (data.equals("[DONE]")) return false;
            JSONObject chunk = new JSONObject(data);
            if (chunk.has("error")) throw new IOException(chunk.get("error").toString());
            JSONArray choices = chunk.optJSONArray("choices");
            if (choices == null || choices.isEmpty()) return true;
            JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
            if (delta == null) return true;
            String content = delta.isNull("content") ? "" : delta.optString("content");
            if (!content.isEmpty()) {
                text.append(content);
                gate.add(content);
            }
            String thinking = delta.isNull("reasoning_content") ? "" : delta.optString("reasoning_content");
            if (!thinking.isEmpty()) listener.onThinking(thinking);
            JSONArray made = delta.optJSONArray("tool_calls");
            for (int i = 0; made != null && i < made.length(); i++) {
                JSONObject piece = made.getJSONObject(i);
                int index = piece.optInt("index", parts.size());
                merge(parts.computeIfAbsent(index, k -> new JSONObject()), piece);
            }
            return true;
        });

        List<Call> calls = new ArrayList<>();
        for (JSONObject part : parts.values()) {
            JSONObject f = part.optJSONObject("function");
            if (f == null || f.optString("name").isEmpty()) continue;
            part.remove("index");
            if (!part.has("type")) part.put("type", "function");
            calls.add(new Call(part.optString("id"), f.getString("name"), arguments(f.opt("arguments")), part));
        }
        Reply reply = new Reply(text.toString(), calls);
        if (tools != null && calls.isEmpty()) reply = TextCalls.parse(text.toString(), TextCalls.names(tools));
        gate.finish(reply);
        return reply;
    }

    /**
     * The models of a server.
     */
    public static List<String> models(String url, String apiKey) throws IOException {
        okhttp3.Request.Builder request;
        try {
            request = new okhttp3.Request.Builder().url(trimUrl(url, LOCAL_URL) + "/models");
        } catch (IllegalArgumentException e) {
            throw new IOException("Not a valid address: " + url, e);
        }
        if (apiKey != null && !apiKey.isBlank()) request.header("Authorization", "Bearer " + apiKey);
        try (okhttp3.Response response = CLIENT.newCall(request.build()).execute()) {
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            JSONArray data = new JSONObject(response.body().string()).getJSONArray("data");
            List<String> result = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) result.add(data.getJSONObject(i).getString("id"));
            result.sort(String.CASE_INSENSITIVE_ORDER);
            return result;
        } catch (org.json.JSONException e) {
            throw new IOException("Not an OpenAI compatible server: " + url, e);
        }
    }

    private static void merge(JSONObject whole, JSONObject piece) {
        for (String key : piece.keySet()) {
            Object value = piece.get(key);
            if (value instanceof JSONObject o) {
                if (!(whole.opt(key) instanceof JSONObject)) whole.put(key, new JSONObject());
                merge(whole.getJSONObject(key), o);
            } else if (key.equals("arguments") && whole.has(key)) {
                whole.put(key, whole.getString(key) + value);
            } else if (!JSONObject.NULL.equals(value) && !(value instanceof String s && s.isEmpty() && whole.has(key))) {
                whole.put(key, value);
            }
        }
    }

    private static JSONObject asJson(Message m) {
        JSONObject o = new JSONObject().put("role", m.role().name().toLowerCase()).put("content", m.text());
        if (!m.calls().isEmpty()) {
            JSONArray calls = new JSONArray();
            for (Call c : m.calls()) {
                // Gemini signs its calls and wants the signature back
                calls.put(c.raw() != null ? c.raw() : new JSONObject().put("id", c.id()).put("type", "function")
                        .put("function", new JSONObject().put("name", c.name())
                                .put("arguments", c.arguments().toString())));
            }
            o.put("tool_calls", calls);
        }
        if (m.role() == Role.TOOL) o.put("tool_call_id", m.callId());
        return o;
    }

    @Override
    public String name() {
        return model == null || model.isBlank() ? "Local model" : model;
    }

    @Override
    public int contextSize() {
        return contextSize;
    }
}
