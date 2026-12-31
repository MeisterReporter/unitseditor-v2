package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxConstant.RegisterSet;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Attribute;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Dimension;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Translates Direct3D 9 shader byte code (vertex and pixel shader models 1 to 3) to GLSL 330.
 * <p>
 * Every register becomes a global {@code vec4} and every instruction an assignment, so the output can be read side by
 * side with the listing of a shader compiler; removing what is not needed is left to the driver. The arithmetic
 * follows Direct3D where GLSL leaves a result undefined: reciprocals of 0 are the largest float instead of infinity, so that
 * {@code 0 * rcp(0)} (a normalized zero vector) stays 0.
 */
public final class FxShaderTranslator {

    private static final int MAX_FLOAT_REGISTERS = 256;

    // Register types of the byte code
    private static final int TEMP = 0;
    private static final int INPUT = 1;
    private static final int CONST = 2;
    private static final int ADDRESS_OR_TEXTURE = 3;
    private static final int RASTOUT = 4;
    private static final int ATTROUT = 5;
    private static final int OUTPUT = 6;
    private static final int CONST_INT = 7;
    private static final int COLOROUT = 8;
    private static final int DEPTHOUT = 9;
    private static final int SAMPLER = 10;
    private static final int CONST_BOOL = 14;
    private static final int LOOP = 15;
    private static final int MISC = 17;
    private static final int LABEL = 18;
    private static final int PREDICATE = 19;

    private static final String[] USAGES = {"position", "blendweight", "blendindices", "normal", "psize", "texcoord",
            "tangent", "binormal", "tessfactor", "positiont", "color", "fog", "depth", "sample"};
    private static final String[] COMPARISONS = {null, ">", "==", ">=", "<", "!=", "<="};

    private static final String HELPERS = """
            float d3d_rcp(float x) { return x == 0.0 ? 3.402823e38 : 1.0 / x; }
            float d3d_rsq(float x) { return x == 0.0 ? 3.402823e38 : inversesqrt(abs(x)); }
            float d3d_log(float x) { return x == 0.0 ? -3.402823e38 : log2(abs(x)); }
            vec4 d3d_nrm(vec4 v) { return v * d3d_rsq(dot(v.xyz, v.xyz)); }
            vec4 d3d_lit(vec4 v) {
                float power = clamp(v.w, -127.9961, 127.9961);
                return vec4(1.0, max(v.x, 0.0), v.x > 0.0 && v.y > 0.0 ? pow(v.y, power) : 0.0, 1.0);
            }
            """;

    private final int[] tokens;
    private final String source;
    private final FxShader shader;
    private final boolean vertex;
    private final int major;
    private final int minor;
    private final String prefix;

    private int position = 1;
    private final StringBuilder body = new StringBuilder();
    private final StringBuilder functions = new StringBuilder();
    private StringBuilder out = body;
    private int indent = 1;

    private final Set<String> registers = new TreeSet<>();
    private final Map<Integer, String> definedFloats = new TreeMap<>();
    private final Map<Integer, String> definedIntegers = new TreeMap<>();
    private final Map<Integer, String> definedBooleans = new TreeMap<>();
    private final Map<Integer, Dimension> declaredSamplers = new TreeMap<>();
    private final StringBuilder outputCopies = new StringBuilder();
    private boolean relativeConstants;
    private int highestConstant = -1;
    private int loopDepth;
    private int temporaryNames;
    /** Rows of a texture-matrix instruction sequence ({@code texm3x3pad}) collected so far. */
    private int matrixRow;

    private record Destination(String register, String mask, int shift, boolean saturate, String predicate) {
    }

    private FxShaderTranslator(int[] tokens, String source) throws FxException {
        this.tokens = tokens;
        this.source = source;
        int version = tokens.length == 0 ? 0 : tokens[0];
        int kind = version >>> 16;
        if (kind != 0xFFFE && kind != 0xFFFF) {
            throw new FxException("%s: not a Direct3D 9 shader (0x%08x)".formatted(source, version));
        }
        vertex = kind == 0xFFFE;
        major = version >> 8 & 0xFF;
        minor = version & 0xFF;
        prefix = vertex ? "vs" : "ps";
        if (major < 1 || major > 3) {
            throw new FxException("%s: shader model %d.%d is not known".formatted(source, major, minor));
        }
        shader = new FxShader(vertex);
    }

    /**
     * Translates a shader.
     *
     * @param code   the byte code, starting with the version word
     * @param source name used in error messages
     */
    public static FxShader translate(byte[] code, String source) throws FxException {
        int[] words = new int[code.length / 4];
        ByteBuffer.wrap(code).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(words);
        return translate(words, source);
    }

    static FxShader translate(int[] code, String source) throws FxException {
        FxShaderTranslator translator = new FxShaderTranslator(code, source);
        try {
            return translator.run();
        } catch (ArrayIndexOutOfBoundsException e) {
            throw new FxException(source + ": the byte code ends inside an instruction", e);
        }
    }

