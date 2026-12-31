package org.rawedit.unitseditor.settings;

import org.rawedit.ai.llm.LargeLanguageModels;
import org.rawedit.ai.llm.ModelProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class ProgramSettings extends Settings {

    public static final String KEY_LAST_OPEN_PROJECT = "lastOpenProject";
    public static final String KEY_RECENT_PROJECTS = "recentProjects";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_EXECUTABLE_PATH = "executablePath";
    /** The program of EAW Advanced or its folder, {@code null} to look for it. */
    public static final String KEY_EAW_ADVANCED_PATH = "eawAdvancedPath";
    public static final String KEY_GAME_VENDOR = "gameVendor";
    public static final String KEY_EXTERNAL_TOOLS = "externalTools";
    public static final String KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR = "particleEditor";
    public static final String KEY_EXTERNAL_TOOLS_MAP_EDITOR = "mapEditor";
    public static final String KEY_TERMINAL_SHELL_PATH = "terminalShellPath";
    public static final String KEY_TERMINAL_FONT_FAMILY = "terminalFontFamily";
    public static final String KEY_TERMINAL_FONT_SIZE = "terminalFontSize";
    public static final String KEY_ENABLE_AI = "enableAI";
    public static final String KEY_AI_PROVIDER = "aiProvider";
    public static final String KEY_AI_PROVIDER_URL = "aiProviderUrl";
    public static final String KEY_AI_API_KEY = "aiApiKey";
    public static final String KEY_AI_MODEL = "aiModel";
    public static final String KEY_AI_MODEL_VARIANT = "aiModelVariant";
    public static final String KEY_AI_MAX_TOOL_CALLS = "aiMaxToolCalls";
    public static final String KEY_AI_CONTEXT_SIZE = "aiContextSize";
    /** Whether the Copilot asks before every change in an editor. Before writing to disk it always asks. */
    public static final String KEY_AI_APPROVE_EDITS = "aiApproveEdits";
    /** Whether external agents may connect to the editor. */
    public static final String KEY_AGENT_SERVER = "agentServer";
    public static final String KEY_AGENT_SERVER_PORT = "agentServerPort";
    public static final String KEY_STARTUP_COMPLETE = "startupComplete";

    public ProgramSettings() {
        super(System.getProperty("user.home") + "/.ue/global.json");
    }

    @Override
    protected void toDefaults() {
        // Project
        properties.put(KEY_LAST_OPEN_PROJECT, null);
        properties.put(KEY_RECENT_PROJECTS, new ArrayList<String>());
        // Executable
        properties.put(KEY_EXECUTABLE_PATH, null);
        properties.put(KEY_EAW_ADVANCED_PATH, null);
        properties.put(KEY_GAME_VENDOR, 0);
        // General Settings
        properties.put(KEY_LANGUAGE, Language.DEFAULT.name());
        // Tools
        properties.put(KEY_EXTERNAL_TOOLS, new HashMap<>(Map.of(
                KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR, false,
                KEY_EXTERNAL_TOOLS_MAP_EDITOR, false
        )));
        properties.put(KEY_TERMINAL_SHELL_PATH, null);
        properties.put(KEY_TERMINAL_FONT_FAMILY, null);
        properties.put(KEY_TERMINAL_FONT_SIZE, 13);
        // AI
        properties.put(KEY_ENABLE_AI, false);
        properties.put(KEY_AI_PROVIDER, ModelProvider.EXTERNAL.toString());
        properties.put(KEY_AI_PROVIDER_URL, "");
        properties.put(KEY_AI_API_KEY, "");
        properties.put(KEY_AI_MODEL, LargeLanguageModels.GEMINI.toString());
        properties.put(KEY_AI_MODEL_VARIANT, LargeLanguageModels.GEMINI.getSubModels().getFirst());
        properties.put(KEY_AI_MAX_TOOL_CALLS, 12);
        properties.put(KEY_AI_CONTEXT_SIZE, 16384);
        properties.put(KEY_AI_APPROVE_EDITS, false);
        properties.put(KEY_AGENT_SERVER, false);
        properties.put(KEY_AGENT_SERVER_PORT, 7432);
        // Completed Startup
        properties.put(KEY_STARTUP_COMPLETE, false);
    }
}
