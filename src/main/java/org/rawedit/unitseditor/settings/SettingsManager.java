package org.rawedit.unitseditor.settings;

import java.util.HashMap;
import java.util.Map;

public class SettingsManager {

    private static SettingsManager instance;

    private final ProgramSettings global;
    private final Map<Class<? extends Settings>, Settings> project;

    private SettingsManager() {
        global = ProgramSettings.load(ProgramSettings.class);
        project = new HashMap<>();
    }

    public static SettingsManager getInstance() {
        if (instance == null) {
            instance = new SettingsManager();
        }
        return instance;
    }

    // ---------
    // Getter --
    // ---------

    public ProgramSettings getGlobal() {
        return global;
    }

    public <T extends Settings> T getProject(Class<T> settingsClass) {
        return getProject(settingsClass, false);
    }

    public <T extends Settings> T getProject(Class<T> settingsClass, boolean forceLoad) {
        if (project.containsKey(settingsClass) && !forceLoad) {
            return settingsClass.cast(project.get(settingsClass));
        }
        T settings = Settings.load(settingsClass);
        project.put(settingsClass, settings);
        return settings;
    }
}
