package org.rawedit.unitseditor.settings;

import java.util.Locale;
import java.util.ResourceBundle;

public enum Language {
    DEFAULT("default"),
    ENGLISH("en"),
    GERMAN("de");

    final String code;

    Language(String code) {
        this.code = code;
    }

    public String langString() {
        return "language.code.%s".formatted(code);
    }

    @Override
    public String toString() {
        return ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                getLocale(), getClass().getClassLoader()).getString(langString());
    }

    public static Locale getLocale() {
        SettingsManager settingsManager = SettingsManager.getInstance();
        Language language = settingsManager.getGlobal().getEnum(ProgramSettings.KEY_LANGUAGE, Language.class);
        return switch (language) {
            case DEFAULT -> Locale.getDefault();
            case ENGLISH -> Locale.ENGLISH;
            case GERMAN -> Locale.GERMAN;
        };
    }
}
