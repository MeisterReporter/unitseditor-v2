package org.rawedit.unitseditor.settings;

import java.util.ArrayList;
import java.util.Map;

public class ProgramSettings extends Settings {

    public static final String KEY_LAST_OPEN_PROJECT = "lastOpenProject";
    public static final String KEY_RECENT_PROJECTS = "recentProjects";
    public static final String KEY_LANGUAGE = "language";
    public static final String KEY_EXECUTABLE_PATH = "executablePath";
    public static final String KEY_GAME_VENDOR = "gameVendor";
    public static final String KEY_EXTERNAL_TOOLS = "externalTools";
    public static final String KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR = "particleEditor";
    public static final String KEY_EXTERNAL_TOOLS_MAP_EDITOR = "mapEditor";
    public static final String KEY_ENABLE_AI = "enableAI";
    public static final String KEY_STARTUP_COMPLETE = "startupComplete";

    public ProgramSettings() {
        super(System.getProperty("user.home") + "/.ue/global.json");
    }

    @Override
    void toDefaults() {
        properties.put(KEY_LAST_OPEN_PROJECT, null);
        properties.put(KEY_RECENT_PROJECTS, new ArrayList<String>());
        properties.put(KEY_EXECUTABLE_PATH, null);
        properties.put(KEY_GAME_VENDOR, 0);
        properties.put(KEY_LANGUAGE, Language.DEFAULT.name());
        properties.put(KEY_EXTERNAL_TOOLS, Map.of(
                KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR, false,
                KEY_EXTERNAL_TOOLS_MAP_EDITOR, false
        ));
        properties.put(KEY_ENABLE_AI, false);
        properties.put(KEY_STARTUP_COMPLETE, false);
    }
}