    /**
     * Returns the shader model, e.g. {@code ps_1_1}.
     */
    public static String modelOf(byte[] code) {
        if (code.length < 4) {
            return "none";
        }
        return ((code[2] & 0xFF) == 0xFE ? "vs_" : "ps_") + code[1] + "_" + code[0];
    }

    private FxException fail(String message) {
        return new FxException("%s (%s_%d_%d): %s".formatted(source, prefix, major, minor, message));
    }

    // -------
    // Main --
    // -------

    private FxShader run() throws FxException {
        int[] table = FxPreshader.findSection(tokens, FxConstant.TAG_CTAB);
        if (table != null) {
            shader.constants = FxConstant.parseTable(table);
        }
        int[] preshader = FxPreshader.findSection(tokens, 0x53455250); // "PRES"
        if (preshader != null && preshader.length > 0) { // The compiler leaves an empty comment for "none"
            shader.preshader = new FxPreshader(preshader);
        }

        for (int next = nextInstruction(position); next >= 0; next = nextInstruction(position)) {
            position = next;
            translateInstruction();
        }

        if (!vertex && major == 1) {
            registers.add("vec4 r0 = vec4(0.0)"); // The result of ps_1_x is whatever r0 holds at the end
            outputCopies.append("    o_color = r0;\n");
        }

        int registerCount = highestConstant + 1;
        for (FxConstant constant : shader.constants) {
            if (constant.set() == RegisterSet.FLOAT4) {
                registerCount = Math.max(registerCount, constant.register() + constant.registerCount());
            }
        }
        if (shader.preshader != null) {
            registerCount = Math.max(registerCount,
                    shader.preshader.getFirstRegister() + shader.preshader.getRegisterCount());
        }
        if (relativeConstants && shader.constants.isEmpty()) {
            registerCount = MAX_FLOAT_REGISTERS;
        }
        if (registerCount > MAX_FLOAT_REGISTERS) {
            throw fail("too many constants");
        }
        shader.floatRegisters = registerCount;

        StringBuilder code = new StringBuilder(HELPERS);
        if (vertex) {
            code.append("vec4 o_pos = vec4(0.0, 0.0, 0.0, 1.0);\n");
        } else {
            code.append("vec4 o_color = vec4(0.0);\n");
        }
        for (String register : registers) {
            code.append(register).append(";\n");
        }
        String text = functions.toString() + "void shader_main() {\n" + body + "}\n";
        // The size of the constant file is known only now
        shader.code = code.append(text.replace("$LAST_CONSTANT$", Integer.toString(Math.max(registerCount - 1, 0))))
                .toString();
        shader.epilogue = outputCopies.toString();
        return shader;
    }

    /** Skips comments; returns -1 at the end of the shader. */
    private int nextInstruction(int from) {
        while (from < tokens.length) {
            int token = tokens[from];
            if ((token & 0xFFFF) == 0xFFFE) {
                from += 1 + (token >>> 16 & 0x7FFF);
            } else if (token == 0x0000FFFF) {
                return -1;
            } else {
                return from;
            }
        }
        return -1;
    }

    private void emit(String line) {
        out.append("    ".repeat(indent)).append(line).append('\n');
    }

    /** Number of parameter tokens of instructions in shader model 1, which does not store it. */
    private int parameterCount(int opcode) throws FxException {
        return switch (opcode) {
            case 0, 0xFFFD, 28, 29, 39, 42, 43, 44 -> 0;
            case 65, 71, 72, 73, 74, 87 -> opcode == 65 || opcode == 87 ? 1 : 2;
            case 64 -> minor >= 4 ? 2 : 1;
            case 66 -> minor >= 4 ? 2 : 1;
            case 1, 6, 7, 14, 15, 16, 19, 31, 35, 36, 46, 67, 68, 69, 70, 77, 78, 79, 82, 83, 84, 85, 86 -> 2;
            case 2, 3, 5, 8, 9, 10, 11, 12, 13, 17, 20, 21, 22, 23, 24, 32, 33, 76, 89 -> 3;
            case 4, 18, 80, 88 -> 4;
            case 81 -> 5;
            default -> throw fail("unknown instruction " + opcode);
        };
    }

