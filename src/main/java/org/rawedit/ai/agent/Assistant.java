package org.rawedit.ai.agent;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.llm.ChatModel;
import org.rawedit.ai.llm.ChatModel.Call;
import org.rawedit.ai.llm.ChatModel.Message;
import org.rawedit.ai.llm.ChatModel.Reply;
import org.rawedit.ai.llm.ChatModel.Role;
import org.rawedit.unitseditor.agent.AgentTool;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.ToolBox;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lets a language model solve a request with the editor's tools.
 * <p>
 * The loop is made for models of 4 to 12 billion parameters. It asks once per round, keeps the system prompt and the
 * tools unchanged so that a local server can reuse its work, and catches the typical mistakes of small models: the same
 * call again and again, empty answers, announcing a step instead of doing it, and claiming a change that never happened.
 */
public final class Assistant {

    /** Follows a run. Called on the thread of {@link #run}. */
    public interface Observer extends ChatModel.Listener {

        void onToolStart(Call call, AgentTool tool);

        void onToolEnd(Call call, AgentTool tool, ToolBox.Result result);

        /** Text shown so far belongs to a finished step; a new one begins. */
        void onRoundEnd();

        /** Text of this round was wrong and should disappear. */
        void onDiscard();

        /**
         * Asks the user for permission and blocks until there is an answer.
         */
        boolean approve(Call call, AgentTool tool);
    }

    private static final int CHARS_PER_TOKEN = 3;
    private static final int OLD_RESULT = 400;

    private static final Pattern CLAIM = Pattern.compile(
            "(?is)\\b(i(?:'ve| have)|has been|have been|successfully|ich habe|habe ich|wurden?|erfolgreich)\\b.{0,120}?"
                    + "\\b(changed|updated|set|added|created|saved|removed|copied|edited|geändert|angepasst|gesetzt"
                    + "|hinzugefügt|erstellt|angelegt|gespeichert|entfernt|kopiert|aktualisiert|erhöht|verringert)\\b");
    private static final Pattern ANNOUNCEMENT = Pattern.compile(
            "(?is)\\b(i will|i'll|let me|i am going to|i'm going to|ich werde|lass mich|ich schaue|ich suche|ich lese"
                    + "|ich prüfe)\\b[^?]{0,200}$");

    private final ChatModel model;
    private final ToolBox tools;
    private final JSONArray functions;
    private final String systemPrompt;
    private final int maxRounds;
    private final boolean approveEdits;
    private volatile boolean stopped;

    /**
     * @param approveEdits whether to ask before every change in an editor, not only before writing to disk
     */
    public Assistant(ChatModel model, ToolBox tools, String systemPrompt, int maxRounds, boolean approveEdits) {
        this.model = model;
        this.tools = tools;
        this.functions = tools.functions();
        this.systemPrompt = systemPrompt;
        this.maxRounds = Math.max(2, maxRounds);
        this.approveEdits = approveEdits;
    }

    public void stop() {
        stopped = true;
        model.cancel();
    }

    /**
     * Answers a request. Blocks until the answer is complete.
     *
     * @param history the conversation so far; the new messages are added to it
     * @param context what is true right now, e.g. the open file. It is put in front of this request only
     * @param request the user's words
     *
     * @return the final answer
     *
     * @throws IOException if the model cannot be reached or was stopped
     */
    public String run(List<Message> history, String context, String request, Observer observer) throws IOException {
        stopped = false;
        int turn = history.size();
        String language = languageOf(request);
        history.add(Message.user(context.isBlank() ? request : "<context>\n" + context + "\n</context>\n\n" + request));

        Map<String, ToolBox.Result> done = new HashMap<>();
        boolean changed = false, corrected = false, nudged = false;
        int empty = 0;
        // Hints that only make sense in this run and are not kept
        List<Message> hints = new ArrayList<>();
        for (int round = 1; ; round++) {
            boolean last = round >= maxRounds;
            if (last) hints.add(Message.user("Answer now with what you know. You cannot use more tools."));
            List<Message> messages = fit(history, turn);
            messages.addAll(hints);
            Reply reply;
            try {
                reply = model.chat(systemPrompt, messages, last ? null : functions, observer);
            } catch (IOException e) {
                // Cancelling a request ends in all kinds of errors
                checkStopped();
                throw e;
            }
            checkStopped();
            hints.clear();

            if (reply.calls().isEmpty() || last) {
                String text = reply.text().strip();
                if (text.isEmpty() && empty++ < 2 && !last) {
                    hints.add(Message.user("Your answer was empty. Use a tool or answer the request."));
                    continue;
                }
                if (!last && !changed && !corrected && CLAIM.matcher(text).find() && asksForChange(request)) {
                    corrected = true;
                    observer.onDiscard();
                    hints.add(Message.assistant(text, List.of()));
                    hints.add(Message.user("You have not changed anything yet, because you did not call a tool. "
                            + "Call the right tool now, or say honestly that nothing was changed."));
                    continue;
                }
                if (!last && !nudged && (text.length() < 400 && ANNOUNCEMENT.matcher(text).find() || namesTool(text))) {
                    nudged = true;
                    observer.onDiscard();
                    hints.add(Message.assistant(text, List.of()));
                    hints.add(Message.user("The user cannot call tools, only you can. Do not announce it, do it: "
                            + "call the tool now and then give the complete answer."));
                    continue;
                }
                history.add(Message.assistant(text, List.of()));
                return text;
            }

            history.add(Message.assistant(reply.text().strip(), reply.calls()));
            observer.onRoundEnd();
            for (int i = 0; i < reply.calls().size(); i++) {
                Call call = reply.calls().get(i);
                checkStopped();
                AgentTool tool = tools.find(call.name());
                String key = (tool == null ? call.name() : tool.name()) + canonical(call.arguments());
                ToolBox.Result result = done.get(key);
                if (result != null) {
                    result = new ToolBox.Result(false, "You already made exactly this call. Its result was: "
                            + shorten(result.text()) + "\nUse it, or try something else.");
                } else {
                    observer.onToolStart(call, tool);
                    boolean ask = tool != null && (tool.effect() == Effect.COMMIT
                            || approveEdits && tool.effect() == Effect.EDIT);
                    if (ask && !observer.approve(call, tool)) {
                        result = new ToolBox.Result(false, "The user declined this. Do not try it again, ask what they want.");
                    } else {
                        result = tools.run("Copilot", call.name(), call.arguments());
                    }
                    checkStopped();
                    if (result.ok() && tool != null && tool.effect() != Effect.READ) {
                        changed = true;
                        // What was read before may be different now
                        done.clear();
                    }
                    done.put(key, result);
                    observer.onToolEnd(call, tool, result);
                }
                String text = result.ok() ? result.text() : "ERROR: " + result.text();
                // Small models fall into the language of the results, which are English
                if (i == reply.calls().size() - 1) text += "\n\n(Write your answer to the user in " + language + ".)";
                history.add(Message.result(call, text));
            }
        }
    }

