package org.rawedit.ai.agent;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.chat.ChatStorage;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.ai.llm.StreamCallback;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.OneOf;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The core agent that wraps a {@link LanguageModel} and executes a ReAct loop, enabling the model to call registered
 * {@link CopilotTool}s to complete complex tasks.
 *
 * <h2>ReAct Loop</h2>
 * <ol>
 *   <li>Inject tool documentation into the system prompt</li>
 *   <li>Query the LLM with the user message</li>
 *   <li>Parse the response for {@code <tool_call>} blocks</li>
 *   <li>Execute found tool calls (with confirmation if required)</li>
 *   <li>Feed results back to the LLM as {@code <tool_result>} messages</li>
 *   <li>Repeat until no more tool calls are found or the iteration limit is reached</li>
 *   <li>Return the final text response via {@link AgentCallback#onComplete(String)}</li>
 * </ol>
 *
 * <h2>Tool Call XML Format</h2>
 * <pre>{@code
 * <tool_call>
 *   <n>read_file</n>
 *   <params>{"path": "units/StarDestroyer.xml"}</params>
 * </tool_call>
 * }</pre>
 */
public class CopilotAgent {

    private static final Logger log = Logger.getClientInstance();

    public static final String AGENT_CHAT_PREFIX = "4G3NT_";

    /**
     * Ordered fallback patterns for parsing tool calls from LLM responses. Small models often deviate from the
     * canonical format, so we try multiple patterns.
     * <p>
     * Supported formats:
     * <p>
     * Canonical:  {@code <tool_call><n>name</n><params>{...}</params></tool_call>}
     * <p>
     * Compact:    {@code <tool_call>tool_name{...}</tool_call>}
     * <p>
     * JSON-only:  {@code <tool_call>{"name":"tool","parameters":{...}}</tool_call>}
     */
    private static final List<Pattern> TOOL_CALL_PATTERNS = List.of(
            // Canonical: <n>name</n><params>{...}</params>
            Pattern.compile("<tool_call>\\s*<name>(.*?)<\\/name>\\s*<params>(.*?)<\\/params>\\s*<\\/tool_call>",
                    Pattern.DOTALL),
            // Freeform: tool_name on its own line, then JSON (what small models often produce)
            Pattern.compile("<tool_call>\\s*([a-zA-Z_][a-zA-Z0-9_]*)\\s*(\\{.*?\\})\\s*<\\/tool_call>", Pattern.DOTALL),
            // Full JSON: {"name":"tool","parameters":{...}}
            Pattern.compile("<tool_call>\\s*([{].*?[}])\\s*<\\/tool_call>", Pattern.DOTALL)
    );

    private static final Pattern JSON_ARRAY_PATTERN = Pattern.compile("\\[.*?\\]", Pattern.DOTALL);

    private final LanguageModel model;
    private final ToolRegistry registry;

    /**
     * Maximum tool invocations per agent run. 0 = unlimited.
     */
    private int maxToolCalls;

    private boolean interrupted;
    private Thread runThread;

    private ChatStorage chatStorage;
    /**
     * A separate chat of the agent to track results and tool calls without polluting the user's chat history.
     */
    private Chat agentChat;

    // ----------------
    // Constructor ----
    // ----------------

    private CopilotAgent(Builder builder) {
        this.model = builder.model;
        this.registry = builder.registry;
        this.maxToolCalls = builder.maxToolCalls;
    }

    // ----------------
    // Public API -----
    // ----------------

    /**
     * Runs the agent for the given user input on a background thread.
     *
     * <p>The provided {@link AgentCallback} receives streaming tokens, tool call events,
     * confirmation requests, and the final response.</p>
     *
     * @param userInput the user's message
     * @param callback  UI callback to receive events
     */
    public void run(String userInput, AgentCallback callback) {
        this.runThread = new Thread(() -> {
            try {
                callback.onStart();
                interrupted = false;
                runLoop(userInput, callback);
            } catch (Exception e) {
                log.error("CopilotAgent fatal error: " + e.getMessage());
                callback.onError(e);
            }
        }, "copilot-agent");
        this.runThread.start();
    }

    public void stop() {
        this.interrupted = true;
        this.runThread.interrupt();
        this.model.disableStreaming();
    }

    public String getToolStatusMessage(String toolName) {
        return registry.getToolStatusMessage(toolName).formatted(model.getName());
    }

    // ----------------
    // Agent Loop -----
    // ----------------

    private void runLoop(String userInput, AgentCallback callback) throws Exception {
        // Inject tool documentation into the system prompt via a wrapper model
        AgentLanguageModelWrapper wrappedModel = new AgentLanguageModelWrapper(model, registry);
        // Save users input to chat
        this.agentChat.messages.add(ChatMessage.create(ChatMessage.Role.USER, userInput));
        this.chatStorage.save();

        String currentInput = userInput;
        int reActCount = 0;

        AgentRunState state = AgentRunState.PLAN;

        int numPlannedTools = 0;
        List<String> plannedTools = new ArrayList<>();
        List<ToolResult> toolResults = new ArrayList<>();

        while (!interrupted) {
            if (maxToolCalls > 0 && reActCount >= maxToolCalls) {
                log.warning("Max ReAct count reached. Aborting");
                break;
            }

            if (state == AgentRunState.PLAN) {
                // Plan out Steps
                if (!registry.isEmpty()) {
                    plannedTools = new ArrayList<>(planToolCalls(currentInput));
                    numPlannedTools = plannedTools.size();
                    log.message("Copilot's plan: " + plannedTools);
                }
                state = AgentRunState.TOOL_CALL;
            } else if (state == AgentRunState.TOOL_CALL) {
                // Execute Steps
                List<String> removeTools = new ArrayList<>();
                for (String toolName : plannedTools) {
                    CopilotTool tool = registry.get(toolName);
                    if (tool == null) {
                        log.warning("CopilotAgent: planned tool not found: " + toolName);
                        numPlannedTools--;
                        removeTools.add(toolName); // Remove tool that was not found
                        continue;
                    }

                    OneOf<ToolCall, String> buildCall = buildToolCall(currentInput, tool);
                    if (buildCall.hasA()) {
                        ToolCall call = buildCall.getA();
                        callback.onToolCall(call);
                        String result = executeWithConfirmation(call, callback);
                        callback.onToolResult(call, result);
                        toolResults.add(new ToolResult(toolName, call.params, result));
                        // Remove executed tool
                        removeTools.add(toolName);
                        // Save Tool Call and Result
                        this.agentChat.messages.add(ChatMessage.create(
                                ChatMessage.Role.ASSISTANT,
                                CopilotSystemPrompt.RESULT_TOOL_CALL.formatted(toolName, result)
                        ));
                        this.chatStorage.save();
                    } else if (buildCall.hasB()) {
                        log.warning("CopilotAgent: model produced no valid call for: " + toolName);
                        log.error(buildCall.getB());
                        if (endsWith(buildCall.getB(), "[skip]")) {
                            log.info("Tool Call no longer required, skipping");
                            removeTools.add(toolName);
                            numPlannedTools--;
                        }
                    } else {
                        throw new IllegalStateException("OneOf must have either ToolCall or Response, " +
                                "something must have gone terribly wrong");
                    }
                }
                plannedTools.removeAll(removeTools); // Remove tools that were executed or not found
                if (toolResults.size() == numPlannedTools) { // Check if tool execution is finished
                    state = AgentRunState.VERIFY;
                }
            } else if (state == AgentRunState.VERIFY) {
                // Finalize
                String raw = wrappedModel.query(buildFinalizePrompt(currentInput, toolResults),
                        new StreamCallbackAdapter(callback));
                String text = model.getTextFromResponse(raw);
                // Save response
                this.agentChat.messages.add(ChatMessage.create(ChatMessage.Role.ASSISTANT, text));
                this.chatStorage.save();
                currentInput = text;
                if (endsWith(text, "[continue]")) {
                    state = AgentRunState.PLAN;
                } else break;
            }

            reActCount++;
        }

        if (!interrupted) callback.onComplete(currentInput);
    }

    // -------------------------
    // Phase 1: Plan -----------
    // -------------------------

    private List<String> planToolCalls(String userInput) throws Exception {
        model.disableStreaming();
        model.setSaveInput(true);
        model.setSaveOutput(true);
        String raw = model.query(buildPlanPrompt(userInput));
        String text = stripThinkingTags(model.getTextFromResponse(raw));

        return parseJsonArrayResponse(text).stream()
                .map(String::trim)
                .filter(name -> registry.get(name) != null)
                .distinct()
                .limit(maxToolCalls)
                .toList();
    }

    private String buildPlanPrompt(String userInput) {
        StringBuilder sb = new StringBuilder();
        for (CopilotTool tool : registry.getAll()) {
            sb.append("- ").append(tool.getName()).append(": ").append(tool.getDescription()).append("\n");
        }
        return CopilotSystemPrompt.PROMPT_PLAN.formatted(sb.toString(), userInput);
    }

    private List<String> parseJsonArrayResponse(String text) {
        Matcher m = JSON_ARRAY_PATTERN.matcher(text);
        if (!m.find()) return List.of();
        try {
            JSONArray arr = new JSONArray(m.group());
            List<String> result = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) result.add(arr.getString(i));
            return result;
        } catch (Exception e) {
            log.warning("CopilotAgent: failed to parse plan: " + text);
            return List.of();
        }
    }

    // -------------------------
    // Phase 2: Execute --------
    // -------------------------

    private OneOf<ToolCall, String> buildToolCall(String userInput, CopilotTool tool) throws Exception {
        model.disableStreaming();
        model.setSaveInput(true);
        model.setSaveOutput(true);
        String input = buildExecutePrompt(userInput, tool);
        String raw = model.query(input);
        String text = stripThinkingTags(model.getTextFromResponse(raw));
        List<ToolCall> calls = parseToolCalls(text);
        return calls.isEmpty() ? OneOf.b(text) : OneOf.a(calls.getFirst());
    }

    private String buildExecutePrompt(String userInput, CopilotTool tool) {
        return CopilotSystemPrompt.PROMPT_TOOL.formatted(tool.getName(), tool.getParameterSchema(), userInput);
    }

    // -------------------------
    // Phase 3: Finalize -------
    // -------------------------

    private String buildFinalizePrompt(String userInput, List<ToolResult> toolResults) {
        /*StringBuilder sbTools = new StringBuilder();
        for (CopilotTool tool : registry.getAll()) {
            sbTools.append("- ").append(tool.getName()).append(": ").append(tool.getDescription()).append("\n");
        }*/

        StringBuilder sbResults = new StringBuilder();
        for (ToolResult r : toolResults) {
            sbResults.append("## ").append(r.toolName).append("\n");
            sbResults.append(r.result).append("\n\n");
        }

        return CopilotSystemPrompt.PROMPT_FINALIZE.formatted(sbResults.toString(), userInput);
    }

    // ----------------
    // Tool Execution -
    // ----------------

    /**
     * Executes a tool call, requesting user confirmation if the tool requires it. Blocks until the user responds if
     * confirmation is needed.
     */
    private String executeWithConfirmation(ToolCall call, AgentCallback callback) {
        CopilotTool tool = registry.get(call.toolName);
        if (tool == null) {
            return "Error: Tool '" + call.toolName + "' not found.";
        }

        if (tool.requiresConfirmation()) {
            // Block until user approves or rejects
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean approved = new AtomicBoolean(false);

            callback.onConfirmationRequired(call, new AgentCallback.ConfirmationCallback() {
                @Override
                public void approve() {
                    approved.set(true);
                    latch.countDown();
                }

                @Override
                public void reject() {
                    approved.set(false);
                    latch.countDown();
                }
            });

            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "Error: Confirmation was interrupted.";
            }

            if (!approved.get()) {
                return "Action was rejected by the user. Do not retry this action.";
            }
        }

        try {
            return tool.execute(call.params);
        } catch (Exception e) {
            log.error("Tool '" + call.toolName + "' failed: " + e.getMessage());
            return "Error executing tool '" + call.toolName + "': " + e.getMessage();
        }
    }

    // ----------------
    // Parsing --------
    // ----------------

    /**
     * Parses all tool calls from the LLM response using multiple fallback patterns.
     * <p>
     * Tries each pattern in {@link #TOOL_CALL_PATTERNS} against the full response, collects all matches across all
     * patterns, then deduplicates by raw match text to avoid double-counting when multiple patterns match the same
     * block.
     */
    public static List<ToolCall> parseToolCalls(String responseText) {
        List<ToolCall> calls = new ArrayList<>();
        // Track matched regions to avoid duplicates across patterns
        Set<Integer> matchedStarts = new HashSet<>();

        for (Pattern pattern : TOOL_CALL_PATTERNS) {
            Matcher matcher = pattern.matcher(responseText);
            while (matcher.find()) {
                int start = matcher.start();
                if (matchedStarts.contains(start)) continue; // already parsed by earlier pattern
                matchedStarts.add(start);

                String rawXml = matcher.group(0);
                String toolName;
                JSONObject params;

                int groupCount = matcher.groupCount();

                if (groupCount == 1) {
                    // JSON-only format: {"name":"tool","parameters":{...}}
                    String json = matcher.group(1).trim();
                    ParsedToolCall parsed = parseJsonToolCall(json);
                    if (parsed == null) continue;
                    toolName = parsed.name;
                    params = parsed.params;
                } else {
                    // Two-group format: group(1)=name, group(2)=params JSON
                    String nameOrJson = matcher.group(1).trim();
                    String paramsRaw = matcher.group(2).trim();

                    // Check if group(1) is itself a JSON (shouldn't happen, but guard)
                    if (nameOrJson.startsWith("{")) {
                        ParsedToolCall parsed = parseJsonToolCall(nameOrJson);
                        if (parsed == null) continue;
                        toolName = parsed.name;
                        params = parsed.params;
                    } else {
                        toolName = nameOrJson;
                        params = parseParams(toolName, paramsRaw);
                    }
                }

                if (toolName == null || toolName.isBlank()) continue;
                calls.add(new ToolCall(toolName, params, rawXml));
                log.debug("Parsed tool call: " + toolName + " params=" + params);
            }
        }

        return calls;
    }

    /**
     * Parses a JSON object into tool name + params. Handles both {"name":"tool","parameters":{...}} and
     * {"name":"tool","params":{...}}.
     */
    private static ParsedToolCall parseJsonToolCall(String json) {
        try {
            JSONObject root = new JSONObject(json);
            String name = root.optString("name", root.optString("tool", null));
            if (name == null) return null;
            JSONObject params = root.optJSONObject("parameters");
            if (params == null) params = root.optJSONObject("params");
            if (params == null) params = new JSONObject();
            return new ParsedToolCall(name, params);
        } catch (Exception e) {
            log.warning("Failed to parse JSON tool call: " + json);
            return null;
        }
    }

    /**
     * Parses a raw params string into a JSONObject, with fallback to empty.
     */
    private static JSONObject parseParams(String toolName, String paramsRaw) {
        try {
            return new JSONObject(paramsRaw);
        } catch (Exception e) {
            log.warning("Failed to parse params for '" + toolName + "': " + paramsRaw);
            return new JSONObject();
        }
    }

    /**
     * Removes {@code <think>...</think>} tags that reasoning models (e.g. DeepSeek-R1, QwQ) include in their output
     * before the final response.
     */
    private String stripThinkingTags(String text) {
        return text.replaceAll("(?s)<think>.*?</think>\\s*", "").trim();
    }

    private boolean endsWith(String response, String needle) {
        List<String> lines = Arrays.asList(response.split("\n"));
        String line = lines.getLast().toLowerCase();
        return line.contains(needle.toLowerCase());
    }

    // ─────────
    // Setter ──
    // ─────────

    public void setChat(Chat chat) {
        if (chat == null) {
            return;
        }
        SettingsManager manager = SettingsManager.getInstance();
        chatStorage = manager.getProject(ChatStorage.class);
        String agenticChat = AGENT_CHAT_PREFIX + chat.uuid;
        chatStorage.getChats().stream()
                .filter(c -> c.name.equals(agenticChat))
                .findFirst()
                .ifPresentOrElse(
                        c -> {
                            this.agentChat = c;
                        },
                        () -> {
                            this.agentChat = Chat.createNewChat(agenticChat);
                            this.chatStorage.addChat(this.agentChat);
                            this.chatStorage.save();
                        }
                );
        model.setChat(this.agentChat);
    }

    // ──────────
    // Builder ──
    // ──────────

    public static class Builder {

        private final LanguageModel model;
        private final ToolRegistry registry = new ToolRegistry();
        private int maxToolCalls = 10;

        public Builder(LanguageModel model) {
            this.model = model;
        }

        public Builder registerTool(CopilotTool tool) {
            registry.register(tool);
            return this;
        }

        /**
         * Sets the maximum number of tool calls per agent run. Set to {@code 0} for unlimited.
         */
        public Builder maxToolCalls(int max) {
            this.maxToolCalls = max;
            return this;
        }

        public CopilotAgent build() {
            return new CopilotAgent(this);
        }
    }

    // ─────────────────
    // Internal Enums ──
    // ─────────────────

    private enum AgentRunState {
        PLAN,
        TOOL_CALL,
        VERIFY,
    }

    // -------------------------
    // Internal Records --------
    // -------------------------

    private record ParsedToolCall(String name, JSONObject params) {
    }

    private record ToolResult(String toolName, JSONObject params, String result) {
    }

    // --------------------------------
    // Internal: StreamCallback Adapter
    // --------------------------------

    /**
     * Adapts {@link AgentCallback} streaming events to the {@link StreamCallback} interface expected by the
     * {@link LanguageModel}.
     */
    private record StreamCallbackAdapter(AgentCallback callback) implements StreamCallback {
        @Override
        public void onToken(String token) {
            callback.onToken(token);
        }

        @Override
        public void onStart() {
            // forwarded via AgentCallback.onStart already
        }

        @Override
        public void onComplete(String fullResponse) {
            // handled by agent loop, not here
        }

        @Override
        public void onError(Exception e) {
            callback.onError(e);
        }
    }

    // --------------------------------
    // Internal: Tool-aware LLM Wrapper
    // --------------------------------

    /**
     * Wraps the underlying {@link LanguageModel} to inject the tool documentation block into every query without
     * modifying the original model's system prompt.
     */
    private static class AgentLanguageModelWrapper {

        private final LanguageModel model;
        private final ToolRegistry registry;

        AgentLanguageModelWrapper(LanguageModel model, ToolRegistry registry) {
            this.model = model;
            this.registry = registry;
        }

        String query(String input, StreamCallback streamCallback) throws Exception {
            model.enableStreaming(streamCallback);
            model.setUseSystemPrompt(true);
            model.setSaveInput(false);
            model.setSaveOutput(false);
            // Note: streaming callback is set externally on the model before run() is called
            return model.query(input);
        }
    }
}