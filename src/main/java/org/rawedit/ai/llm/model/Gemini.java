package org.rawedit.ai.llm.model;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class Gemini extends LanguageModel {

    private static final Logger log = Logger.getClientInstance();
    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=%s";

    private final String apiKey;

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
            personalityMessage.role = ChatMessage.Role.SYSTEM;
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
                addUserMessageToHistory(userInput);
                String assistantText = getTextFromResponse(responseBody);
                if (assistantText != null) {
                    addAssistantMessageToHistory(assistantText);
                }

                return responseBody;
            }
        }
    }

    @Override
    public String getName() {
        return "Gemini";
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