    /** Whether an answer sends the user to a tool, which only the model can use. */
    private boolean namesTool(String text) {
        return tools.tools().stream().anyMatch(tool -> text.contains(tool.name()));
    }

    static String languageOf(String request) {
        long german = GERMAN.matcher(request).results().count(), english = ENGLISH.matcher(request).results().count();
        if (german == english) return "the language of the request";
        return german > english ? "German" : "English";
    }

    private static final Pattern GERMAN = Pattern.compile("(?iU)[äöüß]|\\b(der|die|das|den|dem|ein|eine|einen|ist|sind|"
            + "und|nicht|wie|was|wo|welche[rsnm]?|von|auf|mit|für|setze|zeig|mach|erstelle|gibt|bitte)\\b");
    private static final Pattern ENGLISH = Pattern.compile("(?i)\\b(the|is|are|what|which|how|of|to|and|please|set|"
            + "make|show|where|does|for|with)\\b");

    private void checkStopped() throws IOException {
        if (stopped) throw new IOException("Stopped");
    }

    /** JSON objects do not keep the order of their keys. */
    private static String canonical(JSONObject arguments) {
        return new java.util.TreeMap<>(arguments.toMap()).toString();
    }

    private static boolean asksForChange(String request) {
        return !request.strip().endsWith("?") || CHANGE.matcher(request).find();
    }

    private static final Pattern CHANGE = Pattern.compile("(?i)(can|could|would|please|kannst|könntest|bitte|mach)");

    // ----------
    // Context --
    // ----------

    /**
     * The part of the conversation that fits into the model's context. Results of earlier requests are shortened first,
     * then the oldest requests are left out as a whole.
     */
    private List<Message> fit(List<Message> history, int turn) {
        int budget = (model.contextSize() - 1500) * CHARS_PER_TOKEN - systemPrompt.length() - functions.toString().length();
        List<Message> result = new ArrayList<>();
        for (int i = 0; i < history.size(); i++) {
            Message m = history.get(i);
            boolean old = i < turn && m.role() == Role.TOOL && m.text().length() > OLD_RESULT;
            result.add(old ? new Message(m.role(), shorten(m.text()), m.calls(), m.callId(), m.tool()) : m);
        }
        int size = result.stream().mapToInt(Assistant::size).sum();
        int current = turn;
        while (size > budget && current > 0) {
            // Up to the next user's message, so that no result loses its call
            do {
                size -= size(result.removeFirst());
                current--;
            } while (current > 0 && result.getFirst().role() != Role.USER);
        }
        // A single long request: shorten its oldest results, but never the latest
        for (int i = 0; size > budget && i < result.size() - 2; i++) {
            Message m = result.get(i);
            if (m.role() != Role.TOOL || m.text().length() <= OLD_RESULT) continue;
            Message shorter = new Message(m.role(), shorten(m.text()), m.calls(), m.callId(), m.tool());
            size += size(shorter) - size(m);
            result.set(i, shorter);
        }
        return result;
    }

    private static int size(Message m) {
        int size = m.text().length() + 20;
        for (Call c : m.calls()) size += c.arguments().toString().length() + 30;
        return size;
    }

    private static String shorten(String text) {
        return text.length() <= OLD_RESULT ? text : text.substring(0, OLD_RESULT) + "... (shortened)";
    }
}