    private void translateInstruction() throws FxException {
        int token = tokens[position];
        int opcode = token & 0xFFFF;
        int length = major >= 2 ? token >>> 24 & 0xF : parameterCount(opcode);
        int start = position + 1;
        position = start + length;
        if (position > tokens.length) {
            throw fail("truncated");
        }

        // ps_1_x can run a colour and an alpha instruction at the same time: both read before either writes
        int next = nextInstruction(position);
        if (!vertex && major == 1 && next >= 0 && (tokens[next] & 0x40000000) != 0 && isArithmetic(opcode)) {
            int secondOpcode = tokens[next] & 0xFFFF;
            int secondStart = next + 1;
            position = secondStart + parameterCount(secondOpcode);
            Destination first = destination(start, token);
            Destination second = destination(secondStart, tokens[next]);
            int name = temporaryNames++;
            emit("vec4 pair" + name + "a = " + arithmetic(opcode, token, start + 1, first) + ";");
            emit("vec4 pair" + name + "b = " + arithmetic(secondOpcode, tokens[next], secondStart + 1, second) + ";");
            assign(first, "pair" + name + "a");
            assign(second, "pair" + name + "b");
            return;
        }

        switch (opcode) {
            case 0, 0xFFFD -> {
                // nop, phase: temporaries keep their values between the phases of ps_1_4
            }
            case 31 -> declare(tokens[start], tokens[start + 1]);
            case 81 -> {
                float[] value = new float[4];
                for (int i = 0; i < 4; i++) {
                    value[i] = Float.intBitsToFloat(tokens[start + 1 + i]);
                }
                int register = registerNumber(tokens[start]);
                definedFloats.put(register, vector(value));
                shader.definedConstants.put(register, value);
            }
            case 48 -> definedIntegers.put(registerNumber(tokens[start]), "ivec4(%d, %d, %d, %d)"
                    .formatted(tokens[start + 1], tokens[start + 2], tokens[start + 3], tokens[start + 4]));
            case 47 -> definedBooleans.put(registerNumber(tokens[start]), tokens[start + 1] != 0 ? "true" : "false");
            case 25 -> emit("label" + registerNumber(tokens[start]) + "();");
            case 26 -> emit("if (" + condition(start + 1) + ") { label" + registerNumber(tokens[start]) + "(); }");
            case 28 -> {
                if (out == functions && indent == 1) {
                    functions.append("}\n");
                    out = null; // Only a label can follow
                } else if (nextInstruction(position) >= 0) {
                    boolean atLabel = (tokens[nextInstruction(position)] & 0xFFFF) == 30;
                    if (!atLabel) {
                        emit("return;");
                    }
                }
            }
            case 30 -> {
                out = functions;
                indent = 1;
                functions.append("void label").append(registerNumber(tokens[start])).append("() {\n");
            }
            case 27 -> beginLoop(tokens[start + 1], true);
            case 38 -> beginLoop(tokens[start], false);
            case 29, 39 -> {
                endBlock();
                if (opcode == 29) {
                    loopDepth--;
                }
            }
            case 40 -> beginBlock("if (" + condition(start) + ") {");
            case 41 -> beginBlock("if (" + comparison(token, start) + ") {");
            case 42 -> {
                indent--;
                emit("} else {");
                indent++;
            }
            case 43 -> endBlock();
            case 44 -> emit("break;");
            case 45 -> emit("if (" + comparison(token, start) + ") { break; }");
            case 96 -> emit("if (" + condition(start) + ") { break; }");
            case 94 -> setPredicate(token, start);
            case 65 -> kill(start);
            case 71, 73 -> {
                // texm3x2pad, texm3x3pad: one row of the matrix product
                registers.add("vec4 texture_matrix = vec4(0.0)");
                emit("texture_matrix." + "xyz".charAt(matrixRow++) + " = " + matrixRowProduct(start) + ";");
            }
            case 87 -> {
                String register = register(tokens[start], start, false);
                emit("gl_FragDepth = clamp(" + register + ".x / min(" + register + ".y, 1.0), 0.0, 1.0);");
            }
            case 84 -> {
                emit("texture_matrix.y = " + matrixRowProduct(start) + ";");
                emit("gl_FragDepth = texture_matrix.y == 0.0 ? 1.0 : "
                        + "clamp(texture_matrix.x / texture_matrix.y, 0.0, 1.0);");
                matrixRow = 0;
            }
            case 37 -> {
                Destination target = destination(start, token);
                String angle = sourceOperand(tokens[operandStart(start, token)], operandStart(start, token)) + ".x";
                assign(target, "vec4(cos(" + angle + "), sin(" + angle + "), 0.0, 0.0)");
            }
            default -> {
                Destination target = destination(start, token);
                assign(target, isTexture(opcode) ? texture(opcode, token, start, target)
                        : arithmetic(opcode, token, operandStart(start, token), target));
            }
        }
    }

    /** Index of the first source operand: after the destination and, for predicated instructions, the predicate. */
    private int operandStart(int start, int token) {
        int index = start + 1;
        if ((tokens[start] & 0x2000) != 0 && major >= 3) {
            index++; // o[aL] has its address register in an extra token
        }
        return (token & 0x10000000) != 0 ? index + 1 : index;
    }

    private static boolean isTexture(int opcode) {
        return opcode == 64 || opcode == 66 || opcode >= 67 && opcode <= 77 || opcode >= 82 && opcode <= 87
                || opcode == 89 || opcode == 93 || opcode == 95;
    }

    private static boolean isArithmetic(int opcode) {
        return opcode != 0 && opcode != 0xFFFD && opcode != 31 && opcode != 81 && opcode != 65 && !isTexture(opcode);
    }

