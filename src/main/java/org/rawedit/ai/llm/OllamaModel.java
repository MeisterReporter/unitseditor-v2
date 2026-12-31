package org.rawedit.ai.llm;

import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A model on the user's own computer, run by Ollama.
 */
public final class OllamaModel extends HttpModel {

    public static final String DEFAULT_URL = "http://localhost:11434";

    private final String url;
    private final String model;
    private final int contextSize;
    /** What the model can do, asked once: {@code tools}, {@code thinking} and so on. */
    private Set<String> capabilities;

    public OllamaModel(String url, String model, int contextSize) {
        this.url = trimUrl(url, DEFAULT_URL);
        this.model = model;
        this.contextSize = contextSize;
    }

    @Override
    public Reply chat(String system, List<Message> messages, JSONArray tools, Listener listener) throws IOException {
        boolean asText = tools != null && !capabilities().contains("tools");
        JSONArray sent = new JSONArray().put(new JSONObject().put("role", "system")
                .put("content", asText ? system + TextCalls.instructions(tools) : system));
        // A model without tools must not see that they exist when it has to answer in words, which "tools == null" says
        boolean plain = !capabilities().contains("tools");
        for (Message m : messages) sent.put(plain ? asWords(m) : asJson(m));

        JSONObject body = new JSONObject().put("model", model).put("messages", sent).put("stream", true)
                .put("keep_alive", "30m")
                .put("options", new JSONObject().put("temperature", 0.2).put("num_ctx", contextSize));
        if (tools != null && !asText) body.put("tools", tools);
        // Without this, thinking models spend most of their time and context on it
        if (capabilities().contains("thinking")) body.put("think", false);

        StringBuilder text = new StringBuilder();
        List<Call> calls = new ArrayList<>();
        // Do not show a call that is written as text
        TextGate gate = new TextGate(listener);
        post(url + "/api/chat", Map.of(), body, line -> {
            JSONObject chunk = new JSONObject(line);
            if (chunk.has("error")) throw new IOException(chunk.getString("error"));
            JSONObject message = chunk.optJSONObject("message");
            if (message != null) {
                String thinking = message.optString("thinking");
                if (!thinking.isEmpty()) listener.onThinking(thinking);
                String content = message.optString("content");
                if (!content.isEmpty()) {
                    text.append(content);
                    gate.add(content);
                }
                JSONArray made = message.optJSONArray("tool_calls");
                for (int i = 0; made != null && i < made.length(); i++) {
                    JSONObject f = made.getJSONObject(i).getJSONObject("function");
                    calls.add(new Call(made.getJSONObject(i).optString("id"), f.getString("name"),
                            arguments(f.opt("arguments")), made.getJSONObject(i)));
                }
            }
            return !chunk.optBoolean("done");
        });
        Reply reply = new Reply(text.toString(), calls);
        if (tools != null && calls.isEmpty()) reply = TextCalls.parse(text.toString(), TextCalls.names(tools));
        gate.finish(reply);
        return reply;
    }

    private static JSONObject asJson(Message m) {
        JSONObject o = new JSONObject().put("role", m.role().name().toLowerCase()).put("content", m.text());
        if (!m.calls().isEmpty()) {
            JSONArray calls = new JSONArray();
            for (Call c : m.calls()) {
                calls.put(new JSONObject().put("function", new JSONObject().put("name", c.name())
                        .put("arguments", c.arguments())));
            }
            o.put("tool_calls", calls);
        }
        if (m.role() == Role.TOOL) o.put("tool_name", m.tool());
        return o;
    }

    private static JSONObject asWords(Message m) {
        if (m.role() == Role.TOOL) {
            return new JSONObject().put("role", "user").put("content", "Result of %s:\n%s".formatted(m.tool(), m.text()));
        }
        StringBuilder text = new StringBuilder(m.text());
        for (Call c : m.calls()) {
            if (!text.isEmpty()) text.append('\n');
            text.append(new JSONObject().put("tool", c.name()).put("arguments", c.arguments()));
        }
        return new JSONObject().put("role", m.role().name().toLowerCase()).put("content", text.toString());
    }

    private synchronized Set<String> capabilities() throws IOException {
        if (capabilities == null) {
            List<String> found = new ArrayList<>();
            try {
                post(url + "/api/show", Map.of(), new JSONObject().put("model", model), line -> {
                    JSONArray list = new JSONObject(line).optJSONArray("capabilities");
                    if (list != null) list.forEach(c -> found.add(c.toString()));
                    return true;
                });
            } catch (HttpException e) {
                if (e.code == 404) throw new IOException("Ollama has no model '%s'. Install it with: ollama pull %s"
                        .formatted(model, model), e);
                throw e;
            } catch (JSONException e) {
                throw new IOException("%s does not answer like Ollama.".formatted(url), e);
            }
            capabilities = Set.copyOf(found);
        }
        return capabilities;
    }

    /**
     * The installed models that can hold a conversation.
     */
    public static List<String> installedModels(String url) throws IOException {
        Request request = new Request.Builder().url(trimUrl(url, DEFAULT_URL) + "/api/tags").build();
        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Ollama answered with HTTP " + response.code());
            JSONArray models = new JSONObject(response.body().string()).getJSONArray("models");
            List<String> result = new ArrayList<>();
            for (int i = 0; i < models.length(); i++) {
                String name = models.getJSONObject(i).getString("name");
                if (!name.contains("embed")) result.add(name);
            }
            result.sort(String.CASE_INSENSITIVE_ORDER);
            return result;
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Not an Ollama server: " + url, e);
        }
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
