package org.rawedit.unitseditor.docs;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One entry of the built-in documentation. Entries are filled by {@link DocsLoader} and never change afterwards.
 * <p>
 * A name can have several entries, because the same tag means different things in different contexts and the same
 * method exists in several classes. Use {@link DocsService} to find the right one.
 */
public final class DocEntry {

    /**
     * Value of {@link #engine()} for everything that only EAW Advanced knows. It does nothing in the original game.
     */
    public static final String ENGINE_EAW_ADVANCED = "EAWA";
    /**
     * Value of {@link #engine()} for tags the game knows although its own data never use them.
     */
    public static final String ENGINE_UNUSED = "unused";

    DocKind kind = DocKind.TAG;
    String name = "";
    String owner = "";
    String group = "";
    Map<String, Usage> contexts = Map.of();
    String mainContext;
    String type = "";
    ValueKind valueKind = ValueKind.TEXT;
    String unit;
    String defaultValue;
    String min;
    String max;
    Map<String, String> enums = Map.of();
    Map<String, String> references = Map.of();
    String engine = "";
    String original = "";
    Certainty certainty = Certainty.UNKNOWN;
    boolean ignored;
    boolean effectInEawAdvanced;
    boolean noEffect;
    String text = "";
    String note;
    String example;
    List<String> related = List.of();
    List<Parameter> parameters = List.of();
    String returns = "";
    boolean returnsBlock;
    boolean blocking;
    boolean debugOnly;
    boolean handler;
    String modes;
    String file;
    String eawAdvanced;

    DocEntry() {
    }

    /**
     * How the published game uses a tag in one context.
     *
     * @param eaw       number of uses in Empire at War
     * @param foc       number of uses in Forces of Corruption
     * @param files     files with the most uses
     * @param container whether the element holds other elements
     * @param min       smallest number, or null
     * @param max       largest number, or null
     * @param example   most common value, or null
     */
    public record Usage(int eaw, int foc, List<String> files, boolean container, String min, String max,
                        String example) {
        static final Usage NONE = new Usage(0, 0, List.of(), false, null, null, null);

        public int total() {
            return eaw + foc;
        }
    }

    /**
     * Parameter of a Lua function.
     */
    public record Parameter(String name, String type, boolean optional, String text) {
        @Override
        public String toString() {
            return name + (optional ? "?" : "") + ": " + type;
        }
    }

    public DocKind kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    /**
     * Class of a Lua method or id of the enum of a value. Empty for everything else.
     */
    public String owner() {
        return owner;
    }

    /**
     * Name with its class, for example {@code GameObject.Get_Hull}.
     */
    public String qualifiedName() {
        return kind == DocKind.METHOD && !owner.isEmpty() && !owner.equals("any") ? owner + "." + name : name;
    }

    public String group() {
        return group;
    }

    /**
     * Contexts in which a tag occurs, the most frequent first. See {@link TagContext}.
     */
    public Set<String> contexts() {
        return contexts.keySet();
    }

    public Usage usage(String context) {
        return contexts.getOrDefault(context, Usage.NONE);
    }

    public int useCount() {
        int count = 0;
        for (Usage usage : contexts.values()) count += usage.total();
        return count;
    }

    /**
     * The context the text talks about when the tag occurs in several, or null.
     */
    public String mainContext() {
        return mainContext;
    }

    /**
     * Readable type of the value.
     */
    public String type() {
        return type;
    }

    public ValueKind valueKind() {
        return valueKind;
    }

    public String unit() {
        return unit;
    }

    public String defaultValue() {
        return defaultValue;
    }

    /**
     * Smallest allowed value, or null when no limit is known. The range used by the game is in {@link #usage}.
     */
    public String min() {
        return min;
    }

    public String max() {
        return max;
    }

    /**
     * Id of the enum with the allowed values in a context, or null.
     */
    public String enumId(String context) {
        String id = context == null ? null : enums.get(context);
        return id != null || enums.size() != 1 || context != null && contexts.containsKey(context)
                ? id : enums.values().iterator().next();
    }

    /**
     * What the value names in a context, such as {@code object} or {@code faction:even music:odd} for a list of pairs,
     * or null. See {@link org.rawedit.unitseditor.references.Reference}.
     */
    public String references(String context) {
        return context == null ? null : references.get(context);
    }

    /**
     * {@code "EaW, FoC"}, {@code "FoC"}, {@link #ENGINE_UNUSED} or {@link #ENGINE_EAW_ADVANCED}.
     */
    public String engine() {
        return engine;
    }

    /**
     * Whether only EAW Advanced knows the entry. In the original game it does nothing.
     */
    public boolean isEawAdvancedOnly() {
        return ENGINE_EAW_ADVANCED.equals(engine);
    }

    /**
     * Whether the original game reads the tag: {@code table} and {@code name} mean yes, {@code no} means that the name
     * was not found. Only {@link #isIgnored()} says for sure that it has no effect.
     */
    public String original() {
        return original;
    }

    /**
     * Whether the tag occurs in the data although the original game ignores it.
     */
    public boolean isIgnored() {
        return ignored;
    }

    /**
     * Whether a tag that the original ignores works in EAW Advanced.
     */
    public boolean hasEffectInEawAdvanced() {
        return effectInEawAdvanced;
    }

    /**
     * Whether the original game reads the tag without ever using it.
     */
    public boolean hasNoEffect() {
        return noEffect;
    }

    public Certainty certainty() {
        return certainty;
    }

    public String text() {
        return text;
    }

    public String note() {
        return note;
    }

    /**
     * Example code of a Lua entry, or null.
     */
    public String example() {
        return example;
    }

    public List<String> related() {
        return related;
    }

    public List<Parameter> parameters() {
        return parameters;
    }

    /**
     * Type a Lua entry returns, {@code nil} for none.
     */
    public String returns() {
        return returns;
    }

    /**
     * Whether the function returns a command one can wait for with BlockOnCommand.
     */
    public boolean returnsBlock() {
        return returnsBlock;
    }

    /**
     * Whether the function itself waits.
     */
    public boolean isBlocking() {
        return blocking;
    }

    public boolean isDebugOnly() {
        return debugOnly;
    }

    /**
     * Whether the game or the library calls the function, not a script.
     */
    public boolean isHandler() {
        return handler;
    }

    /**
     * Where the entry works, for example {@code tactical}. Null when no restriction is known.
     */
    public String modes() {
        return modes;
    }

    public String file() {
        return file;
    }

    /**
     * State of a Lua function in EAW Advanced, or null.
     */
    public String eawAdvanced() {
        return eawAdvanced;
    }

    /**
     * Signature of a Lua entry, the plain name for everything else.
     */
    public String signature() {
        if (!kind.isLua() || kind == DocKind.VARIABLE) return qualifiedName();
        StringBuilder sb = new StringBuilder(qualifiedName()).append('(');
        for (int i = 0; i < parameters.size(); i++) {
            Parameter p = parameters.get(i);
            sb.append(i > 0 ? ", " : "").append(p.name()).append(p.optional() ? "?" : "");
        }
        return sb.append(')').toString();
    }

    @Override
    public String toString() {
        return kind + " " + qualifiedName() + (kind == DocKind.TAG ? " " + contexts.keySet() : "");
    }
}
