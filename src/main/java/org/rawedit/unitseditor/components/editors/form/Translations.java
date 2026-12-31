package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.settings.Language;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The localized texts behind the text keys of a form. Changes are made in the texts of the project at once and saved
 * together with the file of the editor.
 */
public final class Translations {

    private record Text(String language, String key) {
    }

    /** The language all forms show. */
    private static String language;

    /** What the texts changed here were before. */
    private final Map<Text, String> changed = new LinkedHashMap<>();
    private final BiConsumer<String, String> onChanged;

    /**
     * @param onChanged called with language and key after a text was changed here
     */
    public Translations(BiConsumer<String, String> onChanged) {
        this.onChanged = onChanged;
    }

    static List<String> languages() {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        return texts == null ? List.of() : Arrays.stream(texts.getLanguages()).sorted().toList();
    }

    /** The shown language, at first that of the program if there are texts for it. Null without any texts. */
    static String language() {
        List<String> languages = languages();
        if (language != null && languages.contains(language)) return language;
        String own = Language.getLocale().getDisplayLanguage(Locale.ENGLISH).toLowerCase(Locale.ROOT);
        for (String wanted : List.of(own, "english")) if (languages.contains(wanted)) return wanted;
        return languages.isEmpty() ? null : languages.getFirst();
    }

    static void setLanguage(String language) {
        Translations.language = language;
    }

    /** The text of a key, or null if there is none. */
    static String get(String key) {
        String language = language();
        String known = language == null ? null : find(language, key);
        return known == null ? null : Instance.getLanguageCollection().getValue(language, known);
    }

    /** The key as it is written in the file: the game ignores the case. */
    private static String find(String language, String key) {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        if (texts.getValue(language, key) != null) return key;
        String upper = key.toUpperCase(Locale.ROOT);
        return texts.getValue(language, upper) != null ? upper : null;
    }

    void set(String key, String value) {
        String language = language();
        if (language == null || key.isBlank()) return;
        DATLanguageCollection texts = Instance.getLanguageCollection();
        String known = find(language, key);
        String old = known == null ? null : texts.getValue(language, known);
        if (value.equals(old)) return;
        if (known == null) {
            known = key.toUpperCase(Locale.ROOT);
            texts.addEntry(known, value, language);
        } else {
            texts.getDAT(language).editValue(known, value);
        }
        changed.putIfAbsent(new Text(language, known), old == null ? "" : old);
        onChanged.accept(language, known);
    }

    public boolean isChanged() {
        return !changed.isEmpty();
    }

    /** Writes the changed texts into their files. */
    public void save() {
        if (changed.isEmpty()) return;
        Instance.getLanguageCollection().saveToFile(null);
        changed.clear();
    }

    /** Takes back what was not saved, when the editor closes without saving. */
    public void discard() {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        if (texts == null) return;
        changed.forEach((text, old) -> {
            DATFile file = texts.getDAT(text.language);
            if (file != null) file.editValue(text.key, old);
            onChanged.accept(text.language, text.key);
        });
        changed.clear();
    }
}
