package org.rawedit.ai.llm.model;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotSystemPrompt;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.ai.llm.StreamCallback;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class Ollama extends LanguageModel {

    public static final String DEFAULT_URL = "http://localhost:11434";

    private static final MediaType JSON_MEDIA_TYPE = MediaType.get("application/json; charset=utf-8");

    private final String baseUrl;
    private String model;
    private OllamaOptions options;
    private StreamCallback streamCallback;
    private boolean useStreaming;

    private Ollama(String baseUrl, String model, OllamaOptions options, Chat chat,
                   StreamCallback streamCallback, boolean useStreaming) {
        this.baseUrl = baseUrl;
        this.model = model;
        this.options = options != null ? options : new OllamaOptions();
        this.chat = chat;
        this.streamCallback = streamCallback;
        this.useStreaming = useStreaming;
    }

    @Override
    public String getTextFromResponse(String response) {
        try {
            JSONObject root = new JSONObject(response);

            // Check if it's a chat response
            if (root.has("message")) {
                JSONObject message = root.getJSONObject("message");
                return message.getString("content");
            }

            // Check if it's a generate response
            if (root.has("response")) {
                return root.getString("response");
            }

            return null;
        } catch (Exception e) {
            log.error("Failed to parse Ollama response: " + e.getMessage());
            return null;
        }
    }

    @Override
    public String query(String userInput) throws IOException {
        if (useStreaming && streamCallback != null) {
            return queryStreaming(userInput);
        } else {
            return queryNonStreaming(userInput);
        }
    }

    private String queryNonStreaming(String userInput) throws IOException {
        if (chat == null) {
            chat = new Chat();
        }

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .build();

        JSONArray messages = buildMessagesArray(userInput);

        // Build request body
        JSONObject requestBody = new JSONObject();
        requestBody.put("model", model);
        requestBody.put("messages", messages);
        requestBody.put("stream", false);

        if (options != null && !options.isEmpty()) {
            requestBody.put("options", options.toJson());
        }

        RequestBody body = RequestBody.create(requestBody.toString(), JSON_MEDIA_TYPE);
        Request request = new Request.Builder()
                .url(baseUrl + "/api/chat")
                .post(body)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("Ollama request failed with code %d".formatted(response.code()));
                String errorBody = response.body().string();
                log.info(errorBody);
                return errorBody;
            }

            String responseBody = response.body().string();

            // Add messages to chat history
            if (saveInput) addUserMessageToHistory(userInput);
            String assistantText = getTextFromResponse(responseBody);
            if (assistantText != null && saveOutput) {
                addAssistantMessageToHistory(assistantText);
            }

            return responseBody;
        }
    }

    private String queryStreaming(String userInput) throws IOException {
        if (chat == null) {
            chat = new Chat();
        }

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .build();

        JSONArray messages = buildMessagesArray(userInput);

        // Build request body
        JSONObject requestBody = new JSONObject();
        requestBody.put("model", model);
        requestBody.put("messages", messages);
        requestBody.put("stream", true);

        if (options != null && !options.isEmpty()) {
            requestBody.put("options", options.toJson());
        }

        RequestBody body = RequestBody.create(requestBody.toString(), JSON_MEDIA_TYPE);
        Request request = new Request.Builder()
                .url(baseUrl + "/api/chat")
                .post(body)
                .build();

        StringBuilder fullResponse = new StringBuilder();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("Ollama streaming request failed with code %d".formatted(response.code()));
                String errorBody = response.body().string();
                log.info(errorBody);
                if (streamCallback != null) {
                    streamCallback.onError(new IOException("Request failed: " + response.code()));
                }
                return errorBody;
            }

            ResponseBody responseBody = response.body();

            if (streamCallback != null) {
                streamCallback.onStart();
            }

            try (var source = responseBody.source()) {
                while (!source.exhausted()) {
                    String line = source.readUtf8Line();
                    if (line != null && !line.isEmpty()) {
                        try {
                            JSONObject chunk = new JSONObject(line);

                            if (chunk.has("message")) {
                                JSONObject message = chunk.getJSONObject("message");
                                String token = message.getString("content");

                                fullResponse.append(token);

                                if (streamCallback != null) {
                                    streamCallback.onToken(token);
                                }
                            }

                            if (chunk.has("done") && chunk.getBoolean("done")) {
                                if (streamCallback != null) {
                                    streamCallback.onComplete(fullResponse.toString());
                                }
                                break;
                            }
                        } catch (Exception e) {
                            log.error("Error parsing streaming chunk: " + e.getMessage());
                            if (streamCallback != null) {
                                streamCallback.onError(e);
                            }
                        }
                    }
                }
            }

            // Add messages to chat history
            if (saveInput) addUserMessageToHistory(userInput);
            if (!fullResponse.isEmpty() && saveOutput) {
                addAssistantMessageToHistory(fullResponse.toString());
            }

            // Return the full response as JSON
            JSONObject finalResponse = new JSONObject();
            JSONObject messageObj = new JSONObject();
            messageObj.put("role", "assistant");
            messageObj.put("content", fullResponse.toString());
            finalResponse.put("message", messageObj);
            finalResponse.put("done", true);

            return finalResponse.toString();
        }
    }

    public List<String> getAvailableModels() throws IOException {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .build();

        Request request = new Request.Builder()
                .url(baseUrl + "/api/tags")
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("Ollama get models request failed with code %d".formatted(response.code()));
                return null;
            }

            String responseBody = response.body().string();
            JSONObject root = new JSONObject(responseBody);
            JSONArray models = root.getJSONArray("models");
            List<String> modelList = new ArrayList<>();
            for (int i = 0; i < models.length(); i++) {
                JSONObject model = models.getJSONObject(i);
                modelList.add(model.getString("name"));
            }
            return modelList;
        }
    }

    public boolean testConnection() throws IOException {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .build();

        Request request = new Request.Builder()
                .url(baseUrl)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("Ollama request failed with code %d".formatted(response.code()));
                return false;
            }

            return true;
        }
    }

    private JSONArray buildMessagesArray(String userInput) {
        JSONArray messages = new JSONArray();

        // Add system prompt if available
        if (hasSystemPrompt()) {
            JSONObject systemMessage = new JSONObject();
            systemMessage.put("role", "system");
            systemMessage.put("content", getSystemPrompt());
            messages.put(systemMessage);
        }

        // Add chat history
        for (ChatMessage msg : chat.messages) {
            JSONObject message = new JSONObject();
            message.put("role", convertRoleToOllama(msg.role));
            message.put("content", msg.message);
            messages.put(message);
        }

        // Add current user message
        JSONObject userMessage = new JSONObject();
        userMessage.put("role", "user");
        userMessage.put("content", userInput);
        messages.put(userMessage);

        return messages;
    }

    private String convertRoleToOllama(ChatMessage.Role role) {
        return switch (role) {
            case USER -> "user";
            case ASSISTANT -> "assistant";
            case SYSTEM -> "system";
        };
    }

    // ---------
    // Setter --
    // ---------

    public void setModel(String model) {
        this.model = model;
    }

    public void setOptions(OllamaOptions options) {
        this.options = options;
    }

    @Override
    public void enableStreaming(StreamCallback callback) {
        if (streamCallback != null) return;
        this.useStreaming = true;
        this.streamCallback = callback;
    }

    @Override
    public void disableStreaming() {
        this.useStreaming = false;
        this.streamCallback = null;
    }

    // ---------
    // Getter --
    // ---------

    @Override
    public String getName() {
        return this.model.split(":")[0];
    }

    @Override
    public String getSystemPrompt() {
        return CopilotSystemPrompt.PROMPT;
    }

    // ----------------
    // Builder Class --
    // ----------------

    public static class Builder implements LanguageModel.Builder<Ollama> {

        private String baseUrl = DEFAULT_URL;
        private String model = "llama2";
        private OllamaOptions options;
        private Chat chat;
        private StreamCallback streamCallback;
        private boolean useStreaming = false;

        public Builder setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        public Builder setModel(String model) {
            this.model = model;
            return this;
        }

        public Builder setOptions(OllamaOptions options) {
            this.options = options;
            return this;
        }

        public Builder setChat(Chat chat) {
            this.chat = chat;
            return this;
        }

        public Builder enableStreaming(StreamCallback callback) {
            if (callback == null) return this;
            this.useStreaming = true;
            this.streamCallback = callback;
            return this;
        }

        public Builder disableStreaming() {
            this.useStreaming = false;
            this.streamCallback = null;
            return this;
        }

        @Override
        public Ollama build() {
            return new Ollama(baseUrl, model, options, chat, streamCallback, useStreaming);
        }
    }

    // ----------------
    // Options Class --
    // ----------------

    public static class OllamaOptions {
        private Float temperature;
        private Integer topK;
        private Float topP;
        private Integer numPredict;
        private Float repeatPenalty;
        private Integer numCtx;

        public OllamaOptions temperature(float temp) {
            this.temperature = temp;
            return this;
        }

        public OllamaOptions topK(int topK) {
            this.topK = topK;
            return this;
        }

        public OllamaOptions topP(float topP) {
            this.topP = topP;
            return this;
        }

        public OllamaOptions numPredict(int num) {
            this.numPredict = num;
            return this;
        }

        public OllamaOptions repeatPenalty(float penalty) {
            this.repeatPenalty = penalty;
            return this;
        }

        public OllamaOptions contextSize(int size) {
            this.numCtx = size;
            return this;
        }

        public boolean isEmpty() {
            return temperature == null && topK == null && topP == null &&
                    numPredict == null && repeatPenalty == null && numCtx == null;
        }

        public JSONObject toJson() {
            JSONObject json = new JSONObject();
            if (temperature != null) json.put("temperature", temperature);
            if (topK != null) json.put("top_k", topK);
            if (topP != null) json.put("top_p", topP);
            if (numPredict != null) json.put("num_predict", numPredict);
            if (repeatPenalty != null) json.put("repeat_penalty", repeatPenalty);
            if (numCtx != null) json.put("num_ctx", numCtx);
            return json;
        }
    }
}