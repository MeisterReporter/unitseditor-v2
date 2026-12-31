package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A small preprocessor for {@code .fx} sources: includes, macros with and without parameters, and conditions.
 * <p>
 * It is written in Java so that effects are read the same way on every system, whichever compiler handles the shaders.
 */
final class FxPreprocessor {

    /**
     * Supplies included files.
     */
    interface Includes {
        /** @return the text of the file, or {@code null} if it does not exist */
        String read(String name);
    }

    /** @param parameters names of the parameters, {@code null} for a macro without a list */
    private record Macro(List<String> parameters, String body) {
    }

    /** @param active whether lines are read, {@code taken} whether a branch was read already */
    private record Condition(boolean active, boolean taken, boolean parentActive) {
    }

    private static final int MAX_DEPTH = 32;
    private static final Pattern DIRECTIVE = Pattern.compile("\\s*#\\s*(\\w*)\\s*(.*)", Pattern.DOTALL);
    private static final Pattern DEFINE = Pattern.compile("(\\w+)(\\([^)]*\\))?\\s*(.*)", Pattern.DOTALL);
    private static final Pattern INCLUDE = Pattern.compile("[\"<]([^\">]+)[\">].*", Pattern.DOTALL);
    private static final Pattern WORD = Pattern.compile("\"[^\"]*\"|[A-Za-z_]\\w*|\\d[\\w.]*");
    private static final Pattern DEFINED = Pattern.compile("\\bdefined\\s*(?:\\(\\s*(\\w+)\\s*\\)|(\\w+))");

    private final Includes includes;
    private final Map<String, Macro> macros = new HashMap<>();
    private final StringBuilder output = new StringBuilder();

    private FxPreprocessor(Includes includes) {
        this.includes = includes;
    }

    static String process(String source, String name, Includes includes) throws FxException {
        FxPreprocessor preprocessor = new FxPreprocessor(includes);
        preprocessor.file(source, name, 0);
        return preprocessor.output.toString();
    }

    private void file(String source, String name, int depth) throws FxException {
        if (depth > MAX_DEPTH) {
            throw new FxException(name + ": includes are nested too deeply");
        }
        String[] lines = stripComments(source).split("\n", -1);
        Deque<Condition> conditions = new ArrayDeque<>();
        boolean active = true;
        for (int i = 0; i < lines.length; i++) {
            int number = i + 1;
            StringBuilder joined = new StringBuilder(lines[i]);
            int continued = 0;
            while (joined.toString().stripTrailing().endsWith("\\") && i + 1 < lines.length) {
                joined.setLength(joined.toString().stripTrailing().length() - 1);
                joined.append(' ').append(lines[++i]);
                continued++;
            }
            String line = joined.toString();
            Matcher directive = DIRECTIVE.matcher(line);
            if (!directive.matches()) {
                output.append(active ? expand(line, Set.of()) : "").append("\n".repeat(continued + 1));
                continue;
            }
            String rest = directive.group(2).strip();
            try {
                switch (directive.group(1)) {
                    case "if", "ifdef", "ifndef" -> {
                        boolean value = active && switch (directive.group(1)) {
                            case "if" -> condition(rest);
                            case "ifdef" -> macros.containsKey(rest);
                            default -> !macros.containsKey(rest);
                        };
                        conditions.push(new Condition(value, value, active));
                        active = value;
                    }
                    case "elif", "else" -> {
                        if (conditions.isEmpty()) {
                            throw new FxException("#%s without #if".formatted(directive.group(1)));
                        }
                        Condition last = conditions.pop();
                        active = last.parentActive && !last.taken
                                && (directive.group(1).equals("else") || condition(rest));
                        conditions.push(new Condition(active, last.taken || active, last.parentActive));
                    }
                    case "endif" -> {
                        if (conditions.isEmpty()) {
                            throw new FxException("#endif without #if");
                        }
                        active = conditions.pop().parentActive;
                    }
                    case "define" -> {
                        if (active) {
                            define(rest);
                        }
                    }
                    case "undef" -> {
                        if (active) {
                            macros.remove(rest);
                        }
                    }
                    case "include" -> {
                        if (active) {
                            include(rest, depth);
                        }
                    }
                    case "error" -> {
                        if (active) {
                            throw new FxException("#error " + rest);
                        }
                    }
                    default -> {
                        // #pragma, #line and the like change nothing here
                    }
                }
            } catch (FxException e) {
                throw e.getMessage().startsWith("in ") ? e
                        : new FxException("in %s, line %d: %s".formatted(name, number, e.getMessage()));
            }
            output.append("\n".repeat(continued + 1));
        }
        if (!conditions.isEmpty()) {
            throw new FxException("in %s: #endif is missing".formatted(name));
        }
    }