    // ---------------
    // Flow control --
    // ---------------

    private void beginBlock(String line) {
        emit(line);
        indent++;
    }

    private void endBlock() {
        indent--;
        emit("}");
    }

    private void beginLoop(int counter, boolean addressed) {
        String values = integerConstant(registerNumber(counter));
        String name = "i" + temporaryNames++;
        if (addressed) {
            loopDepth++;
            beginBlock("for (int " + name + " = 0, aL" + loopDepth + " = " + values + ".y; " + name + " < " + values
                    + ".x; " + name + "++, aL" + loopDepth + " += " + values + ".z) {");
        } else {
            beginBlock("for (int " + name + " = 0; " + name + " < " + values + ".x; " + name + "++) {");
        }
    }

    private String integerConstant(int register) {
        String defined = definedIntegers.get(register);
        if (defined != null) {
            return defined;
        }
        shader.usesIntegers = true;
        return prefix + "_i[" + register + "]";
    }

    /** A boolean register or a predicate component, possibly negated. */
    private String condition(int index) throws FxException {
        int operand = tokens[index];
        int register = registerNumber(operand);
        String text;
        if (registerType(operand) == CONST_BOOL) {
            text = definedBooleans.get(register);
            if (text == null) {
                shader.usesBooleans = true;
                text = "(" + prefix + "_b[" + register + "] != 0)";
            }
        } else if (registerType(operand) == PREDICATE) {
            text = "p" + register + "." + "xyzw".charAt(operand >> 16 & 3);
        } else {
            throw fail("condition on register type " + registerType(operand));
        }
        return (operand >>> 24 & 0xF) == 13 ? "!" + text : text;
    }

    private String comparison(int token, int start) throws FxException {
        int first = operandLength(start);
        return sourceOperand(tokens[start], start) + ".x " + comparisonOperator(token) + " "
                + sourceOperand(tokens[start + first], start + first) + ".x";
    }

    private String comparisonOperator(int token) throws FxException {
        int comparison = token >> 16 & 7;
        if (comparison == 0 || comparison == 7) {
            throw fail("unknown comparison");
        }
        return COMPARISONS[comparison];
    }

    private void setPredicate(int token, int start) throws FxException {
        String register = "p" + registerNumber(tokens[start]);
        registers.add("bvec4 " + register + " = bvec4(false)");
        int first = operandLength(start + 1);
        String a = sourceOperand(tokens[start + 1], start + 1);
        String b = sourceOperand(tokens[start + 1 + first], start + 1 + first);
        for (char c : maskOf(tokens[start]).toCharArray()) {
            emit(register + "." + c + " = " + a + "." + c + " " + comparisonOperator(token) + " " + b + "." + c + ";");
        }
    }

    private void kill(int start) throws FxException {
        // Model 1 tests the first three components, later ones those of the write mask
        String mask = major == 1 ? "xyz" : maskOf(tokens[start]);
        String register = register(tokens[start], start, false);
        List<String> tests = new ArrayList<>();
        for (char c : mask.toCharArray()) {
            tests.add(register + "." + c + " < 0.0");
        }
        emit("if (" + String.join(" || ", tests) + ") { discard; }");
    }

    // ------------
    // Registers --
    // ------------

    private static int registerType(int token) {
        return token >>> 28 & 7 | token >>> 8 & 0x18;
    }

    private static int registerNumber(int token) {
        return token & 0x7FF;
    }

