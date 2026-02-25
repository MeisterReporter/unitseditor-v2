package org.rawedit.ai.chat;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.settings.Settings;

import java.util.ArrayList;
import java.util.List;

public class ChatStorage extends Settings {

    public static final String KEY_CHATS = "chats";

    public ChatStorage() {
        super(Instance.project.path() + "/.ue/chats.json");
    }

    @Override
    protected void toDefaults() {
        properties.put(KEY_CHATS, new ArrayList<Chat>());
    }

    /**
     * Gets a copy of all chats saved.
     * <p>
     * The list should not be modified, because changes won't have an effect on the stored chats.
     *
     * @return Copy of all chats.
     */
    public List<Chat> getChats() {
        return getList(KEY_CHATS, Chat.class);
    }

    /**
     * Add a chat to storage. {@link #save()} must be called to persist changes.
     *
     * @param chat The chat to add
     */
    public void addChat(Chat chat) {
        List<Chat> chats = getChats();
        chats.add(chat);
        set(KEY_CHATS, chats);
    }

    public boolean removeChat(Chat chat) {
        List<Chat> chats = getChats();
        boolean b = chats.remove(chat);
        set(KEY_CHATS, chats);
        return b;
    }
}
