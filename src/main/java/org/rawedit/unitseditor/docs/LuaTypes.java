package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds out which class of the game an expression in a Lua script has, so that its methods can be offered.
 * <p>
 * Works on the plain text and therefore also while a line is half written, when a parser would refuse the script. It
 * follows assignments, return values of the game's functions and methods, loops over lists and functions of the same
 * file. Lua has no declared types, so the result is a well-founded guess.
 */
public final class LuaTypes {

    enum Kind {
        NAME, STRING, NUMBER, SYMBOL
    }

    record Token(Kind kind, String text, int start, int end) {
        boolean is(String symbol) {
            return kind != Kind.STRING && text.equals(symbol);
        }
    }

    private static final Set<String> KEYWORDS = Set.of("and", "break", "do", "else", "elseif", "end", "false", "for",
            "function", "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while");
    private static final int MAX_DEPTH = 24;
    /**
     * Parameters by the names the game's own scripts give them, because nothing in a script says what is passed.
     */
    private static final Map<String, String> PARAMETER_NAMES = Map.of("self_obj", "GameObject", "trigger_obj",
            "GameObject", "unit", "GameObject", "object", "GameObject", "player", "PlayerObject", "tf", "TaskForce",
            "taskforce", "TaskForce");

    private final DocsService docs;
    private final List<Token> tokens;

    public LuaTypes(DocsService docs, String text) {
        this.docs = docs;
        this.tokens = tokenize(text);
    }

    public static boolean isKeyword(String name) {
        return KEYWORDS.contains(name);
    }

    // --------------
    // Tokens      --
    // --------------

