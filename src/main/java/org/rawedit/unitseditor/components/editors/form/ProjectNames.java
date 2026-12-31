package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.Reference;
import org.rawedit.unitseditor.references.ReferenceDocs;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.references.References;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.EnumDefinition;
import org.rawedit.unitseditor.docs.ValueKind;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * What the open project offers as the value of a tag, and where a value leads to. Everything here can take a moment, so
 * it is called from background threads.
 */
public final class ProjectNames {

    /** A possible value with a short addition such as its file or text. */
    public record Option(String name, String detail) {
    }

    private ProjectNames() {
    }

    // ----------
    // Options --
    // ----------

    static List<Option> options(Field field) {
        ReferenceSource source = References.current();
        RefKind kind = field.doc() == null ? null : Reference.kindAt(field.doc(), field.context(), 0);
        if (source != null && kind != null) {
            return source.options(kind, ReferenceDocs.language()).stream().map(o -> new Option(o.name(), o.detail()))
                    .toList();
        }
        return switch (field.kind()) {
            case MODEL -> files("Data/Art/Models", "alo");
            case TEXTURE -> textures();
            case TEXT_KEY, TEXT_KEYS -> texts();
            case NUMBER, BOOL, BLOCK -> List.of();
            default -> field.values() != null ? values(field.values()) : objects(field);
        };
    }

    private static List<Option> values(EnumDefinition values) {
        List<Option> result = new ArrayList<>();
        // The mod can add its own ones
        if (GameConstants.getDATypeData() != null) {
            List<String> own = switch (values.id()) {
                case "ArmorType" -> GameConstants.getDATypeData().getArmor();
                case "DamageType" -> GameConstants.getDATypeData().getDamage();
                default -> List.of();
            };
            own.stream().distinct().forEach(name -> result.add(new Option(name, "")));
        }
        for (EnumDefinition.Value value : values.values()) {
            if (value.ignored() || result.stream().anyMatch(o -> o.name.equalsIgnoreCase(value.name()))) continue;
            result.add(new Option(value.name(), value.text() == null ? "" : value.text()));
        }
        return result;
    }

    private static List<Option> objects(Field field) {
        IdentifierIndex index = Instance.getIdentifiers();
        if (index == null) return List.of();
        String tag = field.tag().toLowerCase(Locale.ROOT);
        DocEntry doc = field.doc();
        ValueKind kind = doc == null ? null : doc.valueKind();
        if (tag.equals("hardpoints")) return names(index.all(IdentifierIndex.Kind.HARDPOINT));
        if (tag.contains("projectile_type")) return names(index.all(IdentifierIndex.Kind.PROJECTILE));
        if (kind == ValueKind.FACTION || tag.contains("affiliation") || tag.contains("faction")) {
            return names(index.all(IdentifierIndex.Kind.FACTION));
        }
        if (field.kind() == FieldKind.TEXT) return List.of();
        String file = kind == ValueKind.SFX || tag.contains("sfxevent") ? "sfxevent"
                : kind == ValueKind.SPEECH ? "speechevent" : kind == ValueKind.MUSIC ? "musicevent" : null;
        Predicate<File> wanted = file == null ? f -> !f.getName().toLowerCase(Locale.ROOT).startsWith("sfxevent")
                : f -> f.getName().toLowerCase(Locale.ROOT).startsWith(file);
        List<Option> result = new ArrayList<>();
        index.objects().forEach((name, entries) -> {
            File own = entries.getFirst().file();
            if (wanted.test(own)) result.add(new Option(name, own.getName()));
        });
        return result;
    }

    private static List<Option> names(Map<String, List<File>> names) {
        List<Option> result = new ArrayList<>();
        names.forEach((name, files) -> result.add(new Option(name, files.isEmpty() ? "" : files.getFirst().getName())));
        return result;
    }

    private static List<Option> files(String folder, String extension) {
        ResourceIndex resources = Instance.getResources();
        return resources == null ? List.of() : resources.list(folder, extension).stream()
                .map(l -> new Option(l.fileName(), l.tier().editable() ? "" : l.tier().name())).toList();
    }

    private static List<Option> textures() {
        List<Option> result = new ArrayList<>();
        MegaTextureDirectory icons = Instance.getMegaTextureDirectory();
        if (icons != null && icons.isLoaded()) {
            icons.getTextureDirectory().getKeys().forEach(key -> result.add(new Option(key, "")));
        }
        result.addAll(files("Data/Art/Textures", "tga"));
        result.addAll(files("Data/Art/Textures", "dds"));
        return result;
    }

    private static List<Option> texts() {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        String language = Translations.language();
        if (texts == null || language == null) return List.of();
        List<Option> result = new ArrayList<>();
        for (String key : texts.getKeyStrings(language)) {
            String value = texts.getValue(language, key);
            result.add(new Option(key, value == null ? "" : value.replaceAll("\\s+", " ")));
        }
        return result;
    }

    // ---------
    // Places --
    // ---------

    /**
     * Where a value leads to: the object, text or file it names.
     *
     * @return null if there is nothing of the name
     */
    static IdentifierEntry definition(Field field, String name) {
        if (name.isBlank()) return null;
        ReferenceSource source = References.current();
        RefKind reference = field.doc() == null ? null : Reference.kindAt(field.doc(), field.context(), 0);
        if (source != null && reference != null) {
            IdentifierEntry target = source.target(reference, name, ReferenceDocs.language());
            if (target != null) return target;
        }
        if (field.kind() == FieldKind.MODEL) {
            ResourceIndex resources = Instance.getResources();
            ResourceLocation location = resources == null ? null : resources.find("Data/Art/Models/" + name);
            try {
                return location == null ? null : new IdentifierEntry(name, -1, ResourceCache.extract(location));
            } catch (IOException e) {
                return null;
            }
        }
        Collection<IdentifierEntry> found = switch (field.kind()) {
            case TEXT_KEY, TEXT_KEYS -> Instance.listIdentifiers(name, "Text_ID");
            case TEXTURE -> Instance.listIdentifiers(name, "Icon_Name");
            default -> Instance.getIdentifiers() == null ? List.<IdentifierEntry>of()
                    : Instance.getIdentifiers().definitions(name);
        };
        // Of several languages the shown one
        String language = String.valueOf(Translations.language());
        return found.stream().min(Comparator.comparing(
                e -> !e.file().getName().toLowerCase(Locale.ROOT).contains(language))).orElse(null);
    }

    /** The text of an object somewhere in the project or game, or null. */
    public static Inheritance.Source object(String name) {
        IdentifierIndex index = Instance.getIdentifiers();
        if (index == null) return null;
        for (IdentifierEntry entry : index.definitions(name)) {
            try {
                String text = TextFile.read(entry.file()).text();
                XmlOutline.Element object = XmlOutline.of(text).object(name);
                if (object != null) return new Inheritance.Source(text, object);
            } catch (IOException e) {
                // Then another file may have it
            }
        }
        return null;
    }
}
