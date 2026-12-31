package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The built-in documentation of XML tags, their values, the Lua API and the data files.
 * <p>
 * It needs neither JavaFX nor an open project, so the editors, the copilot and external tools share it. All methods
 * are safe to call from any thread. The first call of {@link #getInstance()} reads the resources, which takes a
 * fraction of a second; call it from a background thread.
 */
public final class DocsService {

    private static final class Holder {
        static final DocsService INSTANCE = new DocsService(DocsLoader.load());
    }

    /**
     * Subclasses for the method lookup: the planet of a {@code FindPlanet} call is a game object too.
     */
    private static final Map<String, String> SUPER_CLASS = Map.of("PlanetObject", "GameObject");

    private final TagContext.Resolver contexts;
    private final List<TagContext> contextList;
    private final Map<String, EnumDefinition> enums = new LinkedHashMap<>();
    private final Map<String, List<DocEntry>> tags = new HashMap<>();
    private final Map<String, List<DocEntry>> tagsByContext = new HashMap<>();
    private final Map<String, DocEntry> luaGlobals = new HashMap<>();
    private final Map<String, Map<String, DocEntry>> luaMethods = new HashMap<>();
    private final List<DocEntry> entries = new ArrayList<>();
    /** Enum values, files and components by name. */
    private final Map<String, DocEntry> others = new HashMap<>();
    private final DocsSearch search;

    private DocsService(DocsLoader.Data data) {
        contextList = data.contexts();
        contexts = new TagContext.Resolver(contextList);
        for (DocEntry tag : data.tags()) {
            tags.computeIfAbsent(lower(tag.name()), k -> new ArrayList<>(1)).add(tag);
            for (String context : tag.contexts()) {
                tagsByContext.computeIfAbsent(context, k -> new ArrayList<>()).add(tag);
            }
        }
        tagsByContext.forEach((context, list) -> list.sort(
                Comparator.comparingInt((DocEntry e) -> -e.usage(context).total()).thenComparing(DocEntry::name)));
        for (DocEntry entry : data.lua()) {
            if (entry.kind() == DocKind.METHOD) {
                luaMethods.computeIfAbsent(entry.owner(), k -> new LinkedHashMap<>()).put(entry.name(), entry);
            } else {
                luaGlobals.putIfAbsent(entry.name(), entry);
            }
        }
        entries.addAll(data.tags());
        entries.addAll(data.lua());
        entries.addAll(data.files());
        for (EnumDefinition definition : data.enums()) {
            enums.put(definition.id(), definition);
            definition.values().forEach(value -> entries.add(valueEntry(definition, value)));
        }
        for (DocEntry entry : entries) {
            if (entry.kind() != DocKind.TAG && !entry.kind().isLua()) others.putIfAbsent(lower(entry.name()), entry);
        }
        search = new DocsSearch(entries);
    }

    public static DocsService getInstance() {
        return Holder.INSTANCE;
    }

    // -------
    // Tags --
    // -------

    /**
     * Finds the context of an element.
     *
     * @param path names of the enclosing elements, the root first
     *
     * @return the context, or null for root elements and the definitions of game objects
     */
    public TagContext contextOf(List<String> path) {
        return contexts.of(path);
    }

    /**
     * Finds a context by its id, for example {@code HardPoint}, ignoring case.
     */
    public TagContext context(String id) {
        if (id == null) return null;
        TagContext context = contexts.byId(id);
        if (context != null) return context;
        return contextList.stream().filter(c -> c.id().equalsIgnoreCase(id) || c.title().equalsIgnoreCase(id))
                .findFirst().orElse(null);
    }

    public List<TagContext> contexts() {
        return List.copyOf(contextList);
    }

    /**
     * Finds the entry of a tag that is documented for exactly this context or its parent.
     */
    public Optional<DocEntry> find(String name, String context) {
        List<DocEntry> found = tags.getOrDefault(lower(name), List.of());
        for (TagContext c = context(context); c != null; c = contexts.byId(c.parent())) {
            for (DocEntry entry : found) {
                if (entry.contexts().contains(c.id())) return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    /**
     * Finds the entry of a tag. When it is not documented for the context, or the context is null, the entry with the
     * most uses is returned.
     *
     * @param name    name of the tag, in any case
     * @param context id of a {@link TagContext}, or null
     */
    public Optional<DocEntry> lookup(String name, String context) {
        Optional<DocEntry> exact = find(name, context);
        return exact.isPresent() ? exact
                : tags.getOrDefault(lower(name), List.of()).stream().max(Comparator.comparingInt(DocEntry::useCount));
    }

    /**
     * All entries of a tag name, one for each meaning.
     */
    public List<DocEntry> lookupAll(String name) {
        return List.copyOf(tags.getOrDefault(lower(name), List.of()));
    }

    /**
     * The tags that belong in a context, the most used first. Tags that work because of the parent context follow.
     */
    public List<DocEntry> tagsIn(String context) {
        List<DocEntry> result = new ArrayList<>();
        for (TagContext c = context(context); c != null; c = contexts.byId(c.parent())) {
            for (DocEntry entry : tagsByContext.getOrDefault(c.id(), List.of())) {
                if (!result.contains(entry)) result.add(entry);
            }
        }
        return result;
    }

    // ---------
    // Values --
    // ---------

    public Collection<EnumDefinition> enums() {
        return List.copyOf(enums.values());
    }

    /**
     * Finds an enum by its id, or null.
     */
    public EnumDefinition enumDefinition(String id) {
        if (id == null) return null;
        EnumDefinition definition = enums.get(id);
        if (definition != null) return definition;
        return enums.values().stream().filter(e -> e.id().equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    /**
     * The allowed values of a tag, or null when they are not limited to a list.
     */
    public EnumDefinition enumOf(DocEntry tag, String context) {
        for (TagContext c = context(context); c != null; c = contexts.byId(c.parent())) {
            String id = tag.enumId(c.id());
            if (id != null) return enums.get(id);
        }
        return enums.get(tag.enumId(null));
    }

    /**
     * The allowed values of a tag or of an enum id. Yes and No for switches, empty when nothing is known.
     */
    public List<String> enumValues(String tagOrEnum, String context) {
        EnumDefinition definition = enumDefinition(tagOrEnum);
        if (definition == null) {
            DocEntry tag = lookup(tagOrEnum, context).orElse(null);
            if (tag == null) return List.of();
            if (tag.valueKind() == ValueKind.BOOL) return List.of("Yes", "No");
            definition = enumOf(tag, context);
            if (definition == null) return List.of();
        }
        return definition.values().stream().filter(v -> !v.ignored()).map(EnumDefinition.Value::name).toList();
    }

    public List<String> enumValues(String tagOrEnum) {
        return enumValues(tagOrEnum, null);
    }

    // ------
    // Lua --
    // ------

    /**
     * Finds a global function, object or variable of Lua, or an event of an AI plan.
     */
    public Optional<DocEntry> lookupLua(String name) {
        DocEntry entry = luaGlobals.get(name);
        if (entry == null) {
            // Events are written with the name of the task force: MainForce_Unit_Damaged
            entry = luaGlobals.values().stream()
                    .filter(e -> e.kind() == DocKind.EVENT && name.endsWith("_" + e.name()))
                    .max(Comparator.comparingInt(e -> e.name().length())).orElse(null);
        }
        return Optional.ofNullable(entry);
    }

    /**
     * Finds a method of a Lua class, for example {@code GameObject} and {@code Get_Hull}.
     */
    public Optional<DocEntry> lookupMethod(String className, String name) {
        for (String c = className; c != null; c = SUPER_CLASS.get(c)) {
            DocEntry entry = luaMethods.getOrDefault(c, Map.of()).get(name);
            if (entry != null) return Optional.of(entry);
        }
        if ("GameObject".equals(className)) {
            // Lua code cannot tell a planet from another object
            DocEntry entry = luaMethods.getOrDefault("PlanetObject", Map.of()).get(name);
            if (entry != null) return Optional.of(entry);
        }
        return Optional.ofNullable(luaMethods.getOrDefault("any", Map.of()).get(name));
    }

    /**
     * The methods of a Lua class. Empty for an unknown class.
     */
    public List<DocEntry> methodsOf(String className) {
        Map<String, DocEntry> result = new LinkedHashMap<>();
        for (String c = className; c != null; c = SUPER_CLASS.get(c)) {
            luaMethods.getOrDefault(c, Map.of()).forEach(result::putIfAbsent);
        }
        if (result.isEmpty()) return List.of();
        if ("GameObject".equals(className)) {
            luaMethods.getOrDefault("PlanetObject", Map.of()).forEach(result::putIfAbsent);
        }
        luaMethods.getOrDefault("any", Map.of()).forEach(result::putIfAbsent);
        return List.copyOf(result.values());
    }

    /**
     * Methods with this name in all classes.
     */
    public List<DocEntry> methodsNamed(String name) {
        return luaMethods.values().stream().map(m -> m.get(name)).filter(e -> e != null).toList();
    }

    /**
     * Whether a name is a class with methods. Static objects such as {@code FogOfWar} are classes as well.
     */
    public boolean isLuaClass(String name) {
        return luaMethods.containsKey(name);
    }

    public Collection<DocEntry> luaGlobals() {
        return List.copyOf(luaGlobals.values());
    }

    // ---------
    // Search --
    // ---------

    /**
     * All entries, including one for every enum value.
     */
    public List<DocEntry> entries() {
        return List.copyOf(entries);
    }

    /**
     * Finds entries by name or by words of their description. Exact names come first, then names that start with the
     * query, similar names, and descriptions. Case, underscores and small typing errors do not matter.
     */
    public List<DocEntry> search(String query, int limit) {
        return search.search(query, limit);
    }

    /**
     * Finds one entry of any kind by its name.
     *
     * @param name    a tag, value, function or file. A method may be written with its class ({@code GameObject.Move_To})
     *                and a tag with its context ({@code HardPoint/Type}).
     * @param context context of a tag, class of a method, or null
     */
    public Optional<DocEntry> get(String name, String context) {
        if (name == null || name.isBlank()) return Optional.empty();
        name = name.strip().replaceAll("^</?|/?>$|\\(.*\\)$", "");
        if (context == null || context.isBlank()) {
            int split = Math.max(name.lastIndexOf('/'), Math.max(name.lastIndexOf('.'), name.lastIndexOf(':')));
            if (split > 0 && split < name.length() - 1) {
                String owner = name.substring(0, split), member = name.substring(split + 1);
                if (isLuaClass(owner) || context(owner) != null) {
                    Optional<DocEntry> found = get(member, owner);
                    if (found.isPresent()) return found;
                }
            }
        } else {
            Optional<DocEntry> method = lookupMethod(context, name);
            if (method.isPresent() && isLuaClass(context)) {
                // GameObject is the name of a class and of a context, the tag is meant when both know the name
                Optional<DocEntry> tag = find(name, context);
                return tag.isPresent() ? tag : method;
            }
        }
        String wanted = name;
        Optional<DocEntry> found = lookup(wanted, context);
        if (found.isEmpty()) found = Optional.ofNullable(luaGlobals.get(wanted));
        if (found.isEmpty()) found = methodsNamed(wanted).stream().findFirst();
        if (found.isEmpty()) {
            found = entries.stream().filter(e -> e.name().equalsIgnoreCase(wanted)).findFirst();
        }
        if (found.isEmpty()) {
            String key = DocsSearch.key(wanted);
            found = entries.stream().filter(e -> DocsSearch.key(e.name()).equals(key)).findFirst();
        }
        return found.isPresent() ? found : lookupLua(wanted);
    }

    /**
     * Finds an entry by its exact name, without guessing: a tag, function, method with its class, file or enum value.
     */
    public Optional<DocEntry> exact(String name, String context) {
        Optional<DocEntry> found = lookup(name, context);
        if (found.isEmpty()) found = Optional.ofNullable(luaGlobals.get(name));
        int split = Math.max(name.lastIndexOf('/'), Math.max(name.lastIndexOf('.'), name.lastIndexOf(':')));
        if (found.isEmpty() && split > 0) {
            String owner = name.substring(0, split), member = name.substring(split + 1);
            found = name.charAt(split) == '/' ? find(member, owner) : lookupMethod(owner, member);
        }
        if (found.isEmpty()) found = methodsNamed(name).stream().findFirst();
        return found.isPresent() ? found : Optional.ofNullable(others.get(lower(name)));
    }

    // ---------
    // Output --
    // ---------

    /**
     * A short plain text for language models with a small context, at most about 120 tokens.
     */
    public String toCompactText(DocEntry entry) {
        return DocsRenderer.compact(this, entry, null);
    }

    public String toCompactText(DocEntry entry, String context) {
        return DocsRenderer.compact(this, entry, context);
    }

    /**
     * The whole entry as Markdown with links to other entries, see {@link DocLinks}.
     */
    public String toLinkedMarkdown(DocEntry entry, String context) {
        return DocLinks.addTo(toMarkdown(entry, context), this, entry, context);
    }

    /**
     * The whole entry as Markdown, without a heading.
     */
    public String toMarkdown(DocEntry entry, String context) {
        return DocsRenderer.markdown(this, entry, context);
    }

    private static DocEntry valueEntry(EnumDefinition definition, EnumDefinition.Value value) {
        DocEntry entry = new DocEntry();
        entry.kind = DocKind.ENUM_VALUE;
        entry.name = value.name();
        entry.owner = definition.id();
        entry.group = definition.title();
        entry.text = value.text();
        entry.modes = value.modes();
        entry.certainty = value.certainty();
        entry.engine = value.engine() == null ? "" : value.engine();
        entry.ignored = value.ignored();
        if (value.parameter() != null) {
            entry.note = "In Lua, Activate_Ability takes " + value.parameter() + " as its second argument.";
        }
        return entry;
    }

    private static String lower(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
