package org.rawedit.ai.chat;

public class ChatMessage {

    public enum Role {
        USER("user"),
        ASSISTANT("model"),
        SYSTEM("system");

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
    public String message;

    public static ChatMessage create(Role role, String message) {
        ChatMessage chatMessage = new ChatMessage();
        chatMessage.role = role;
        chatMessage.message = message;
        return chatMessage;
    }

}
