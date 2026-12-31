package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxLexer.Kind;
import org.rawedit.unitseditor.petroglyph.files.fx.FxLexer.Token;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An expression of a {@code .fx} source, e.g. the value of a state ({@code AlphaBlendEnable = (Diffuse.w < 1.0f);}) or
 * an initializer. It is parsed once and evaluated whenever the parameters it reads have changed.
 */
public final class FxExpression {

    /**
     * A value with up to 16 components, row by row.
     */
    public record Value(int rows, int columns, float[] data) {

        /** Cuts longer data (arrays) to the components of the shape. */
        public Value {
            int count = Math.min(rows * columns, 16);
            if (data.length != count) {
                data = Arrays.copyOf(data, count);
            }
        }

        static Value scalar(float value) {
            return new Value(1, 1, new float[]{value});
        }
    }

    private enum Type {
        NUMBER, NAME, UNARY, BINARY, CONSTRUCTOR, FUNCTION, SWIZZLE, INDEX
    }

    /** Precedence of the binary operators, lowest first. */
    private static final Map<String, Integer> PRECEDENCE = Map.ofEntries(Map.entry("||", 1), Map.entry("&&", 2),
            Map.entry("|", 3), Map.entry("^", 4), Map.entry("&", 5), Map.entry("==", 6), Map.entry("!=", 6),
            Map.entry("<", 7), Map.entry(">", 7), Map.entry("<=", 7), Map.entry(">=", 7), Map.entry("<<", 8),
            Map.entry(">>", 8), Map.entry("+", 9), Map.entry("-", 9), Map.entry("*", 10), Map.entry("/", 10),
            Map.entry("%", 10));
    private static final Pattern NUMERIC_TYPE =
            Pattern.compile("(?:float|half|double|int|uint|bool)(?:([1-4])(?:x([1-4]))?)?");

    private final Type type;
    private final String text;
    private final float number;
    /** Shape of a constructor; 0 rows for an initializer list, which takes the shape of its parameter. */
    private final int rows;
    private final int columns;
    private final List<FxExpression> operands;

    private FxExpression(Type type, String text, float number, int rows, int columns, List<FxExpression> operands) {
        this.type = type;
        this.text = text;
        this.number = number;
        this.rows = rows;
        this.columns = columns;
        this.operands = operands;
    }

    private static FxExpression node(Type type, String text, FxExpression... operands) {
        return new FxExpression(type, text, 0f, 1, 1, List.of(operands));
    }

    // ----------
    // Parsing --
    // ----------

    /**
     * Parses an expression.
     *
     * @param position index of the first token; afterwards the index after the expression
     */
    static FxExpression parse(List<Token> tokens, int[] position) throws FxException {
        return new Parser(tokens, position).binary(1);
    }

    private record Parser(List<Token> tokens, int[] position) {

        private Token peek() {
            return tokens.get(Math.min(position[0], tokens.size() - 1));
        }

        private FxException fail(String message) {
            return new FxException("line %d: %s, found '%s'".formatted(peek().line(), message, peek().text()));
        }

        private void expect(String symbol) throws FxException {
            if (!peek().is(symbol)) {
                throw fail("'" + symbol + "' expected");
            }
            position[0]++;
        }

        FxExpression binary(int minimum) throws FxException {
            FxExpression left = unary();
            while (true) {
                Integer precedence = peek().kind() == Kind.SYMBOL ? PRECEDENCE.get(peek().text()) : null;
                if (precedence == null || precedence < minimum) {
                    return left;
                }
                String symbol = peek().text();
                position[0]++;
                left = node(Type.BINARY, symbol, left, binary(precedence + 1));
            }
        }

        private FxExpression unary() throws FxException {
            Token token = peek();
            if (token.kind() == Kind.SYMBOL && Set.of("-", "+", "!", "~").contains(token.text())) {
                position[0]++;
                return node(Type.UNARY, token.text(), unary());
            }
            FxExpression expression = primary();
            while (true) {
                if (peek().is(".")) {
                    position[0]++;
                    if (peek().kind() != Kind.IDENTIFIER) {
                        throw fail("swizzle expected");
                    }
                    expression = node(Type.SWIZZLE, peek().text(), expression);
                    position[0]++;
                } else if (peek().is("[")) {
                    position[0]++;
                    FxExpression index = binary(1);
                    expect("]");
                    expression = node(Type.INDEX, "", expression, index);
                } else {
                    return expression;
                }
            }
        }

        private List<FxExpression> arguments(String close) throws FxException {
            List<FxExpression> arguments = new ArrayList<>();
            while (!peek().is(close)) {
                arguments.add(binary(1));
                if (peek().is(",")) {
                    position[0]++;
                } else if (!peek().is(close)) {
                    throw fail("'" + close + "' or ',' expected");
                }
            }
            position[0]++;
            return arguments;
        }

