package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.EnumDefinition;
import org.rawedit.unitseditor.docs.ValueKind;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What a tag is edited with. It follows from the documentation and, for everything the documentation does not know,
 * from the value.
 */
public enum FieldKind {
    TEXT, NUMBER, BOOL,
    /** One of several documented values. */
    CHOICE,
    /** Several names. */
    LIST,
    /** The name of another object. */
    REFERENCE,
    MODEL, TEXTURE, TEXT_KEY, TEXT_KEYS,
    /** Other tags. */
    BLOCK;

    private static final Set<String> BOOLEANS = Set.of("yes", "no", "true", "false");

    public static FieldKind of(String tag, DocEntry doc, EnumDefinition values, String context, String value) {
        String name = tag.toLowerCase(Locale.ROOT);
        String sample = value != null && !value.isBlank() ? value
                : doc == null || doc.usage(context).example() == null ? "" : doc.usage(context).example();
        ValueKind kind = doc == null ? null : doc.valueKind();
        if (kind == ValueKind.BLOCK) return BLOCK;
        if (kind == ValueKind.BOOL || kind == null) {
            if (kind != null && sample.isEmpty() || BOOLEANS.contains(sample.toLowerCase(Locale.ROOT))) return BOOL;
        }
        if (kind == ValueKind.INT || kind == ValueKind.FLOAT) return NUMBER;
        if (kind != null && kind.isNumeric()) return TEXT;
        if (isTexts(name, kind, sample)) return kind == ValueKind.NAMES && !name.equals("tooltip_text")
                || sample.trim().matches("(?s).*[\\s,|]+.*") ? TEXT_KEYS : TEXT_KEY;
        if (values != null) return values.isMultiple() || isList(doc) ? LIST : CHOICE;
        if (kind == ValueKind.TEXTURE || endsWith(sample, ".tga", ".dds")) return TEXTURE;
        if (name.endsWith("model_name") || name.equals("model_to_attach") || endsWith(sample, ".alo")) return MODEL;
        if (kind == null) return sample.matches("[+-]?[\\d.]+f?") ? NUMBER : TEXT;
        return switch (kind) {
            case OBJECTS, MASK -> LIST;
            case OBJECT, FACTION, SFX, SPEECH, MUSIC -> REFERENCE;
            case NAMES -> isList(doc) ? LIST : TEXT;
            default -> doc.type().startsWith("string") && name.contains("sfxevent") ? REFERENCE : TEXT;
        };
    }

    private static boolean isTexts(String name, ValueKind kind, String sample) {
        if (kind == ValueKind.TEXTID || name.equals("encyclopedia_text") || name.equals("tooltip_text")) return true;
        return (kind == null || kind == ValueKind.TEXT || kind == ValueKind.NAMES)
                && sample.regionMatches(true, 0, "TEXT_", 0, 5);
    }

    private static boolean isList(DocEntry doc) {
        return doc.type().startsWith("list");
    }

    private static boolean endsWith(String value, String... ends) {
        String lower = value.toLowerCase(Locale.ROOT);
        return List.of(ends).stream().anyMatch(lower::endsWith);
    }

    /** Whether the value consists of several names. */
    public boolean isMultiple() {
        return this == LIST || this == TEXT_KEYS;
    }
}
