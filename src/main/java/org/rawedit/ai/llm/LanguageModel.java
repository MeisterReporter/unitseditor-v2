package org.rawedit.ai.llm;

import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.logging.Logger;

import java.io.IOException;

public abstract class LanguageModel {

    protected final static Logger log = Logger.getClientInstance();

    protected Chat chat;

    protected boolean useSystemPrompt = true;

    public interface Builder<T extends LanguageModel> {
        T build();
    }

    public abstract String getTextFromResponse(String response);

    public abstract String query(String userInput) throws IOException;

    protected void addUserMessageToHistory(String userInput) {
        ChatMessage userMsg = new ChatMessage();
        userMsg.role = ChatMessage.Role.USER;
        userMsg.message = userInput;
        chat.messages.add(userMsg);
    }

    protected void addAssistantMessageToHistory(String assistantText) {
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.role = ChatMessage.Role.ASSISTANT;
        assistantMsg.message = assistantText;
        chat.messages.add(assistantMsg);
    }

    // ---------
    // Getter --
    // ---------

    public String getSystemPrompt() {
        return "";
    }

    public boolean hasSystemPrompt() {
        return useSystemPrompt && !getSystemPrompt().isEmpty();
    }

    public abstract String getName();

    // ---------
    // Setter --
    // ---------

    public void setChat(Chat chat) {
        this.chat = chat;
    }

    public void setUseSystemPrompt(boolean useSystemPrompt) {
        this.useSystemPrompt = useSystemPrompt;
    }
}