        private FxExpression primary() throws FxException {
            Token token = peek();
            if (token.kind() == Kind.NUMBER) {
                position[0]++;
                return new FxExpression(Type.NUMBER, "", parseNumber(token.text()), 1, 1, List.of());
            }
            if (token.is("(")) {
                position[0]++;
                FxExpression inner = binary(1);
                expect(")");
                return inner;
            }
            if (token.is("{")) {
                position[0]++;
                return new FxExpression(Type.CONSTRUCTOR, "{}", 0f, 0, 0, arguments("}"));
            }
            if (token.kind() != Kind.IDENTIFIER) {
                throw fail("expression expected");
            }
            position[0]++;
            if (token.text().equalsIgnoreCase("true") || token.text().equalsIgnoreCase("false")) {
                float value = token.text().equalsIgnoreCase("true") ? 1f : 0f;
                return new FxExpression(Type.NUMBER, "", value, 1, 1, List.of());
            }
            if (!peek().is("(")) {
                return node(Type.NAME, token.text());
            }
            position[0]++;
            List<FxExpression> arguments = arguments(")");
            Matcher matcher = NUMERIC_TYPE.matcher(token.text());
            if (!matcher.matches()) {
                return new FxExpression(Type.FUNCTION, token.text(), 0f, 1, 1, arguments);
            }
            int first = matcher.group(1) == null ? 1 : Integer.parseInt(matcher.group(1));
            boolean matrix = matcher.group(2) != null;
            return new FxExpression(Type.CONSTRUCTOR, token.text(), 0f, matrix ? first : 1,
                    matrix ? Integer.parseInt(matcher.group(2)) : first, arguments);
        }

        private float parseNumber(String text) throws FxException {
            String lower = text.toLowerCase(Locale.ROOT);
            try {
                if (lower.startsWith("0x")) {
                    return Long.parseLong(lower.substring(2).replaceAll("[ul]+$", ""), 16);
                }
                return Float.parseFloat(lower.replaceAll("[fhul]+$", ""));
            } catch (NumberFormatException e) {
                throw new FxException("'%s' is not a number".formatted(text), e);
            }
        }
    }

    /** Returns the name if the expression is only a name, otherwise {@code null}. */
    String singleName() {
        return type == Type.NAME ? text : null;
    }

    /** Whether the expression reads one of these names. */
    boolean readsAny(Set<String> names) {
        return type == Type.NAME && names.contains(text) || operands.stream().anyMatch(o -> o.readsAny(names));
    }

    /**
     * Evaluates an initializer: nested <code>{...}</code> lists of any length become one list of components.
     */
    void flatten(Function<String, Value> lookup, List<Float> components) throws FxException {
        if (type == Type.CONSTRUCTOR && rows == 0) {
            for (FxExpression operand : operands) {
                operand.flatten(lookup, components);
            }
            return;
        }
        for (float component : evaluate(lookup).data) {
            components.add(component);
        }
    }

    // -------------
    // Evaluation --
    // -------------

    /**
     * Evaluates the expression.
     *
     * @param lookup supplies the values of names, {@code null} for unknown ones
     */
    Value evaluate(Function<String, Value> lookup) throws FxException {
        Value[] values = new Value[operands.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = operands.get(i).evaluate(lookup);
        }
        switch (type) {
            case NUMBER -> {
                return Value.scalar(number);
            }
            case NAME -> {
                Value value = lookup.apply(text);
                if (value == null) {
                    throw new FxException("unknown name '%s'".formatted(text));
                }
                return value;
            }
            case UNARY -> {
                float[] result = values[0].data.clone();
                for (int i = 0; i < result.length; i++) {
                    result[i] = switch (text) {
                        case "-" -> -result[i];
                        case "!" -> result[i] == 0f ? 1f : 0f;
                        case "~" -> ~(long) result[i];
                        default -> result[i];
                    };
                }
                return new Value(values[0].rows, values[0].columns, result);
            }
            case BINARY -> {
                return componentwise(text, values[0], values[1]);
            }
            case CONSTRUCTOR -> {
                return construct(values);
            }
            case FUNCTION -> {
                return call(values);
            }
            case SWIZZLE -> {
                float[] result = new float[Math.min(text.length(), 4)];
                for (int i = 0; i < result.length; i++) {
                    int component = Math.max("xyzw".indexOf(text.charAt(i)), "rgba".indexOf(text.charAt(i)));
                    if (component < 0 || component >= values[0].data.length) {
                        throw new FxException("swizzle '.%s' does not fit its value".formatted(text));
                    }
                    result[i] = values[0].data[component];
                }
                return new Value(1, result.length, result);
            }
            default -> {
                int index = (int) values[1].data[0];
                int width = values[0].rows > 1 ? values[0].columns : 1;
                if (index < 0 || (index + 1) * width > values[0].data.length) {
                    throw new FxException("index %d is out of range".formatted(index));
                }
                return new Value(1, width, Arrays.copyOfRange(values[0].data, index * width, (index + 1) * width));
            }
        }
    }

