package org.rawedit.ai.chat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Chat {

    private static final Logger log = Logger.getClientInstance();

    public String name;
    public String uuid;
    public List<ChatMessage> messages = new ArrayList<>();

    public static Chat createNewChat(String name) {
        Chat chat = new Chat();
        chat.name = name;
        chat.uuid = UUID.randomUUID().toString();
        return chat;
    }

    public String toRequestJson() {
        JSONObject root = new JSONObject();
        JSONArray contents = new JSONArray();
        for (ChatMessage message : messages) {
            JSONObject content = new JSONObject();
            content.put("role", message.role.toString());

            JSONArray parts = new JSONArray();

            JSONObject part = new JSONObject();
            part.put("text", message.message);
            parts.put(part);

            content.put("parts", parts);
            contents.put(content);
        }
        root.put("contents", contents);
        return root.toString();
    }

    public static final String GET_CHAT_TITLE_PROMPT = """
            Create a short title for the following request. The title should be maximum 5 words long and summarize the request.
            Request: %s
            Only answer with the title and nothing else.
            """;

    public static String getChatTitle(String request, LanguageModel model) {
        model.setUseSystemPrompt(false);
        try {
            String result = model.getTextFromResponse(model.query(GET_CHAT_TITLE_PROMPT.formatted(
                    request
            )));
            if (result != null) {
                return result.trim().replaceAll("[\\n\\r]", "");
            }
        } catch (IOException e) {
            log.error(e);
        }
        return null;
    }
}