    /** Replaces comments by spaces and keeps the line breaks. */
    private static String stripComments(String source) {
        StringBuilder result = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"') {
                int end = i + 1;
                while (end < source.length() && source.charAt(end) != '"' && source.charAt(end) != '\n') {
                    end++;
                }
                end = Math.min(end + 1, source.length());
                result.append(source, i, end);
                i = end;
            } else if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? source.length() : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                end = end < 0 ? source.length() : end + 2;
                result.append(' ');
                source.substring(i, end).chars().filter(x -> x == '\n').forEach(x -> result.append('\n'));
                i = end;
            } else {
                if (c != '\r') {
                    result.append(c);
                }
                i++;
            }
        }
        return result.toString();
    }

    private void include(String rest, int depth) throws FxException {
        Matcher matcher = INCLUDE.matcher(rest);
        if (!matcher.matches()) {
            throw new FxException("the name of the included file is not understood");
        }
        String text = includes.read(matcher.group(1));
        if (text == null) {
            throw new FxException("'%s' does not exist".formatted(matcher.group(1)));
        }
        file(text, matcher.group(1), depth + 1);
    }

    private void define(String rest) throws FxException {
        Matcher matcher = DEFINE.matcher(rest);
        if (!matcher.matches()) {
            throw new FxException("#define without a name");
        }
        List<String> parameters = null;
        if (matcher.group(2) != null) {
            parameters = new ArrayList<>();
            for (String parameter : matcher.group(2).substring(1, matcher.group(2).length() - 1).split(",")) {
                if (!parameter.isBlank()) {
                    parameters.add(parameter.strip());
                }
            }
        }
        macros.put(matcher.group(1), new Macro(parameters, matcher.group(3).strip()));
    }

    private boolean condition(String text) throws FxException {
        String replaced = DEFINED.matcher(text).replaceAll(match ->
                macros.containsKey(match.group(1) != null ? match.group(1) : match.group(2)) ? "1" : "0");
        String expanded = expand(replaced, Set.of());
        // Unknown names count as 0
        return FxExpression.parse(FxLexer.tokenize(expanded), new int[1])
                .evaluate(name -> FxExpression.Value.scalar(0f)).data()[0] != 0f;
    }

    /**
     * Replaces the macros of a text.
     *
     * @param hidden macros being replaced already, which do not replace themselves again
     */
    private String expand(String text, Set<String> hidden) {
        if (macros.isEmpty()) {
            return text;
        }
        StringBuilder result = new StringBuilder();
        Matcher matcher = WORD.matcher(text);
        int position = 0;
        while (matcher.find(position)) {
            result.append(text, position, matcher.start());
            position = matcher.end();
            String word = matcher.group();
            Macro macro = hidden.contains(word) ? null : macros.get(word);
            List<String> arguments = List.of();
            if (macro != null && macro.parameters != null) {
                arguments = new ArrayList<>();
                int end = arguments(text, position, arguments);
                if (end < 0) {
                    macro = null;
                } else {
                    position = end;
                }
            }
            if (macro == null) {
                result.append(word);
                continue;
            }
            Set<String> inner = new HashSet<>(hidden);
            inner.add(word);
            result.append(expand(insert(macro, arguments, hidden), inner));
        }
        return result.append(text, position, text.length()).toString();
    }

    /** Reads the arguments of a macro and returns the offset after them, or -1 if there are none. */
    private static int arguments(String text, int position, List<String> arguments) {
        while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
            position++;
        }
        if (position >= text.length() || text.charAt(position) != '(') {
            return -1;
        }
        int depth = 0;
        int begin = position + 1;
        for (int i = position; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')' && --depth == 0) {
                arguments.add(text.substring(begin, i).strip());
                return i + 1;
            } else if (c == ',' && depth == 1) {
                arguments.add(text.substring(begin, i).strip());
                begin = i + 1;
            }
        }
        return -1;
    }

    private String insert(Macro macro, List<String> arguments, Set<String> hidden) {
        if (macro.parameters == null || macro.parameters.isEmpty()) {
            return macro.body.replaceAll("\\s*##\\s*", "");
        }
        boolean pasted = macro.body.contains("##");
        String body = WORD.matcher(macro.body).replaceAll(match -> {
            int index = macro.parameters.indexOf(match.group());
            if (index < 0) {
                return Matcher.quoteReplacement(match.group());
            }
            String argument = index < arguments.size() ? arguments.get(index) : "";
            return Matcher.quoteReplacement(pasted ? argument : expand(argument, hidden));
        });
        return body.replaceAll("\\s*##\\s*", "");
    }
}
