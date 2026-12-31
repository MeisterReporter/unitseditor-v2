package org.rawedit.unitseditor.references;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Finds names of game data in Lua: the strings that certain functions take, e.g. {@code Find_Player("Empire")}.
 */
public final class LuaReferences {

    /**
     * What an argument of a function names.
     *
     * @param mixed whether categories and properties are allowed as well, such as {@code "Fighter | Bomber"}
     */
    private record Argument(int index, RefKind kind, boolean mixed) {
        Argument(int index, RefKind kind) {
            this(index, kind, false);
        }
    }

    /**
     * A string in a call.
     *
     * @param function the called function without what stands in front of it
     */
    public record Use(Reference reference, String function, boolean mixed) {
    }

    private static final Map<String, Argument> FUNCTIONS = Map.ofEntries(
            Map.entry("Find_Object_Type", new Argument(0, RefKind.OBJECT)),
            Map.entry("Find_First_Object", new Argument(0, RefKind.OBJECT)),
            Map.entry("Find_Hint", new Argument(0, RefKind.OBJECT)),
            Map.entry("Find_Marker", new Argument(0, RefKind.OBJECT)),
            Map.entry("FindPlanet", new Argument(0, RefKind.OBJECT)),
            Map.entry("Find_All_Objects_Of_Type", new Argument(0, RefKind.OBJECT, true)),
            Map.entry("Find_Nearest", new Argument(1, RefKind.OBJECT, true)),
            Map.entry("Create_Generic_Object", new Argument(0, RefKind.OBJECT)),
            Map.entry("Create_Cinematic_Transport", new Argument(0, RefKind.OBJECT)),
            Map.entry("SpawnList", new Argument(0, RefKind.OBJECT)),
            Map.entry("Attach_Particle_Effect", new Argument(0, RefKind.OBJECT)),
            Map.entry("Find_Player", new Argument(0, RefKind.FACTION)),
            Map.entry("Take_Damage", new Argument(1, RefKind.HARDPOINT)),
            Map.entry("Play_SFX_Event", new Argument(0, RefKind.SFX)),
            Map.entry("Play_Music", new Argument(0, RefKind.MUSIC)),
            Map.entry("Play_Bink_Movie", new Argument(0, RefKind.MOVIE)),
            Map.entry("Set_Targeting_Priorities", new Argument(0, RefKind.TARGETING_PRIORITIES)),
            Map.entry("Add_Dialog_Text", new Argument(0, RefKind.TEXT)),
            Map.entry("Game_Message", new Argument(0, RefKind.TEXT)),
            Map.entry("require", new Argument(0, RefKind.SCRIPT)));

    private static final class Call {
        final String function;
        final char closing;
        int argument = 0;

        Call(String function, char closing) {
            this.function = function;
            this.closing = closing;
        }
    }

    private LuaReferences() {
    }

    /** All names in a script. */
    public static List<Use> in(String lua) {
        return scan(lua, false);
    }

    /** The use around a position, also of a string that is not finished yet, or null. */
    public static Use at(String lua, int position) {
        for (Use use : scan(lua, true)) {
            int start = use.reference.offset();
            if (position >= start && position <= start + use.reference.name().length()) return use;
        }
        return null;
    }

    private static List<Use> scan(String lua, boolean unfinished) {
        List<Use> result = new ArrayList<>();
        Deque<Call> calls = new ArrayDeque<>();
        String word = "";
        int i = 0, length = lua.length();
        while (i < length) {
            char c = lua.charAt(i);
            if (lua.startsWith("--", i)) {
                boolean block = lua.startsWith("--[[", i);
                int end = lua.indexOf(block ? "]]" : "\n", i + 2);
                i = end < 0 ? length : end + (block ? 2 : 1);
            } else if (lua.startsWith("[[", i)) {
                int end = lua.indexOf("]]", i + 2);
                i = end < 0 ? length : end + 2;
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < length && lua.charAt(end) != c && lua.charAt(end) != '\n') {
                    end += lua.charAt(end) == '\\' ? 2 : 1;
                }
                end = Math.min(end, length);
                boolean closed = end < length && lua.charAt(end) == c;
                // Lua allows a single string without brackets: require "PGBase"
                Call call = !word.isEmpty() ? new Call(word, ' ') : calls.peek();
                Argument argument = call == null ? null : argumentOf(calls, call);
                if (argument != null && (closed && isWhole(lua, i, end + 1) || unfinished)) {
                    result.add(new Use(new Reference(argument.kind, lua.substring(i + 1, end), i + 1),
                            functionOf(calls, call), argument.mixed));
                }
                word = "";
                i = closed ? end + 1 : end;
            } else if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < length && (Character.isLetterOrDigit(lua.charAt(i)) || lua.charAt(i) == '_')) i++;
                word = lua.substring(start, i);
            } else {
                if (c == '(') calls.push(new Call(word, ')'));
                else if (c == '{') calls.push(new Call("{", '}'));
                else if ((c == ')' || c == '}') && !calls.isEmpty() && calls.peek().closing == c) calls.pop();
                else if (c == ',' && !calls.isEmpty()) calls.peek().argument++;
                if (!Character.isWhitespace(c)) word = "";
                i++;
            }
        }
        return result;
    }

    /** The call a string belongs to, seen through the braces of a list. */
    private static Call outer(Deque<Call> calls, Call call) {
        if (!call.function.equals("{")) return call;
        for (Call c : calls) if (!c.function.equals("{")) return c;
        return null;
    }

    private static Argument argumentOf(Deque<Call> calls, Call call) {
        Call outer = outer(calls, call);
        Argument argument = outer == null ? null : FUNCTIONS.get(outer.function);
        return argument != null && argument.index == outer.argument ? argument : null;
    }

    private static String functionOf(Deque<Call> calls, Call call) {
        return outer(calls, call).function;
    }

    /** Whether a string is the whole argument and not a part of a longer name. */
    private static boolean isWhole(String lua, int start, int end) {
        while (end < lua.length() && Character.isWhitespace(lua.charAt(end))) end++;
        while (start > 0 && Character.isWhitespace(lua.charAt(start - 1))) start--;
        return !lua.startsWith("..", end) && !(start > 1 && lua.startsWith("..", start - 2));
    }
}
