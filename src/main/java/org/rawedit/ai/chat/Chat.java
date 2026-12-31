package org.rawedit.ai.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Chat {

    public String name;
    public String uuid;
    public List<ChatMessage> messages = new ArrayList<>();

    public static Chat createNewChat(String name) {
        Chat chat = new Chat();
        chat.name = name;
        chat.uuid = UUID.randomUUID().toString();
        return chat;
    }

    /**
     * A title for a conversation from its first request. Asking the model for one would keep a local model busy while
     * the user waits for the answer.
     */
    public static String titleOf(String request) {
        String line = request.strip().lines().findFirst().orElse("").strip();
        if (line.length() <= 48) return line;
        int cut = line.lastIndexOf(' ', 48);
        return line.substring(0, cut > 20 ? cut : 48) + "…";
    }
}