    private static String maskOf(int token) {
        StringBuilder mask = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if ((token >> 16 + i & 1) != 0) {
                mask.append("xyzw".charAt(i));
            }
        }
        return mask.toString();
    }

    /** Tokens of a source operand: relative addressing names its register in a second one from model 2 on. */
    private int operandLength(int index) {
        return (tokens[index] & 0x2000) != 0 && major >= 2 ? 2 : 1;
    }

    private void declare(int usageToken, int registerToken) throws FxException {
        int type = registerType(registerToken);
        int number = registerNumber(registerToken);
        if (type == SAMPLER) {
            declaredSamplers.put(number, switch (usageToken >>> 27 & 0xF) {
                case 3 -> Dimension.CUBE;
                case 4 -> Dimension.VOLUME;
                default -> Dimension.TEXTURE_2D;
            });
            return;
        }
        int usage = usageToken & 0x1F;
        int usageIndex = usageToken >> 16 & 0xF;
        if (vertex && type == INPUT) {
            Attribute attribute;
            try {
                attribute = Attribute.valueOf(USAGES[usage].toUpperCase(Locale.ROOT) + usageIndex);
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                throw fail("vertex input with usage %d.%d".formatted(usage, usageIndex));
            }
            shader.attributes.add(attribute);
            registers.add("vec4 v" + number + " = vec4(0.0)");
            shader.prologue += "    v" + number + " = " + attribute.glsl() + ";\n";
        } else if (major >= 3 && (type == INPUT || type == OUTPUT) && usage < USAGES.length) {
            String mask = maskOf(registerToken);
            String varying = "v_" + USAGES[usage] + usageIndex;
            if (type == INPUT) {
                shader.varyings.add(varying);
                registers.add("vec4 v" + number + " = vec4(0.0)");
                shader.prologue += "    v" + number + "." + mask + " = " + varying + "." + mask + ";\n";
            } else {
                registers.add("vec4 o" + number + " = vec4(0.0)");
                if (usage == 0 && usageIndex == 0) {
                    outputCopies.append("    o_pos = o").append(number).append(";\n");
                } else {
                    if (shader.varyings.add(varying)) {
                        outputCopies.append("    ").append(varying).append(" = vec4(0.0);\n");
                    }
                    outputCopies.append("    ").append(varying).append('.').append(mask).append(" = o").append(number)
                            .append('.').append(mask).append(";\n");
                }
            }
        }
        // Pixel inputs of model 2 need no declaration: their registers have fixed meanings
    }

    /** Declares an output of vertex shader models 1 and 2, whose registers have fixed meanings. */
    private String fixedOutput(String register, String varying, boolean clamped) {
        registers.add("vec4 " + register + " = vec4(0.0)");
        if (shader.varyings.add(varying)) {
            outputCopies.append("    ").append(varying).append(" = ")
                    .append(clamped ? "clamp(" + register + ", 0.0, 1.0)" : register).append(";\n");
        }
        return register;
    }

    /** Declares an interpolated input of pixel shader models 1 and 2. */
    private String fixedInput(String register, String varying) {
        if (shader.varyings.add(varying)) {
            registers.add("vec4 " + register + " = vec4(0.0)");
            shader.prologue += "    " + register + " = " + varying + ";\n";
        }
        return register;
    }

    /** Returns the GLSL variable of a register and makes sure that it is declared. */
    private String register(int token, int index, boolean write) throws FxException {
        int type = registerType(token);
        int number = registerNumber(token);
        boolean relative = (token & 0x2000) != 0;
        if (relative && type != CONST) {
            throw fail("relative addressing of register type " + type);
        }
        switch (type) {
            case TEMP -> {
                registers.add("vec4 r" + number + " = vec4(0.0)");
                return "r" + number;
            }
            case INPUT -> {
                if (!vertex && major < 3) {
                    return fixedInput("v" + number, "v_color" + number);
                }
                registers.add("vec4 v" + number + " = vec4(0.0)");
                return "v" + number;
            }
            case CONST -> {
                if (relative) {
                    relativeConstants = true;
                    String address = major >= 2 ? addressOperand(tokens[index + 1]) : "a0.x";
                    registers.add("ivec4 a0 = ivec4(0)");
                    return "%s_c[clamp(%s + %d, 0, $LAST_CONSTANT$)]".formatted(prefix, address, number);
                }
                String defined = definedFloats.get(number);
                if (defined != null) {
                    return defined;
                }
                highestConstant = Math.max(highestConstant, number);
                return prefix + "_c[" + number + "]";
            }
            case ADDRESS_OR_TEXTURE -> {
                if (vertex) {
                    registers.add("ivec4 a0 = ivec4(0)");
                    return "a0";
                }
                return fixedInput("t" + number, "v_texcoord" + number);
            }
            case RASTOUT -> {
                if (number == 0) {
                    return "o_pos";
                }
                String name = number == 1 ? "o_fog" : "o_pointsize"; // Neither fog nor points are drawn
                registers.add("vec4 " + name + " = vec4(0.0)");
                return name;
            }
            case ATTROUT -> {
                return fixedOutput("oD" + number, "v_color" + number, true);
            }
            case OUTPUT -> {
                if (major >= 3) {
                    registers.add("vec4 o" + number + " = vec4(0.0)");
                    return "o" + number;
                }
                return fixedOutput("oT" + number, "v_texcoord" + number, false);
            }
            case COLOROUT -> {
                if (number == 0) {
                    return "o_color";
                }
                registers.add("vec4 o_color" + number + " = vec4(0.0)"); // Further render targets are not used
                return "o_color" + number;
            }
            case DEPTHOUT -> {
                if (registers.add("vec4 o_depth = vec4(0.0)")) {
                    outputCopies.append("    gl_FragDepth = o_depth.x;\n");
                }
                return "o_depth";
            }
            case MISC -> {
                shader.usesScreenPosition |= number == 0;
                return number == 0 ? "vec4(gl_FragCoord.xy - 0.5, 0.0, 0.0)"
                        : "vec4(gl_FrontFacing ? 1.0 : -1.0)";
            }
            case LOOP -> {
                return "vec4(aL" + loopDepth + ")";
            }
            default -> throw fail((write ? "writes" : "reads") + " register type " + type);
        }
    }

    private String addressOperand(int token) throws FxException {
        if (registerType(token) == LOOP) {
            return "aL" + loopDepth;
        }
        if (registerType(token) != ADDRESS_OR_TEXTURE) {
            throw fail("relative addressing by register type " + registerType(token));
        }
        return "a0." + "xyzw".charAt(token >> 16 & 3);
    }

    /** Returns a source operand with swizzle and modifier as a {@code vec4} expression that can take a swizzle. */
    private String sourceOperand(int token, int index) throws FxException {
        String value = register(token, index, false);
        if (value.equals("a0")) {
            value = "vec4(a0)";
        }
        int swizzle = token >> 16 & 0xFF;
        if (swizzle != 0xE4) {
            StringBuilder components = new StringBuilder(".");
            for (int i = 0; i < 4; i++) {
                components.append("xyzw".charAt(swizzle >> i * 2 & 3));
            }
            value += components;
        }
        return switch (token >>> 24 & 0xF) {
            case 0 -> value;
            case 1 -> "(-" + value + ")";
            case 2 -> "(" + value + " - 0.5)";
            case 3 -> "(0.5 - " + value + ")";
            case 4 -> "(2.0 * (" + value + " - 0.5))";
            case 5 -> "(-2.0 * (" + value + " - 0.5))";
            case 6 -> "(1.0 - " + value + ")";
            case 7 -> "(2.0 * " + value + ")";
            case 8 -> "(-2.0 * " + value + ")";
            case 9 -> "(" + value + " / " + value + ".z)";
            case 10 -> "(" + value + " / " + value + ".w)";
            case 11 -> "abs(" + value + ")";
            case 12 -> "(-abs(" + value + "))";
            default -> throw fail("unknown source modifier " + (token >>> 24 & 0xF));
        };
    }

    private Destination destination(int index, int instruction) throws FxException {
        int token = tokens[index];
        int shift = token >>> 24 & 0xF;
        String predicate = null;
        if ((instruction & 0x10000000) != 0) {
            int predicateToken = tokens[index + 1];
            StringBuilder swizzle = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                swizzle.append("xyzw".charAt(predicateToken >> 16 + i * 2 & 3));
            }
            predicate = "p" + registerNumber(predicateToken) + "." + swizzle;
            if ((predicateToken >>> 24 & 0xF) == 13) {
                predicate = "not(" + predicate + ")";
            }
        }
        return new Destination(register(token, index, true), maskOf(token), shift >= 8 ? shift - 16 : shift,
                (token >> 20 & 1) != 0, predicate);
    }

    private void assign(Destination target, String value) {
        if (target.mask.isEmpty()) {
            return;
        }
        if (target.shift != 0) {
            value = "(" + value + ") * " + number((float) Math.pow(2, target.shift));
        }
        if (target.saturate) {
            value = "clamp(" + value + ", 0.0, 1.0)";
        }
        if (target.predicate != null) {
            value = "mix(" + target.register + ", " + value + ", " + target.predicate + ")";
        }
        if (target.mask.length() == 4) {
            emit(target.register + " = " + value + ";");
        } else {
            emit(target.register + "." + target.mask + " = (" + value + ")." + target.mask + ";");
        }
    }

    // ---------------
    // Instructions --
    // ---------------

    private String arithmetic(int opcode, int token, int index, Destination target) throws FxException {
        String[] s = new String[3];
        int[] at = new int[3];
        for (int i = 0; i < sourceCount(opcode); i++) {
            at[i] = index;
            s[i] = sourceOperand(tokens[index], index);
            index += operandLength(index);
        }
        return switch (opcode) {
            case 1 -> target.register.equals("a0") ? "ivec4(floor(" + s[0] + "))" : s[0];
            case 46 -> "ivec4(floor(" + s[0] + " + 0.5))";
            case 2 -> s[0] + " + " + s[1];
            case 3 -> s[0] + " - " + s[1];
            case 4 -> s[0] + " * " + s[1] + " + " + s[2];
            case 5 -> s[0] + " * " + s[1];
            case 6 -> "vec4(d3d_rcp(" + s[0] + ".x))";
            case 7 -> "vec4(d3d_rsq(" + s[0] + ".x))";
            case 8 -> "vec4(dot(" + s[0] + ".xyz, " + s[1] + ".xyz))";
            case 9 -> "vec4(dot(" + s[0] + ", " + s[1] + "))";
            case 10 -> "min(" + s[0] + ", " + s[1] + ")";
            case 11 -> "max(" + s[0] + ", " + s[1] + ")";
            case 12 -> "vec4(lessThan(" + s[0] + ", " + s[1] + "))";
            case 13 -> "vec4(greaterThanEqual(" + s[0] + ", " + s[1] + "))";
            case 14 -> "vec4(exp2(" + s[0] + ".x))";
            case 78 -> major == 1 ? "vec4(exp2(floor(%1$s.x)), fract(%1$s.x), exp2(%1$s.x), 1.0)".formatted(s[0])
                    : "vec4(exp2(" + s[0] + ".x))";
            case 15, 79 -> "vec4(d3d_log(" + s[0] + ".x))";
            case 16 -> "d3d_lit(" + s[0] + ")";
            case 17 -> "vec4(1.0, %1$s.y * %2$s.y, %1$s.z, %2$s.w)".formatted(s[0], s[1]);
            case 18 -> "mix(" + s[2] + ", " + s[1] + ", " + s[0] + ")";
            case 19 -> "fract(" + s[0] + ")";
            case 20 -> matrixProduct(s[0], at[1], 4, "");
            case 21 -> matrixProduct(s[0], at[1], 3, "");
            case 22 -> matrixProduct(s[0], at[1], 4, ".xyz");
            case 23 -> matrixProduct(s[0], at[1], 3, ".xyz");
            case 24 -> matrixProduct(s[0], at[1], 2, ".xyz");
            case 32 -> "vec4(pow(abs(" + s[0] + ".x), " + s[1] + ".x))";
            case 33 -> "vec4(cross(" + s[0] + ".xyz, " + s[1] + ".xyz), 1.0)";
            case 34 -> "sign(" + s[0] + ")";
            case 35 -> "abs(" + s[0] + ")";
            case 36 -> "d3d_nrm(" + s[0] + ")";
            case 80 -> major == 1 && minor < 4 ? "(" + s[0] + ".w > 0.5 ? " + s[1] + " : " + s[2] + ")"
                    : "mix(" + s[2] + ", " + s[1] + ", greaterThan(" + s[0] + ", vec4(0.5)))";
            case 88 -> "mix(" + s[2] + ", " + s[1] + ", greaterThanEqual(" + s[0] + ", vec4(0.0)))";
            case 90 -> "vec4(dot(" + s[0] + ".xy, " + s[1] + ".xy) + " + s[2] + ".x)";
            case 91 -> "dFdx(" + s[0] + ")";
            case 92 -> "(-dFdy(" + s[0] + "))"; // The screen's y axis points down in Direct3D
            default -> throw fail("instruction " + opcode + " is not implemented");
        };
    }

    private static int sourceCount(int opcode) {
        return switch (opcode) {
            case 4, 18, 80, 88, 90 -> 3;
            case 2, 3, 5, 8, 9, 10, 11, 12, 13, 17, 20, 21, 22, 23, 24, 32, 33 -> 2;
            default -> 1;
        };
    }

    /** {@code m4x4} and its relatives: dot products with consecutive registers. */
    private String matrixProduct(String vector, int matrixIndex, int rows, String part) throws FxException {
        List<String> products = new ArrayList<>();
        for (int row = 0; row < 4; row++) {
            products.add(row < rows
                    ? "dot(" + vector + part + ", " + sourceOperand(tokens[matrixIndex] + row, matrixIndex) + part + ")"
                    : "0.0");
        }
        return "vec4(" + String.join(", ", products) + ")";
    }

    // -----------
    // Textures --
    // -----------

    private Dimension dimensionOf(int sampler, Dimension fallback) {
        Dimension declared = declaredSamplers.get(sampler);
        if (declared != null) {
            return declared;
        }
        for (FxConstant constant : shader.constants) {
            if (constant.set() == RegisterSet.SAMPLER && sampler >= constant.register()
                    && sampler < constant.register() + Math.max(constant.registerCount(), 1)) {
                if (constant.type() == Type.SAMPLER_CUBE || constant.type() == Type.TEXTURE_CUBE) {
                    return Dimension.CUBE;
                }
                if (constant.type() == Type.SAMPLER_3D || constant.type() == Type.TEXTURE_3D) {
                    return Dimension.VOLUME;
                }
                if (constant.type() == Type.SAMPLER_2D || constant.type() == Type.TEXTURE_2D) {
                    return Dimension.TEXTURE_2D;
                }
            }
        }
        return fallback;
    }

    /** Samples a texture; {@code coordinate} must be an expression that can take a swizzle. */
    private String sample(int sampler, String coordinate, Dimension fallback, String function, String more) {
        Dimension dimension = shader.samplers.computeIfAbsent(sampler, s -> dimensionOf(s, fallback));
        return function + "(" + prefix + "_s" + sampler + ", " + coordinate
                + (dimension == Dimension.TEXTURE_2D ? ".xy" : ".xyz") + more + ")";
    }

    private String sample(int sampler, String coordinate, Dimension fallback) {
        return sample(sampler, coordinate, fallback, "texture", "");
    }

    /** Row of a texture matrix: interpolated coordinate of this stage times the value of an earlier stage. */
    private String matrixRowProduct(int start) throws FxException {
        String coordinate = register(tokens[start], start, false);
        return "dot(" + coordinate + ".xyz, " + sourceOperand(tokens[start + 1], start + 1) + ".xyz)";
    }

    private String texture(int opcode, int token, int start, Destination target) throws FxException {
        int stage = registerNumber(tokens[start]);
        int index = operandStart(start, token);
        String first = index < position ? sourceOperand(tokens[index], index) : target.register;
        switch (opcode) {
            case 64 -> { // texcoord, texcrd
                return minor >= 4 ? first : "vec4(clamp(" + target.register + ".xyz, 0.0, 1.0), 1.0)";
            }
            case 66 -> { // tex, texld
                if (major == 1) {
                    return sample(stage, minor >= 4 ? first : target.register, Dimension.TEXTURE_2D);
                }
                int sampler = registerNumber(tokens[index + operandLength(index)]);
                boolean projected = (token >> 16 & 1) != 0;
                boolean biased = (token >> 17 & 1) != 0;
                return sample(sampler, projected ? "(" + first + " / " + first + ".w)" : first, Dimension.TEXTURE_2D,
                        "texture", biased ? ", " + first + ".w" : "");
            }
            case 93 -> { // texldd
                int second = index + operandLength(index) + 1;
                int third = second + operandLength(second);
                int sampler = registerNumber(tokens[second - 1]);
                Dimension dimension = dimensionOf(sampler, Dimension.TEXTURE_2D);
                String part = dimension == Dimension.TEXTURE_2D ? ".xy" : ".xyz";
                return sample(sampler, first, dimension, "textureGrad", ", " + sourceOperand(tokens[second], second)
                        + part + ", " + sourceOperand(tokens[third], third) + part);
            }
            case 95 -> { // texldl
                return sample(registerNumber(tokens[index + operandLength(index)]), first, Dimension.TEXTURE_2D,
                        "textureLod", ", " + first + ".w");
            }
            case 67, 68 -> { // texbem, texbeml
                shader.usesBump = true;
                String coordinate = "(" + target.register + " + " + bump(stage, first) + ")";
                String sampled = sample(stage, coordinate, Dimension.TEXTURE_2D);
                return opcode == 67 ? sampled : sampled + " * clamp(" + first + ".z * u_bumpLuminance[" + stage
                        + "].x + u_bumpLuminance[" + stage + "].y, 0.0, 1.0)";
            }
            case 89 -> { // bem
                shader.usesBump = true;
                int second = index + operandLength(index);
                return first + " + " + bump(stage, sourceOperand(tokens[second], second));
            }
            case 69 -> { // texreg2ar
                return sample(stage, first + ".wxxx", Dimension.TEXTURE_2D);
            }
            case 70 -> { // texreg2gb
                return sample(stage, first + ".yzzz", Dimension.TEXTURE_2D);
            }
            case 82 -> { // texreg2rgb
                return sample(stage, first, Dimension.TEXTURE_2D);
            }
            case 83 -> { // texdp3tex
                return sample(stage, "vec4(" + matrixRowProduct(start) + ", 0.0, 0.0, 0.0)", Dimension.TEXTURE_2D);
            }
            case 85 -> { // texdp3
                return "vec4(" + matrixRowProduct(start) + ")";
            }
            case 72 -> { // texm3x2tex
                emit("texture_matrix.y = " + matrixRowProduct(start) + ";");
                matrixRow = 0;
                return sample(stage, "texture_matrix", Dimension.TEXTURE_2D);
            }
            case 74, 76, 77, 86 -> { // texm3x3tex, texm3x3spec, texm3x3vspec, texm3x3
                emit("texture_matrix.z = " + matrixRowProduct(start) + ";");
                matrixRow = 0;
                if (opcode == 86) {
                    return "vec4(texture_matrix.xyz, 1.0)";
                }
                if (opcode == 74) {
                    return sample(stage, "texture_matrix", Dimension.CUBE);
                }
                // The eye vector is a constant, or lies in the fourth components of the three coordinates
                String eye = opcode == 76 ? sourceOperand(tokens[index + 1], index + 1) + ".xyz"
                        : "vec3(v_texcoord%d.w, v_texcoord%d.w, v_texcoord%d.w)".formatted(stage - 2, stage - 1, stage);
                return sample(stage, "vec4(reflect(-normalize(" + eye + "), d3d_nrm(texture_matrix).xyz), 0.0)",
                        Dimension.CUBE);
            }
            default -> throw fail("texture instruction " + opcode + " is not implemented");
        }
    }

    /** Offset by the bump environment matrix of a stage. */
    private static String bump(int stage, String value) {
        return "vec4(dot(u_bump[%1$d].xz, %2$s.xy), dot(u_bump[%1$d].yw, %2$s.xy), 0.0, 0.0)".formatted(stage, value);
    }

    // ----------
    // Numbers --
    // ----------

    static String number(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return "intBitsToFloat(" + Float.floatToRawIntBits(value) + ")";
        }
        return Float.toString(value);
    }

    private static String vector(float[] value) {
        List<String> parts = new ArrayList<>();
        for (float component : value) {
            parts.add(number(component));
        }
        return "vec4(" + String.join(", ", parts) + ")";
    }
}
