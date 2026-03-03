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
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class Gemini extends LanguageModel {

    private static final Logger log = Logger.getClientInstance();
    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=%s";
    private static final String URL_STREAMING = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse&key=%s";

    private final String apiKey;

    private StreamCallback streamCallback;
    private boolean useStreaming;

    private Gemini(String apiKey, Chat chat) {
        this.chat = chat;
        this.apiKey = apiKey;
    }

    public String getTextFromResponse(String response) {
        JSONObject root = new JSONObject(response);
        if (!root.has("candidates")) return null;

        JSONArray candidates = root.getJSONArray("candidates");
        if (candidates.isEmpty()) return null;

        JSONObject candidate = candidates.getJSONObject(0);
        if (!candidate.has("content")) return null;

        JSONObject content = candidate.getJSONObject("content");
        if (!content.has("parts")) return null;

        JSONArray parts = content.getJSONArray("parts");
        if (parts.isEmpty()) return null;

        JSONObject part = parts.getJSONObject(0);
        return part.getString("text");
    }

    public String query(String userInput) throws IOException {
        if (useStreaming && streamCallback != null) {
            return queryStreaming(userInput);
        } else {
            return queryNonStreaming(userInput);
        }
    }

    private String queryNonStreaming(String userInput) throws IOException {
        // Load API key from config
        if (apiKey.isEmpty()) {
            log.error("Gemini API key not set");
            return null;
        }
        if (chat == null) {
            // The log is no longer required, because the developer will also use the LLM without a chat.
            // This log would only flood the console with unnecessary warnings.
            // log.warning("No chat is set, creating an empty chat.");
            chat = new Chat();
        }

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)   // Connect
                .writeTimeout(30, TimeUnit.SECONDS)     // Send Data
                .readTimeout(60, TimeUnit.SECONDS)      // Wait for answer
                .build();

        if (hasSystemPrompt()) {
            // Give the AI a system prompt / personality
            ChatMessage personalityMessage = new ChatMessage();
            personalityMessage.role = ChatMessage.Role.USER;
            personalityMessage.message = getSystemPrompt();
            // It is advised to set the personality message at the start of the conversation
            chat.messages.addFirst(personalityMessage);
        }
        String json = chat.toRequestJson();

        RequestBody body = RequestBody.create(json, MediaType.get("application/json"));
        Request request = new Request.Builder()
                .url(URL.formatted(apiKey))
                .post(body)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                log.error("Response failed with code %d".formatted(response.code()));
                String result = response.body().string();
                log.info(result);
                if (hasSystemPrompt()) {
                    // Remove the personality message from the chat
                    chat.messages.removeFirst();
                }
                return result;
            } else {
                if (hasSystemPrompt()) {
                    // Remove the personality message from the chat
                    chat.messages.removeFirst();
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
    }

    private String queryStreaming(String userInput) throws IOException {
        if (apiKey.isEmpty()) {
            log.error("Gemini API key not set");
            return null;
        }
        if (chat == null) {
            chat = new Chat();
        }

        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .build();

        if (hasSystemPrompt()) {
            ChatMessage personalityMessage = new ChatMessage();
            personalityMessage.role = ChatMessage.Role.USER;
            personalityMessage.message = getSystemPrompt();
            chat.messages.addFirst(personalityMessage);
        }
        String json = chat.toRequestJson();

        RequestBody body = RequestBody.create(json, MediaType.get("application/json"));
        Request request = new Request.Builder()
                .url(URL_STREAMING.formatted(apiKey))
                .post(body)
                .build();

        StringBuilder fullResponse = new StringBuilder();

        try (Response response = client.newCall(request).execute()) {
            if (hasSystemPrompt()) {
                chat.messages.removeFirst();
            }

            if (!response.isSuccessful()) {
                log.error("Gemini streaming request failed with code %d".formatted(response.code()));
                String errorBody = response.body().string();
                log.info(errorBody);
                if (streamCallback != null) {
                    streamCallback.onError(new IOException("Request failed: " + response.code()));
                }
                return errorBody;
            }

            if (streamCallback != null) {
                streamCallback.onStart();
            }

            try (var source = response.body().source()) {
                while (!source.exhausted()) {
                    String line = source.readUtf8Line();
                    if (line == null || !line.startsWith("data: ")) continue;

                    String data = line.substring(6).trim();
                    if (data.equals("[DONE]")) break;

                    try {
                        JSONObject chunk = new JSONObject(data);
                        String token = extractTokenFromChunk(chunk);
                        if (token != null && !token.isEmpty()) {
                            fullResponse.append(token);
                            if (streamCallback != null) {
                                streamCallback.onToken(token);
                            }
                        }
                    } catch (Exception e) {
                        log.error("Error parsing Gemini SSE chunk: " + e.getMessage());
                        if (streamCallback != null) {
                            streamCallback.onError(e);
                        }
                    }
                }
            }

            if (streamCallback != null) {
                streamCallback.onComplete(fullResponse.toString());
            }

            // Add messages to chat history
            if (saveInput) addUserMessageToHistory(userInput);
            if (!fullResponse.isEmpty() && saveOutput) {
                addAssistantMessageToHistory(fullResponse.toString());
            }

            // Return in same shape as non-streaming so getTextFromResponse() works uniformly
            JSONObject finalResponse = new JSONObject();
            JSONArray candidates = new JSONArray();
            JSONObject candidate = new JSONObject();
            JSONObject content = new JSONObject();
            JSONArray parts = new JSONArray();
            JSONObject part = new JSONObject();
            part.put("text", fullResponse.toString());
            parts.put(part);
            content.put("parts", parts);
            content.put("role", "model");
            candidate.put("content", content);
            candidates.put(candidate);
            finalResponse.put("candidates", candidates);

            return finalResponse.toString();
        }
    }

    /**
     * Extracts the text token from a single Gemini SSE chunk. Gemini SSE chunks use the same structure as non-streaming
     * candidates.
     */
    private String extractTokenFromChunk(JSONObject chunk) {
        try {
            JSONArray candidates = chunk.getJSONArray("candidates");
            if (candidates.isEmpty()) return null;
            JSONObject content = candidates.getJSONObject(0).getJSONObject("content");
            JSONArray parts = content.getJSONArray("parts");
            if (parts.isEmpty()) return null;
            return parts.getJSONObject(0).optString("text", null);
        } catch (Exception e) {
            return null;
        }
    }

    // ─────────
    // Getter ──
    // ─────────

    @Override
    public String getName() {
        return "Gemini";
    }

    @Override
    public String getSystemPrompt() {
        return CopilotSystemPrompt.PROMPT;
    }

    // ─────────
    // Setter ──
    // ─────────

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

    // ----------------
    // Builder Class --
    // ----------------

    public static class Builder implements LanguageModel.Builder<Gemini> {

        private String apiKey;
        private Chat chat;

        public Builder setApiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        public Builder setChat(Chat chat) {
            this.chat = chat;
            return this;
        }

        @Override
        public Gemini build() {
            return new Gemini(apiKey, chat);
        }
    }
}