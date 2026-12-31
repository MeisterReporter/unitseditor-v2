package org.rawedit.unitseditor.docs;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.ReferenceSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Compares XML with the documentation: unknown tags, values of the wrong type, names that are not allowed, and tags
 * the chosen game does not know.
 * <p>
 * It is meant to be quiet: whatever the published game itself does counts as correct, and lists that a mod can extend
 * are only checked when their names are supplied with {@link #withValues(String, Collection)}.
 */
public final class TagValidator {

    /**
     * The game a mod is made for.
     */
    public enum Target {
        ORIGINAL, EAW_ADVANCED
    }

    public enum Severity {
        /** The game cannot read the value as it is written. */
        ERROR,
        WARNING, INFO
    }

    public enum Problem {
        /**
         * No tag of that name is known.
         */
        UNKNOWN_TAG,
        /**
         * The tag is known, but in other places only.
         */
        OTHER_CONTEXT,
        /** The content is not written in the way the tag needs, such as a word instead of a number. */
        WRONG_TYPE,
        UNKNOWN_VALUE,
        /** A tag is not closed, or closed without being open. */
        NOT_CLOSED, NOT_OPEN,
        /** The value names an object, text or file that exists neither in the mod nor in the game. */
        MISSING_REFERENCE,
        /**
         * Tag or value of EAW Advanced in a mod for the original game.
         */
        EAW_ADVANCED_ONLY,
        /**
         * The original game ignores the tag although its own files use it. Only reported after
         * {@link #reportIgnored(boolean)}.
         */
        IGNORED
    }

    /**
     * @param tag        name of the element
     * @param value      the wrong value or list item, or null
     * @param suggestion nearest known name, expected type key or contexts, depending on the problem; may be null
     * @param context    id of the {@link TagContext}, or null
     * @param offset     position in the text, -1 when an {@link Element} was checked
     * @param length     number of characters the problem covers
     * @param reference  what is missing, only for {@link Problem#MISSING_REFERENCE}
     */
    public record Finding(Severity severity, Problem problem, String tag, String value, String suggestion,
                          String context, int offset, int length, RefKind reference) {

        Finding(Severity severity, Problem problem, String tag, String value, String suggestion, String context,
                int offset, int length) {
            this(severity, problem, tag, value, suggestion, context, offset, length, null);
        }

        /** The same finding in a text that begins earlier. */
        public Finding movedBy(int characters) {
            return new Finding(severity, problem, tag, value, suggestion, context, offset + characters, length, reference);
        }

        /**
         * Message in the language of the interface.
         *
         * @param bundle the bundle {@code org/rawedit/unitseditor/bundle/editors/docs}
         */
        public String message(ResourceBundle bundle) {
            return switch (problem) {
                case UNKNOWN_TAG -> suggestion == null
                        ? bundle.getString("problem.unknown_tag").formatted(tag)
                        : bundle.getString("problem.unknown_tag.suggestion").formatted(tag, suggestion);
                case OTHER_CONTEXT -> bundle.getString("problem.other_context").formatted(tag, suggestion);
                case WRONG_TYPE -> bundle.getString("problem.wrong_type")
                        .formatted(tag, value, bundle.getString("type." + suggestion));
                case UNKNOWN_VALUE -> suggestion == null
                        ? bundle.getString("problem.unknown_value").formatted(tag, value)
                        : bundle.getString("problem.unknown_value.suggestion").formatted(tag, value, suggestion);
                case MISSING_REFERENCE -> {
                    String kind = bundle.getString("reference." + reference.id());
                    yield suggestion == null
                            ? bundle.getString("problem.missing_reference").formatted(tag, value, kind)
                            : bundle.getString("problem.missing_reference.suggestion")
                            .formatted(tag, value, kind, suggestion);
                }
                case NOT_CLOSED -> bundle.getString("problem.not_closed").formatted(tag);
                case NOT_OPEN -> bundle.getString("problem.not_open").formatted(tag);
                case EAW_ADVANCED_ONLY -> bundle.getString("problem.eaw_advanced_only")
                        .formatted(value == null ? tag : value);
                case IGNORED -> bundle.getString("problem.ignored").formatted(value == null ? tag : value);
            };
        }
    }

    /**
     * The game reads as much of a number as it can, so {@code 0.5f} is common.
     */
    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)(e[+-]?\\d+)?f?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern INTEGER = Pattern.compile("[+-]?\\d+(\\.0*)?|0x[0-9a-f]+", Pattern.CASE_INSENSITIVE);
    private static final Set<String> BOOLEANS = Set.of("yes", "no", "true", "false", "1", "0", "y", "n", "t", "f");
    private static final Pattern SEPARATOR = Pattern.compile("[\\s,|]+");

    private final DocsService docs;
    private final Target target;
    private final Map<String, Set<String>> projectValues = new HashMap<>();
    private boolean reportIgnored = false;
    private boolean checkSyntax = true;
    private Supplier<ReferenceSource> references = () -> null;

    public TagValidator(DocsService docs, Target target) {
        this.docs = docs;
        this.target = target;
    }

    public TagValidator(Target target) {
        this(DocsService.getInstance(), target);
    }

    /**
     * Supplies the names of a list that a mod can extend, such as {@code GameObjectCategory} from the files in
     * XML/Enum or {@code DamageType} from GameConstants.xml. Only then values of an open enum are checked. The names
     * replace those of the original game.
     */
    public TagValidator withValues(String enumId, Collection<String> names) {
        Set<String> set = new HashSet<>();
        names.forEach(name -> set.add(name.toLowerCase(Locale.ROOT)));
        projectValues.put(enumId, set);
        return this;
    }

    /**
     * Also reports tags and names the original game ignores although its own files use them.
     */
    public TagValidator reportIgnored(boolean report) {
        reportIgnored = report;
        return this;
    }

    /**
     * Whether values are compared with the syntax their tag needs.
     */
    public TagValidator checkSyntax(boolean check) {
        checkSyntax = check;
        return this;
    }

    /**
     * Also reports names that do not exist.
     *
     * @param source gives null as long as the names are not known
     */
    public TagValidator withReferences(Supplier<ReferenceSource> source) {
        references = source;
        return this;
    }

    // --------
    // Input --
    // --------

    /**
     * Checks the text of a whole file. Works on files a normal parser refuses.
     */
    public List<Finding> validate(String xml) {
        List<Finding> findings = new ArrayList<>();
        XmlScanner.scan(xml, e -> check(e.path(), e.name(), e.hasChildren() ? null : e.value(), e.start() + 1,
                e.valueStart(), findings));
        if (checkSyntax) {
            for (XmlStructure.Mistake mistake : XmlStructure.check(xml)) {
                findings.add(new Finding(Severity.ERROR, mistake.closing() ? Problem.NOT_OPEN : Problem.NOT_CLOSED,
                        mistake.tag(), null, null, null, mistake.offset(), mistake.tag().length()));
            }
        }
        ReferenceSource source = references.get();
        if (source != null) findings.addAll(ReferenceChecker.check(xml, docs, source));
        findings.sort(Comparator.comparingInt(Finding::offset));
        return findings;
    }

    /**
     * Checks the names of game data in a script.
     */
    public List<Finding> validateLua(String lua) {
        ReferenceSource source = references.get();
        if (source == null) return List.of();
        return ReferenceChecker.checkLua(lua, source, name -> isInList("GameObjectCategory", name)
                || isInList("GameObjectProperty", name));
    }

    private boolean isInList(String enumId, String name) {
        Set<String> project = projectValues.get(enumId);
        EnumDefinition definition = docs.enumDefinition(enumId);
        return project != null && project.contains(name.toLowerCase(Locale.ROOT))
                || definition != null && definition.find(name) != null;
    }

    /**
     * Checks an element and everything inside it. The context is found through its parents, so the element should
     * still belong to its document.
     */
    public List<Finding> validate(Element element) {
        List<Finding> findings = new ArrayList<>();
        List<String> path = new ArrayList<>();
        for (Node n = element.getParentNode(); n instanceof Element parent; n = parent.getParentNode()) {
            path.addFirst(parent.getTagName());
        }
        validate(element, path, findings);
        return findings;
    }

    private void validate(Element element, List<String> path, List<Finding> findings) {
        List<Element> children = new ArrayList<>();
        for (Node n = element.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element child) children.add(child);
        }
        check(path, element.getTagName(), children.isEmpty() ? element.getTextContent().strip() : null, -1, -1,
                findings);
        List<String> inner = new ArrayList<>(path);
        inner.add(element.getTagName());
        children.forEach(child -> validate(child, inner, findings));
    }

    // ---------
    // Checks --
    // ---------

    private void check(List<String> path, String name, String value, int nameOffset, int valueOffset,
                       List<Finding> findings) {
        TagContext context = docs.contextOf(path);
        if (context == null || context.isOpen(path.size()) || isFreeForm(path)) return;
        DocEntry entry = docs.find(name, context.id()).orElse(null);
        if (entry == null) {
            unknownTag(name, context, nameOffset, findings);
            return;
        }
        if (target == Target.ORIGINAL && entry.isEawAdvancedOnly()) {
            findings.add(new Finding(Severity.WARNING, Problem.EAW_ADVANCED_ONLY, name, null, null, context.id(),
                    nameOffset, name.length()));
        } else if (reportIgnored && target == Target.ORIGINAL && entry.isIgnored()) {
            findings.add(new Finding(Severity.INFO, Problem.IGNORED, name, null, null, context.id(), nameOffset,
                    name.length()));
        }
        // An empty element keeps the default in the game
        if (value != null && !value.isEmpty()) checkValue(entry, context, name, value, valueOffset, findings);
    }

    /**
     * Whether an element is inside one whose content the documentation does not describe, such as the shader
     * parameters of Interior_Material.
     */
    private boolean isFreeForm(List<String> path) {
        for (int i = 2; i < path.size(); i++) {
            List<DocEntry> found = docs.lookupAll(path.get(i));
            if (!found.isEmpty() && found.getFirst().type().equals("shader element")) return true;
        }
        return false;
    }

    private void unknownTag(String name, TagContext context, int offset, List<Finding> findings) {
        List<DocEntry> elsewhere = docs.lookupAll(name);
        if (!elsewhere.isEmpty()) {
            // The place of a tag that the game's data never use is a guess, so nothing can be said about it
            if (elsewhere.stream().anyMatch(e -> DocEntry.ENGINE_UNUSED.equals(e.engine()))) return;
            Set<String> places = new LinkedHashSet<>();
            for (DocEntry entry : elsewhere) {
                for (String id : entry.contexts()) places.add(docs.context(id).title());
            }
            findings.add(new Finding(Severity.WARNING, Problem.OTHER_CONTEXT, name, null, String.join(", ", places),
                    context.id(), offset, name.length()));
            return;
        }
        findings.add(new Finding(Severity.WARNING, Problem.UNKNOWN_TAG, name, null,
                nearest(name, docs.tagsIn(context.id()).stream().map(DocEntry::name).toList()), context.id(), offset,
                name.length()));
    }

    private void checkValue(DocEntry entry, TagContext context, String name, String value, int offset,
                            List<Finding> findings) {
        String expected = switch (entry.valueKind()) {
            case BOOL -> BOOLEANS.contains(value.toLowerCase(Locale.ROOT)) ? null : "bool";
            case INT -> INTEGER.matcher(value).matches() || NUMBER.matcher(value).matches() ? null : "int";
            case FLOAT -> NUMBER.matcher(value).matches() ? null : "float";
            case INTS, FLOATS -> countNumbers(value) >= 0 ? null : "numbers";
            case VECTOR2 -> countNumbers(value) >= 1 ? null : "vector2";
            case VECTOR3 -> countNumbers(value) >= 3 ? null : "vector3";
            case COLOR -> countNumbers(value) >= 3 ? null : "color";
            default -> null;
        };
        if (expected != null) {
            if (checkSyntax) findings.add(new Finding(Severity.ERROR, Problem.WRONG_TYPE, name, shorten(value), expected,
                    context.id(), offset, value.length()));
            return;
        }
        EnumDefinition definition = docs.enumOf(entry, context.id());
        if (definition != null) checkNames(definition, context, name, value, offset, findings);
    }

    /**
     * Number of numbers in a list, or -1 when something else is in it.
     */
    private static int countNumbers(String value) {
        int count = 0;
        for (String part : SEPARATOR.split(value)) {
            if (part.isEmpty()) continue;
            if (!NUMBER.matcher(part).matches()) return -1;
            count++;
        }
        return count;
    }

    private void checkNames(EnumDefinition definition, TagContext context, String name, String value, int offset,
                            List<Finding> findings) {
        Set<String> project = projectValues.get(definition.id());
        int position = 0;
        String[] parts = definition.isMultiple() ? SEPARATOR.split(value) : new String[]{value};
        for (String part : parts) {
            if (part.isEmpty()) continue;
            int found = value.indexOf(part, position);
            if (found >= 0) position = found + part.length();
            int partOffset = offset < 0 ? -1 : offset + Math.max(0, found);
            EnumDefinition.Value known = definition.find(part);
            if (known != null && known.isEawAdvancedOnly() && target == Target.ORIGINAL) {
                findings.add(new Finding(Severity.WARNING, Problem.EAW_ADVANCED_ONLY, name, known.name(), null,
                        context.id(), partOffset, part.length()));
            } else if (known != null && known.ignored()) {
                if (reportIgnored) {
                    findings.add(new Finding(Severity.INFO, Problem.IGNORED, name, known.name(), null, context.id(),
                            partOffset, part.length()));
                }
            } else if (project != null ? !project.contains(part.toLowerCase(Locale.ROOT))
                    : definition.closed() && known == null) {
                List<String> names = project != null ? List.copyOf(project)
                        : definition.values().stream().map(EnumDefinition.Value::name).toList();
                String nearest = nearest(part, names);
                EnumDefinition.Value spelling = nearest == null ? null : definition.find(nearest);
                findings.add(new Finding(Severity.WARNING, Problem.UNKNOWN_VALUE, name, shorten(part),
                        spelling == null ? nearest : spelling.name(), context.id(), partOffset, part.length()));
            }
        }
    }

    /**
     * The most similar name, or null when none is similar enough.
     */
    static String nearest(String name, Collection<String> candidates) {
        String key = DocsSearch.key(name);
        int limit = Math.min(4, 1 + key.length() / 5);
        String best = null;
        for (String candidate : candidates) {
            int distance = DocsSearch.distance(DocsSearch.key(candidate), key, limit);
            if (distance <= limit) {
                best = candidate;
                limit = distance - 1;
                if (limit < 0) break;
            }
        }
        if (best != null) return best;
        // HARD_POINT_WEAPON_LASER_CANNON is far from HARD_POINT_WEAPON_LASER, but meant like that
        for (String candidate : candidates) {
            String other = DocsSearch.key(candidate);
            boolean extended = key.startsWith(other) || other.startsWith(key);
            if (extended && Math.min(key.length(), other.length()) >= Math.max(key.length(), other.length()) * 0.7
                    && (best == null || candidate.length() > best.length())) {
                best = candidate;
            }
        }
        return best;
    }

    static String shorten(String value) {
        return value.length() <= 60 ? value : value.substring(0, 57) + "...";
    }
}
