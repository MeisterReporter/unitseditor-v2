package org.rawedit.unitseditor.docs;

import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Problem;
import org.rawedit.unitseditor.docs.TagValidator.Severity;
import org.rawedit.unitseditor.references.LuaReferences;
import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.Reference;
import org.rawedit.unitseditor.references.ReferenceSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Finds names in XML that neither the mod nor the game defines.
 */
final class ReferenceChecker {

    /** Written by ReferenceGameDataTest. */
    private static final String KNOWN_FILE = "/org/rawedit/unitseditor/docs/missing-in-game.txt";
    /** Searching a similar name takes a moment, so only the first missing ones get a suggestion. */
    private static final int MAX_SUGGESTIONS = 25;

    /** Names the game's own files use although they do not exist. They are copied into mods with the files. */
    private static final Set<String> KNOWN = known();

    private ReferenceChecker() {
    }

    static List<Finding> check(String xml, DocsService docs, ReferenceSource source) {
        // A new object exists for the user before its file is saved
        Set<String> own = new HashSet<>();
        List<Found> found = new ArrayList<>();
        Map<RefKind, Boolean> checked = new EnumMap<>(RefKind.class);
        XmlScanner.scan(xml, element -> {
            element.attributes().forEach((attribute, name) -> {
                if (attribute.equalsIgnoreCase("Name")) own.add(name.trim().toLowerCase(Locale.ROOT));
            });
            if (element.hasChildren() || element.value().isEmpty() || element.path().size() < 2) return;
            TagContext context = docs.contextOf(element.path());
            if (context == null || context.isOpen(element.path().size())) return;
            DocEntry tag = docs.find(element.name(), context.id()).orElse(null);
            if (tag == null || !Reference.isReference(tag, context.id()) || tag.isIgnored()) return;
            List<Reference> references = Reference.in(tag, context.id(), XmlScanner.items(xml, element.valueStart()));
            // File names may contain spaces
            if (references.size() > 1 && source.exists(references.getFirst().kind(), element.value())) return;
            for (Reference reference : references) {
                if (!checked.computeIfAbsent(reference.kind(), source::canCheck)) continue;
                if (!source.exists(reference.kind(), reference.name())
                        && !KNOWN.contains(reference.name().toLowerCase(Locale.ROOT))) {
                    found.add(new Found(element.name(), context.id(), reference));
                }
            }
        });

        return findings(found, own, source);
    }

    /**
     * @param isCategory whether a name is a category or property, which some functions take as well
     */
    static List<Finding> checkLua(String lua, ReferenceSource source, Predicate<String> isCategory) {
        List<Found> found = new ArrayList<>();
        for (LuaReferences.Use use : LuaReferences.in(lua)) {
            Reference reference = use.reference();
            String name = reference.name();
            // "local" is the player at this computer
            if (name.isBlank() || !Reference.isName(name) || name.equalsIgnoreCase("local")) continue;
            if (use.mixed() && (name.contains("|") || isCategory.test(name))) continue;
            if (source.canCheck(reference.kind()) && !source.exists(reference.kind(), name)
                    && !KNOWN.contains(name.toLowerCase(Locale.ROOT))) {
                found.add(new Found(use.function(), null, reference));
            }
        }
        return findings(found, Set.of(), source);
    }

    private static List<Finding> findings(List<Found> found, Set<String> own, ReferenceSource source) {
        List<Finding> findings = new ArrayList<>();
        Map<RefKind, List<String>> names = new EnumMap<>(RefKind.class);
        for (Found missing : found) {
            Reference reference = missing.reference;
            if (own.contains(reference.name().toLowerCase(Locale.ROOT))) continue;
            String suggestion = findings.size() >= MAX_SUGGESTIONS ? null : TagValidator.nearest(reference.name(),
                    names.computeIfAbsent(reference.kind(), kind -> source.options(kind, null).stream()
                            .map(ReferenceSource.Option::name).toList()));
            findings.add(new Finding(Severity.WARNING, Problem.MISSING_REFERENCE, missing.tag,
                    TagValidator.shorten(reference.name()), suggestion, missing.context, reference.offset(),
                    reference.name().length(), reference.kind()));
        }
        return findings;
    }

    private static Set<String> known() {
        try (InputStream in = ReferenceChecker.class.getResourceAsStream(KNOWN_FILE)) {
            return in == null ? Set.of() : Set.copyOf(List.of(new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .split("\\s+")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Found(String tag, String context, Reference reference) {
    }
}
