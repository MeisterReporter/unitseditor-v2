package org.rawedit.unitseditor.settings;

import java.util.Locale;
import java.util.ResourceBundle;

public enum Language {
    DEFAULT("default"),
    ENGLISH("en"),
    GERMAN("de");

    /** The language of the system, before {@link #apply} replaced it. */
    private static final Locale SYSTEM = Locale.getDefault();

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

    /**
     * Uses the chosen language for the texts of JavaFX as well, e.g. those of its dialogs. Numbers always have a point,
     * as in the files of the game: a comma there would be read as the end of the number.
     */
    public static void apply() {
        Locale.setDefault(getLocale());
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
    }

    public static Locale getLocale() {
        SettingsManager settingsManager = SettingsManager.getInstance();
        Language language = settingsManager.getGlobal().getEnum(ProgramSettings.KEY_LANGUAGE, Language.class);
        return switch (language) {
            case DEFAULT -> forSystem(SYSTEM);
            case ENGLISH -> Locale.US;
            case GERMAN -> Locale.GERMANY;
        };
    }

    /**
     * The bundles exist as {@code _en_US} and {@code _de_DE} only. A locale without its country would not find them and
     * fall back to the system's language, so always return one of the two.
     */
    private static Locale forSystem(Locale system) {
        return system.getLanguage().equals(Locale.GERMAN.getLanguage()) ? Locale.GERMANY : Locale.US;
    }
}
