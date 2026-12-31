package org.rawedit.ai.chat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.llm.ChatModel;

import java.util.ArrayList;
import java.util.List;

/**
 * A message as it is stored. The fields are public because the settings only save such fields.
 */
public class ChatMessage {

    public enum Role {
        USER("user"),
        ASSISTANT("model"),
        SYSTEM("system"),
        TOOL("tool");

        final String value;

        Role(String value) {
            this.value = value;
        }

        @Override
        public String toString() {
            return this.value;
        }
    }

    public Role role;
    /** What the user sees. */
    public String message;
    /** What the model was sent if it is more than what the user sees. */
    public String sent;
    /** The tool calls of an assistant's message as JSON. */
    public String calls;
    /** For a tool's result: the tool and the call. */
    public String tool;
    public String callId;

    public static ChatMessage create(Role role, String message) {
        ChatMessage chatMessage = new ChatMessage();
        chatMessage.role = role;
        chatMessage.message = message;
        return chatMessage;
    }

    /**
     * @param shown the user's own words, if this is a user's message
     */
    public static ChatMessage of(ChatModel.Message m, String shown) {
        ChatMessage result = create(switch (m.role()) {
            case USER -> Role.USER;
            case ASSISTANT -> Role.ASSISTANT;
            case TOOL -> Role.TOOL;
        }, m.text());
        if (m.role() == ChatModel.Role.USER && shown != null && !shown.equals(m.text())) {
            result.message = shown;
            result.sent = m.text();
        }
        result.tool = m.tool();
        result.callId = m.callId();
        if (!m.calls().isEmpty()) {
            JSONArray calls = new JSONArray();
            for (ChatModel.Call c : m.calls()) {
                calls.put(new JSONObject().put("id", c.id()).put("name", c.name()).put("arguments", c.arguments())
                        .putOpt("raw", c.raw()));
            }
            result.calls = calls.toString();
        }
        return result;
    }

    public ChatModel.Message toModel() {
        String text = sent != null ? sent : message == null ? "" : message;
        return switch (role) {
            case USER, SYSTEM -> ChatModel.Message.user(text);
            case ASSISTANT -> ChatModel.Message.assistant(text, modelCalls());
            case TOOL -> new ChatModel.Message(ChatModel.Role.TOOL, text, List.of(), callId, tool);
        };
    }

    public List<ChatModel.Call> modelCalls() {
        List<ChatModel.Call> result = new ArrayList<>();
        if (calls == null) return result;
        JSONArray array = new JSONArray(calls);
        for (int i = 0; i < array.length(); i++) {
            JSONObject c = array.getJSONObject(i);
            result.add(new ChatModel.Call(c.optString("id"), c.getString("name"), c.getJSONObject("arguments"),
                    c.optJSONObject("raw")));
        }
        return result;
    }
}
