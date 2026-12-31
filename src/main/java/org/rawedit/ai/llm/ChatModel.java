package org.rawedit.ai.llm;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;

/**
 * A language model that can call tools, independent of who runs it.
 */
public interface ChatModel {

    enum Role {USER, ASSISTANT, TOOL}

    /**
     * A tool call of the model.
     *
     * @param id  what the result refers to, empty if the provider has no ids
     * @param raw the call as the provider sent it, which some need back unchanged; may be {@code null}
     */
    record Call(String id, String name, JSONObject arguments, JSONObject raw) {
    }

    /**
     * @param calls  the calls of an assistant's message, otherwise empty
     * @param callId for a tool's result the call it belongs to
     * @param tool   for a tool's result the name of the tool
     */
    record Message(Role role, String text, List<Call> calls, String callId, String tool) {

        public static Message user(String text) {
            return new Message(Role.USER, text, List.of(), null, null);
        }

        public static Message assistant(String text, List<Call> calls) {
            return new Message(Role.ASSISTANT, text, List.copyOf(calls), null, null);
        }

        public static Message result(Call call, String text) {
            return new Message(Role.TOOL, text, List.of(), call.id(), call.name());
        }
    }

    record Reply(String text, List<Call> calls) {
    }

    /** Receives an answer while it is written. */
    interface Listener {

        void onText(String delta);

        void onThinking(String delta);
    }

    /**
     * Asks the model and blocks until its answer is complete.
     *
     * @param system   the system prompt; keep it unchanged in a conversation, so that a local model can reuse its work
     * @param messages the conversation, ending with a user's message or tool results
     * @param tools    function definitions, or {@code null} if the model must answer in words
     *
     * @throws IOException with a message for the user, also after {@link #cancel()}
     */
    Reply chat(String system, List<Message> messages, JSONArray tools, Listener listener) throws IOException;

    /** Stops the running request. */
    void cancel();

    String name();

    /** How many tokens the conversation may have, including the answer. */
    int contextSize();
}