    static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        int i = 0, n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            int start = i;
            if (Character.isWhitespace(c)) {
                i++;
            } else if (text.startsWith("--", i)) {
                i = skipComment(text, i);
            } else if (c == '"' || c == '\'') {
                for (i++; i < n && text.charAt(i) != c && text.charAt(i) != '\n'; i++) {
                    if (text.charAt(i) == '\\') i++;
                }
                i = Math.min(n, i + 1);
                tokens.add(new Token(Kind.STRING, text.substring(start, i), start, i));
            } else if (text.startsWith("[[", i)) {
                int end = text.indexOf("]]", i);
                i = end < 0 ? n : end + 2;
                tokens.add(new Token(Kind.STRING, text.substring(start, i), start, i));
            } else if (isNameStart(c)) {
                while (i < n && isNamePart(text.charAt(i))) i++;
                tokens.add(new Token(Kind.NAME, text.substring(start, i), start, i));
            } else if (Character.isDigit(c)) {
                while (i < n && (isNamePart(text.charAt(i)) || text.charAt(i) == '.')) i++;
                tokens.add(new Token(Kind.NUMBER, text.substring(start, i), start, i));
            } else {
                // Two character operators matter only where the first character would mean something else alone
                boolean two = i + 1 < n && (text.charAt(i + 1) == '=' && "=~<>".indexOf(c) >= 0
                        || c == '.' && text.charAt(i + 1) == '.');
                i += two ? 2 : 1;
                tokens.add(new Token(Kind.SYMBOL, text.substring(start, i), start, i));
            }
        }
        return tokens;
    }

    private static int skipComment(String text, int i) {
        int end;
        if (text.startsWith("--[[", i)) {
            end = text.indexOf("]]", i + 4);
            return end < 0 ? text.length() : end + 2;
        }
        end = text.indexOf('\n', i);
        return end < 0 ? text.length() : end;
    }

    static boolean isNameStart(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_';
    }

    static boolean isNamePart(char c) {
        return isNameStart(c) || c >= '0' && c <= '9';
    }

    // --------------
    // Types       --
    // --------------

    /**
     * Class of the expression in front of the dot or colon at a position, for example of {@code Find_Player("Empire")}
     * in {@code Find_Player("Empire").Get_Credits()}.
     *
     * @param dot position of the dot or colon in the text
     *
     * @return name of the class, several separated by {@code |}, or null when it is not known
     */
    public String typeBefore(int dot) {
        int last = -1;
        for (int i = 0; i < tokens.size() && tokens.get(i).end() <= dot; i++) last = i;
        if (last < 0) return null;
        int start = expressionStart(last);
        if (start < 0) return null;
        return evaluate(start, last + 1, last + 1, 0).type;
    }

    /**
     * The names the file declares itself: functions, variables and parameters. The value is the class or null.
     */
    public Map<String, String> declaredNames(int position) {
        Map<String, String> names = new LinkedHashMap<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.kind() != Kind.NAME || KEYWORDS.contains(t.text()) || t.start() <= position && position <= t.end()
                    || member(i)) continue;
            boolean declared = i > 0 && (tokens.get(i - 1).is("function") || tokens.get(i - 1).is("local")
                    || tokens.get(i - 1).is("for")) || symbol(i + 1, "=") || isParameter(i)
                    || i > 1 && symbol(i - 1, ",") && isLoopVariable(i);
            if (declared) names.putIfAbsent(t.text(), null);
        }
        names.replaceAll((name, type) -> variable(name, before(position), 0));
        return names;
    }

    /**
     * Whether the file itself declares a function of this name.
     */
    public boolean declaresFunction(String name) {
        return functionIndex(name) >= 0;
    }

    private int before(int position) {
        int index = 0;
        while (index < tokens.size() && tokens.get(index).start() < position) index++;
        return index;
    }

    private boolean symbol(int index, String symbol) {
        return index >= 0 && index < tokens.size() && tokens.get(index).is(symbol);
    }

    /**
     * Whether the token is a field or method, not a variable.
     */
    private boolean member(int index) {
        return symbol(index - 1, ".") || symbol(index - 1, ":");
    }

    /**
     * Walks back to the first token of the expression that ends with the given one.
     */
    private int expressionStart(int index) {
        while (index >= 0) {
            Token t = tokens.get(index);
            if (t.is(")") || t.is("]")) {
                index = matchingOpen(index);
                if (index < 0) return -1;
                boolean callOrIndex = index > 0 && (tokens.get(index - 1).kind() == Kind.NAME
                        && !KEYWORDS.contains(tokens.get(index - 1).text())
                        || tokens.get(index - 1).is(")") || tokens.get(index - 1).is("]"));
                if (!callOrIndex) return index;
                index--;
            } else if (t.kind() == Kind.NAME && !KEYWORDS.contains(t.text())) {
                if (!member(index)) return index;
                index -= 2;
            } else {
                return -1;
            }
        }
        return -1;
    }

    private int matchingOpen(int index) {
        int depth = 0;
        for (int i = index; i >= 0; i--) {
            Token t = tokens.get(i);
            if (t.is(")") || t.is("]") || t.is("}")) depth++;
            if ((t.is("(") || t.is("[") || t.is("{")) && --depth == 0) return i;
        }
        return -1;
    }

    private int matchingClose(int index) {
        int depth = 0;
        for (int i = index; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.is("(") || t.is("[") || t.is("{")) depth++;
            if ((t.is(")") || t.is("]") || t.is("}")) && --depth == 0) return i;
        }
        return tokens.size();
    }

    private record Result(String type, int next) {
    }

    /**
     * Follows an expression from left to right.
     *
     * @param limit index of the first token that does not belong to it any more
     * @param scope index of the token whose variables count. In {@code a = a.Get_Owner()} the second {@code a} still
     *              has its old value.
     */
    private Result evaluate(int index, int limit, int scope, int depth) {
        if (index >= Math.min(limit, tokens.size()) || depth > MAX_DEPTH) return new Result(null, index);
        Token t = tokens.get(index);
        String type;
        int next = index + 1;
        if (t.kind() == Kind.STRING) return new Result("string", next);
        if (t.kind() == Kind.NUMBER) return new Result("number", next);
        if (t.is("(")) {
            type = evaluate(next, limit, scope, depth + 1).type;
            next = matchingClose(index) + 1;
        } else if (t.is("{")) {
            // A table with only one kind of values is a list of them
            String element = evaluate(next, limit, scope, depth + 1).type;
            boolean keyed = symbol(next + 1, "=") || symbol(next, "[");
            return new Result(element == null || keyed ? "table" : array(element), matchingClose(index) + 1);
        } else if (t.is("true") || t.is("false") || t.is("not")) {
            return new Result("boolean", next);
        } else if (t.kind() != Kind.NAME || KEYWORDS.contains(t.text())) {
            return new Result(null, next);
        } else if (symbol(next, "(") && next < limit) {
            type = functionResult(t.text(), depth);
            next = matchingClose(next) + 1;
        } else {
            type = variable(t.text(), scope, depth);
        }
        while (next < limit && next < tokens.size()) {
            if ((symbol(next, ".") || symbol(next, ":")) && next + 1 < limit && next + 1 < tokens.size()) {
                String name = tokens.get(next + 1).text();
                next += 2;
                boolean call = symbol(next, "(") && next < limit;
                type = call && type != null ? methodResult(type, name) : null;
                if (call) next = matchingClose(next) + 1;
            } else if (symbol(next, "[")) {
                type = element(type);
                next = matchingClose(next) + 1;
            } else if (symbol(next, "(")) {
                type = null;
                next = matchingClose(next) + 1;
            } else {
                break;
            }
        }
        return new Result(type, next);
    }

    private String functionResult(String name, int depth) {
        if (name.equals("pairs") || name.equals("ipairs")) return null;
        int own = functionIndex(name);
        if (own >= 0) return returnedType(own, depth);
        DocEntry entry = docs.lookupLua(name).orElse(null);
        return entry == null || entry.kind() == DocKind.EVENT ? null : known(entry.returns());
    }

    private String methodResult(String type, String name) {
        for (String single : type.split("\\|")) {
            DocEntry method = docs.lookupMethod(single, name).orElse(null);
            if (method != null) return known(method.returns());
        }
        return null;
    }

    private static String known(String type) {
        return type == null || type.equals("any") || type.equals("nil") ? null : type;
    }

    private static String array(String type) {
        return type.contains(",") || type.contains("|") ? "table" : type + "[]";
    }

    private static String element(String type) {
        return type != null && type.endsWith("[]") ? type.substring(0, type.length() - 2) : null;
    }

    // --------------
    // Variables   --
    // --------------

    /**
     * Class of a variable according to the last assignment before a token, otherwise the first one after it.
     */
    private String variable(String name, int index, int depth) {
        if (depth > MAX_DEPTH) return null;
        for (int i = Math.min(index, tokens.size()) - 1; i >= 0; i--) {
            String type = assigned(name, i, depth);
            if (type != null) return type;
        }
        for (int i = index + 1; i < tokens.size(); i++) {
            // Script variables are often set in a function further down
            if (symbol(i + 1, "=") || symbol(i + 1, ",")) {
                String type = assigned(name, i, depth);
                if (type != null) return type;
            }
        }
        if (isTaskForce(name)) return "TaskForce";
        DocEntry global = docs.lookupLua(name).orElse(null);
        if (global != null && (global.kind() == DocKind.VARIABLE || global.kind() == DocKind.OBJECT)) {
            return known(global.returns());
        }
        return docs.isLuaClass(name) ? name : null;
    }

    /**
     * Class the token gives to a variable, or null when it does not declare or assign it.
     */
    private String assigned(String name, int i, int depth) {
        Token t = tokens.get(i);
        if (t.kind() != Kind.NAME || !t.text().equals(name) || member(i)) return null;
        if (isParameter(i)) return parameterType(i);
        if (isLoopVariable(i)) return loopType(i, depth);

        // name = expression, or one of several names: a, name = first, second
        int position = 0, equals = i + 1;
        while (symbol(equals, ",") && equals + 1 < tokens.size() && tokens.get(equals + 1).kind() == Kind.NAME) {
            equals += 2;
        }
        if (!symbol(equals, "=")) return null;
        for (int p = i - 1; symbol(p, ",") && p > 0 && tokens.get(p - 1).kind() == Kind.NAME; p -= 2) position++;
        // Inside brackets it is a table field: { name = 1 }
        if (symbol(i - 1, "{")) return null;
        int value = equals + 1;
        for (int k = 0; ; k++) {
            Result result = evaluate(value, tokens.size(), i, depth + 1);
            if (isCompared(result.next)) return "boolean";
            if (k == position) return result.type == null ? null : part(result.type, 0);
            if (!symbol(result.next, ",")) return result.type == null ? null : part(result.type, position - k);
            value = result.next + 1;
        }
    }

    private boolean isCompared(int index) {
        return symbol(index, "==") || symbol(index, "~=") || symbol(index, "<") || symbol(index, ">")
                || symbol(index, "<=") || symbol(index, ">=");
    }

    /**
     * One of several return values such as {@code "Position, number"}.
     */
    private static String part(String type, int index) {
        String[] parts = type.split(",\\s*");
        return index < parts.length ? parts[index] : null;
    }

    /**
     * Whether an AI plan declares a task force of this name: {@code TaskForce = {{"MainForce", ...}}}. The game creates
     * the variable for it.
     */
    private boolean isTaskForce(String name) {
        for (int i = 0; i + 3 < tokens.size(); i++) {
            if (!symbol(i, "TaskForce") || !symbol(i + 1, "=") || !symbol(i + 2, "{")) continue;
            int end = matchingClose(i + 2);
            for (int k = i + 3; k < end; k++) {
                if (symbol(k, "{") && tokens.get(k + 1).kind() == Kind.STRING
                        && tokens.get(k + 1).text().equals('"' + name + '"')) return true;
            }
        }
        return false;
    }

    private int functionIndex(String name) {
        for (int i = 1; i < tokens.size(); i++) {
            if (tokens.get(i).text().equals(name) && symbol(i - 1, "function") && symbol(i + 1, "(")) return i;
        }
        return -1;
    }

    /**
     * Class of the first value a function of the file returns.
     */
    private String returnedType(int name, int depth) {
        for (int i = name + 1; i < tokens.size() && !(symbol(i, "function") && i + 1 < tokens.size()
                && tokens.get(i + 1).kind() == Kind.NAME); i++) {
            if (!symbol(i, "return")) continue;
            Result result = evaluate(i + 1, tokens.size(), i, depth + 1);
            if (isCompared(result.next)) return "boolean";
            if (result.type != null) return result.type;
        }
        return null;
    }

    private int parameterList(int i) {
        int open = i - 1;
        while (open > 0 && !symbol(open, "(")) {
            if (!symbol(open, ",") && tokens.get(open).kind() != Kind.NAME) return -1;
            open--;
        }
        if (!symbol(open, "(")) return -1;
        return symbol(open - 1, "function") || symbol(open - 2, "function") ? open : -1;
    }

    private boolean isParameter(int i) {
        return (symbol(i - 1, "(") || symbol(i - 1, ",")) && parameterList(i) >= 0;
    }

    private String parameterType(int i) {
        String byName = PARAMETER_NAMES.get(tokens.get(i).text());
        int open = parameterList(i);
        DocEntry event = tokens.get(open - 1).kind() != Kind.NAME ? null
                : docs.lookupLua(tokens.get(open - 1).text()).filter(e -> e.kind() == DocKind.EVENT || e.isHandler())
                .orElse(null);
        int position = (i - open - 1) / 2;
        if (event != null && position < event.parameters().size()) {
            return known(event.parameters().get(position).type());
        }
        return byName;
    }

    private boolean isLoopVariable(int i) {
        int p = i - 1;
        while (symbol(p, ",") && p > 0) p -= 2;
        return symbol(p, "for");
    }

    private String loopType(int i, int depth) {
        if (symbol(i + 1, "=")) return "number";
        // for index, value in pairs(list) do
        int in = i + 1;
        while (in < tokens.size() && !symbol(in, "in") && !symbol(in, "do")) in++;
        boolean second = symbol(i - 1, ",");
        if (!symbol(in, "in") || !(symbol(in + 1, "pairs") || symbol(in + 1, "ipairs"))) return null;
        if (!second) return null;
        return element(evaluate(in + 3, tokens.size(), i, depth + 1).type);
    }

}