    private Value construct(Value[] values) throws FxException {
        float[] result = new float[16];
        int count = 0;
        for (Value value : values) {
            if (count + value.data.length > 16) {
                throw new FxException("too many components for " + text);
            }
            System.arraycopy(value.data, 0, result, count, value.data.length);
            count += value.data.length;
        }
        if (rows == 0) {
            return count > 4 ? new Value(count / 4, 4, result) : new Value(1, count, result);
        }
        if (count == 1) {
            Arrays.fill(result, result[0]);
        } else if (count != rows * columns) {
            throw new FxException("%s takes %d components, not %d".formatted(text, rows * columns, count));
        }
        return new Value(rows, columns, result);
    }

    private Value call(Value[] values) throws FxException {
        String signature = text + "/" + values.length;
        switch (signature) {
            case "saturate/1", "abs/1" -> {
                float[] result = values[0].data.clone();
                for (int i = 0; i < result.length; i++) {
                    result[i] = text.equals("abs") ? Math.abs(result[i]) : Math.clamp(result[i], 0f, 1f);
                }
                return new Value(values[0].rows, values[0].columns, result);
            }
            case "min/2", "max/2" -> {
                return componentwise(text, values[0], values[1]);
            }
            case "dot/2" -> {
                float sum = 0f;
                for (float component : componentwise("*", values[0], values[1]).data) {
                    sum += component;
                }
                return Value.scalar(sum);
            }
            case "mul/2" -> {
                return multiply(values[0], values[1]);
            }
            default -> throw new FxException("function '%s' is not supported".formatted(signature));
        }
    }

    private static Value componentwise(String operator, Value left, Value right) throws FxException {
        boolean leftScalar = left.data.length == 1;
        boolean rightScalar = right.data.length == 1;
        if (!leftScalar && !rightScalar && left.data.length != right.data.length) {
            throw new FxException("'%s' with %d and %d components".formatted(operator, left.data.length,
                    right.data.length));
        }
        Value shape = leftScalar ? right : left;
        float[] result = new float[shape.data.length];
        for (int i = 0; i < result.length; i++) {
            float a = left.data[leftScalar ? 0 : i];
            float b = right.data[rightScalar ? 0 : i];
            result[i] = switch (operator) {
                case "+" -> a + b;
                case "-" -> a - b;
                case "*" -> a * b;
                case "/" -> a / b;
                case "%" -> a % b;
                case "<" -> a < b ? 1f : 0f;
                case ">" -> a > b ? 1f : 0f;
                case "<=" -> a <= b ? 1f : 0f;
                case ">=" -> a >= b ? 1f : 0f;
                case "==" -> a == b ? 1f : 0f;
                case "!=" -> a != b ? 1f : 0f;
                case "&&" -> a != 0f && b != 0f ? 1f : 0f;
                case "||" -> a != 0f || b != 0f ? 1f : 0f;
                case "|" -> (long) a | (long) b;
                case "&" -> (long) a & (long) b;
                case "^" -> (long) a ^ (long) b;
                case "<<" -> (long) a << ((long) b & 31);
                case ">>" -> (long) a >> ((long) b & 31);
                case "min" -> Math.min(a, b);
                case "max" -> Math.max(a, b);
                default -> throw new FxException("operator '%s' is not supported".formatted(operator));
            };
        }
        return new Value(shape.rows, shape.columns, result);
    }

    /** HLSL's {@code mul}: a vector on the left is a row, on the right a column; a scalar scales. */
    private static Value multiply(Value left, Value right) throws FxException {
        if (left.data.length == 1 || right.data.length == 1) {
            return componentwise("*", left, right);
        }
        int inner = left.rows == 1 ? left.data.length : left.columns;
        int rightRows = right.rows == 1 ? right.data.length : right.rows;
        int resultColumns = right.rows == 1 ? 1 : right.columns;
        if (inner != rightRows) {
            throw new FxException("mul of matrices that do not fit");
        }
        float[] result = new float[left.rows * resultColumns];
        for (int row = 0; row < left.rows; row++) {
            for (int column = 0; column < resultColumns; column++) {
                for (int i = 0; i < inner; i++) {
                    result[row * resultColumns + column] +=
                            left.data[row * inner + i] * right.data[i * resultColumns + column];
                }
            }
        }
        return left.rows == 1 || resultColumns == 1 ? new Value(1, result.length, result)
                : new Value(left.rows, resultColumns, result);
    }
}
