package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Pass;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Shape;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.StateAssignment;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Technique;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.ValueKind;
import org.rawedit.unitseditor.petroglyph.files.fx.FxLexer.Kind;
import org.rawedit.unitseditor.petroglyph.files.fx.FxLexer.Token;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compiles an effect source ({@code .fx}) to the structure a compiled {@code .fxo} has.
 * <p>
 * A source is HLSL plus the syntax of effects: annotations, sampler states, state blocks, techniques. This class reads
 * the effect syntax itself. For every {@code compile} statement it hands the HLSL to the {@link HlslCompiler}, with
 * everything that belongs to the effect only replaced by spaces.
 */
final class FxCompiler {

    private static final Set<String> MODIFIERS = Set.of("static", "const", "uniform", "shared", "extern", "volatile",
            "inline", "row_major", "column_major", "nointerpolation", "precise");

    private static final Map<String, Type> OBJECT_TYPES = Map.ofEntries(Map.entry("texture", Type.TEXTURE),
            Map.entry("texture1d", Type.TEXTURE_1D), Map.entry("texture2d", Type.TEXTURE_2D),
            Map.entry("texture3d", Type.TEXTURE_3D), Map.entry("texturecube", Type.TEXTURE_CUBE),
            Map.entry("sampler", Type.SAMPLER), Map.entry("sampler1d", Type.SAMPLER_1D),
            Map.entry("sampler2d", Type.SAMPLER_2D), Map.entry("sampler3d", Type.SAMPLER_3D),
            Map.entry("samplercube", Type.SAMPLER_CUBE), Map.entry("string", Type.STRING),
            Map.entry("vertexshader", Type.VERTEX_SHADER), Map.entry("pixelshader", Type.PIXEL_SHADER));

    private static final Pattern NUMERIC_TYPE =
            Pattern.compile("(float|half|double|int|uint|bool)(?:([1-4])(?:x([1-4]))?)?");

    // Names that stand for a number in some states only. They are listed by value, starting at the given one.
    private static final Map<String, Integer> COMPARE =
            names(1, "NEVER LESS EQUAL LESSEQUAL GREATER NOTEQUAL GREATEREQUAL ALWAYS");
    private static final Map<String, Integer> BLEND = names(1, "ZERO ONE SRCCOLOR INVSRCCOLOR SRCALPHA INVSRCALPHA "
            + "DESTALPHA INVDESTALPHA DESTCOLOR INVDESTCOLOR SRCALPHASAT BOTHSRCALPHA BOTHINVSRCALPHA BLENDFACTOR "
            + "INVBLENDFACTOR");
    private static final Map<String, Integer> BLEND_OPERATIONS = names(1, "ADD SUBTRACT REVSUBTRACT MIN MAX");
    private static final Map<String, Integer> CULL = names(1, "NONE CW CCW");
    private static final Map<String, Integer> FILL = names(1, "POINT WIREFRAME SOLID");
    private static final Map<String, Integer> SHADE = names(1, "FLAT GOURAUD PHONG");
    private static final Map<String, Integer> DEPTH = names(0, "FALSE TRUE USEW");
    private static final Map<String, Integer> STENCIL =
            names(1, "KEEP ZERO REPLACE INCRSAT DECRSAT INVERT INCR DECR");
    private static final Map<String, Integer> FOG = names(0, "NONE EXP EXP2 LINEAR");
    private static final Map<String, Integer> MATERIAL = names(0, "MATERIAL COLOR1 COLOR2");
    private static final Map<String, Integer> VERTEX_BLEND = Map.of("DISABLE", 0, "TWEENING", 255, "0WEIGHTS", 256);
    private static final Map<String, Integer> COLOR_WRITE = Map.of("RED", 1, "GREEN", 2, "BLUE", 4, "ALPHA", 8);
    private static final Map<String, Integer> TEXTURE_OPERATIONS = names(1, "DISABLE SELECTARG1 SELECTARG2 MODULATE "
            + "MODULATE2X MODULATE4X ADD ADDSIGNED ADDSIGNED2X SUBTRACT ADDSMOOTH BLENDDIFFUSEALPHA BLENDTEXTUREALPHA "
            + "BLENDFACTORALPHA BLENDTEXTUREALPHAPM BLENDCURRENTALPHA PREMODULATE MODULATEALPHA_ADDCOLOR "
            + "MODULATECOLOR_ADDALPHA MODULATEINVALPHA_ADDCOLOR MODULATEINVCOLOR_ADDALPHA BUMPENVMAP "
            + "BUMPENVMAPLUMINANCE DOTPRODUCT3 MULTIPLYADD LERP");
    private static final Map<String, Integer> TEXTURE_ARGUMENTS = Map.of("DIFFUSE", 0, "CURRENT", 1, "TEXTURE", 2,
            "TFACTOR", 3, "SPECULAR", 4, "TEMP", 5, "CONSTANT", 6, "COMPLEMENT", 0x10, "ALPHAREPLICATE", 0x20);
    private static final Map<String, Integer> COORDINATES = Map.of("PASSTHRU", 0, "CAMERASPACENORMAL", 0x10000,
            "CAMERASPACEPOSITION", 0x20000, "CAMERASPACEREFLECTIONVECTOR", 0x30000, "SPHEREMAP", 0x40000);
    private static final Map<String, Integer> TRANSFORM = Map.of("DISABLE", 0, "COUNT1", 1, "COUNT2", 2, "COUNT3", 3,
            "COUNT4", 4, "PROJECTED", 256);
    private static final Map<String, Integer> ADDRESS = names(1, "WRAP MIRROR CLAMP BORDER MIRRORONCE");
    private static final Map<String, Integer> FILTER =
            Map.of("NONE", 0, "POINT", 1, "LINEAR", 2, "ANISOTROPIC", 3, "PYRAMIDALQUAD", 6, "GAUSSIANQUAD", 7);

    private record Range(int begin, int end) {
    }

    /** A function of the source; offsets into the text, the parameters as token numbers. */
    private record HlslFunction(int typeBegin, int nameBegin, int firstParameter, int endParameter, String semantic) {
    }

    /** {@code : register(vs, c0)}, which counts for one kind of shader only. */
    private record Reservation(Range range, String stage, String register) {
    }

    private record Request(String profile, String function, List<String> arguments) {
        boolean vertex() {
            return profile.startsWith("vs");
        }
    }

    private final String source;
    private final List<Token> tokens;
    private final int[] position = {0};

    private final List<Parameter> parameters = new ArrayList<>();
    private final Set<String> parameterNames = new HashSet<>();
    private final Map<String, FxExpression.Value> constants = new HashMap<>();
    private final Map<String, List<StateAssignment>> stateBlocks = new HashMap<>();
    private final Map<String, HlslFunction> functions = new HashMap<>();
    private final List<Technique> techniques = new ArrayList<>();
    private final List<byte[]> objects = new ArrayList<>();
    /** The shaders to compile by the number of their object. */
    private final Map<Request, Integer> requests = new LinkedHashMap<>();

    /** What the shader compiler must not see. */
    private final List<Range> blanks = new ArrayList<>();
    private final List<Reservation> reservations = new ArrayList<>();

    private FxCompiler(String source) {
        this.source = source;
        this.tokens = FxLexer.tokenize(source);
        // Object 0 means "no shader"
        objects.add(new byte[0]);
    }

    /**
     * Compiles a source.
     *
     * @param provider supplies the included files, which lie next to the effect or in the folder of the shaders
     * @param path     path of the effect
     *
     * @throws FxException if the source has errors or there is no compiler for its shaders
     */
    static FxEffect compile(ResourceProvider provider, String path, byte[] source) throws FxException {
        String folder = path.substring(0, path.lastIndexOf('/') + 1);
        String text = FxPreprocessor.process(new String(source, StandardCharsets.ISO_8859_1), path, name -> {
            String file = name.replace('\\', '/');
            byte[] bytes = provider.read(folder + file);
            if (bytes == null) {
                bytes = provider.read(FxEffectLoader.SHADER_FOLDER + file);
            }
            return bytes == null ? null : new String(bytes, StandardCharsets.ISO_8859_1);
        });

        if (HlslCompiler.canCompileEffects()) {
            try {
                return FxEffect.parse(HlslCompiler.compile(text, null, "fx_2_0"), path);
            } catch (FxException e) {
                // Newer compilers know effects only halfway, shader by shader may still work
            }
        }
        FxCompiler compiler = new FxCompiler(text);
        compiler.parse();
        return compiler.finish();
    }

    private FxEffect finish() throws FxException {
        for (Map.Entry<Request, Integer> request : requests.entrySet()) {
            objects.set(request.getValue(), compileShader(request.getKey(), request.getValue()));
        }
        return new FxEffect(parameters, techniques, objects);
    }

    // ---------
    // Tokens --
    // ---------

    private Token peek() {
        return peek(0);
    }

    private Token peek(int ahead) {
        return tokens.get(Math.min(position[0] + ahead, tokens.size() - 1));
    }

    private Token next() {
        Token token = peek();
        position[0]++;
        return token;
    }

    private boolean accept(String symbol) {
        if (!peek().is(symbol)) {
            return false;
        }
        position[0]++;
        return true;
    }

    private void expect(String symbol) throws FxException {
        if (!accept(symbol)) {
            throw fail("'%s' expected, found '%s'".formatted(symbol, peek().text()));
        }
    }

    private String expectName() throws FxException {
        if (peek().kind() != Kind.IDENTIFIER) {
            throw fail("a name is expected, found '%s'".formatted(peek().text()));
        }
        return next().text();
    }

    private FxException fail(String message) {
        return new FxException("line %d (after includes): %s".formatted(peek().line(), message));
    }

    /** Offset after the token read last. */
    private int lastEnd() {
        return tokens.get(position[0] - 1).end();
    }

    private void blankFrom(int begin) {
        blanks.add(new Range(begin, lastEnd()));
    }

    private void skipGroup(String open, String close) throws FxException {
        int depth = 0;
        do {
            if (peek().kind() == Kind.END) {
                throw fail("'%s' is never closed".formatted(open));
            }
            depth += peek().is(open) ? 1 : peek().is(close) ? -1 : 0;
            position[0]++;
        } while (depth > 0);
    }

    private void skipTo(String symbol) throws FxException {
        while (peek().kind() != Kind.END && !peek().is(symbol)) {
            position[0]++;
        }
        expect(symbol);
    }

    // ---------------
    // Declarations --
    // ---------------

    private void parse() throws FxException {
        while (peek().kind() != Kind.END) {
            String word = peek().text().toLowerCase(Locale.ROOT);
            if (word.equals("technique") || word.equals("technique9")) {
                parseTechnique();
            } else if (word.equals("struct")) {
                skipGroupAfterName();
            } else if (word.equals("typedef")) {
                skipTo(";");
            } else if (!accept(";")) {
                parseDeclaration();
            }
        }
    }

    private void skipGroupAfterName() throws FxException {
        position[0]++;
        if (peek().kind() == Kind.IDENTIFIER) {
            position[0]++;
        }
        skipGroup("{", "}");
        skipTo(";");
    }

    private void parseDeclaration() throws FxException {
        int begin = peek().begin();
        boolean isStatic = false;
        while (MODIFIERS.contains(peek().text())) {
            isStatic |= next().is("static");
        }
        Token type = peek();
        expectName();
        if (peek().kind() != Kind.IDENTIFIER) {
            throw fail("a name is expected after '%s'".formatted(type.text()));
        }
        if (peek(1).is("(")) {
            parseFunction(type);
            return;
        }
        if (type.is("stateblock")) {
            String name = next().text();
            List<StateAssignment> states = List.of();
            if (accept("=")) {
                accept("stateblock_state");
                states = parseStates();
            }
            expect(";");
            stateBlocks.put(name, states);
            blankFrom(begin);
            return;
        }

        boolean effectOnly = false;
        do {
            Parameter parameter = new Parameter();
            parameter.name = expectName();
            if (!setType(parameter, type.text())) {
                throw fail("type '%s' is not supported in an effect".formatted(type.text()));
            }
            if (accept("[")) {
                parameter.elements = (int) FxExpression.parse(tokens, position).evaluate(constants::get).data()[0];
                expect("]");
            }
            parseSemantics(parameter);
            if (peek().is("<")) {
                int annotations = peek().begin();
                parameter.annotations = parseAnnotations();
                blankFrom(annotations);
            }
            parseInitializer(parameter);
            if (!isStatic) {
                parameters.add(parameter);
                parameterNames.add(parameter.name);
            } else if (parameter.value != null && parameter.type.isNumeric()) {
                // Not a parameter, but other values may use it
                constants.put(parameter.name, valueOf(parameter));
            }
            effectOnly = parameter.type == Type.STRING || parameter.type == Type.VERTEX_SHADER
                    || parameter.type == Type.PIXEL_SHADER || parameter.type.isTexture();
        } while (accept(","));
        expect(";");
        if (effectOnly) {
            blankFrom(begin);
        }
    }

    private void parseFunction(Token type) throws FxException {
        Token name = next();
        int first = position[0] + 1;
        skipGroup("(", ")");
        int end = position[0] - 1;
        String semantic = accept(":") ? next().text() : "";
        functions.put(name.text(), new HlslFunction(type.begin(), name.begin(), first, end, semantic));
        if (!accept(";")) {
            skipGroup("{", "}");
        }
    }

    private void parseSemantics(Parameter parameter) throws FxException {
        while (peek().is(":")) {
            int colon = next().begin();
            if (accept("register")) {
                expect("(");
                String stage = "";
                if (peek(1).is(",")) {
                    stage = next().text();
                    position[0]++;
                }
                String register = next().text();
                expect(")");
                if (!stage.isEmpty()) {
                    reservations.add(new Reservation(new Range(colon, lastEnd()), stage, register));
                }
            } else {
                parameter.semantic = next().text();
                // vkd3d-shader leaves out variables with a semantic from the table of constants, because it takes
                // them for inputs of the shader. Only the effect needs the semantic anyway.
                blankFrom(colon);
            }
        }
    }

    private void parseInitializer(Parameter parameter) throws FxException {
        if (!peek().is("=")) {
            return;
        }
        int begin = next().begin();
        if (accept("sampler_state")) {
            parameter.samplerStates = List.of(parseStates());
            blankFrom(begin);
        } else if (peek().is("compile")) {
            parameter.value = new int[]{parseCompile()};
        } else if (peek().kind() == Kind.STRING) {
            parameter.value = new int[]{addString(next().text())};
        } else if (!accept("NULL")) {
            parseNumbers(parameter);
        }
    }

    private static boolean setType(Parameter parameter, String name) {
        Type object = OBJECT_TYPES.get(name.toLowerCase(Locale.ROOT));
        if (object != null) {
            parameter.type = object;
            parameter.shape = Shape.OBJECT;
            return true;
        }
        Matcher matcher = NUMERIC_TYPE.matcher(name);
        if (!matcher.matches()) {
            return false;
        }
        parameter.type = switch (matcher.group(1)) {
            case "int", "uint" -> Type.INT;
            case "bool" -> Type.BOOL;
            default -> Type.FLOAT;
        };
        int first = matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2));
        if (matcher.group(3) != null) {
            parameter.shape = Shape.MATRIX_COLUMNS;
            parameter.rows = first;
            parameter.columns = Integer.parseInt(matcher.group(3));
        } else {
            parameter.shape = matcher.group(2) == null ? Shape.SCALAR : Shape.VECTOR;
            parameter.rows = 1;
            parameter.columns = first;
        }
        return true;
    }

    private List<Parameter> parseAnnotations() throws FxException {
        List<Parameter> annotations = new ArrayList<>();
        if (!accept("<")) {
            return annotations;
        }
        while (!accept(">")) {
            Parameter annotation = new Parameter();
            String type = expectName();
            annotation.name = expectName();
            if (!setType(annotation, type)) {
                throw fail("type '%s' is not supported in an annotation".formatted(type));
            }
            expect("=");
            if (peek().kind() == Kind.STRING) {
                annotation.value = new int[]{addString(next().text())};
            } else {
                parseNumbers(annotation);
            }
            expect(";");
            annotations.add(annotation);
        }
        return annotations;
    }

    private int addString(String text) {
        objects.add((text + '\0').getBytes(StandardCharsets.ISO_8859_1));
        return objects.size() - 1;
    }

    private void parseNumbers(Parameter parameter) throws FxException {
        List<Float> components = new ArrayList<>();
        FxExpression.parse(tokens, position).flatten(constants::get, components);
        int[] words = new int[Math.toIntExact(parameter.numericWords())];
        for (int i = 0; i < words.length; i++) {
            float component = components.size() == 1 ? components.getFirst()
                    : i < components.size() ? components.get(i) : 0f;
            words[i] = wordOf(component, parameter.type == Type.FLOAT);
        }
        parameter.value = words;
    }

    /** The bits of a number. Colours use all 32 bits of an integer, which a float rounds up beyond the end. */
    private static int wordOf(float component, boolean isFloat) {
        return isFloat ? Float.floatToRawIntBits(component) : (int) Math.min((long) component, 0xFFFFFFFFL);
    }

    private static FxExpression.Value valueOf(Parameter parameter) {
        float[] data = new float[parameter.value.length];
        for (int i = 0; i < data.length; i++) {
            data[i] = parameter.type == Type.FLOAT ? Float.intBitsToFloat(parameter.value[i]) : parameter.value[i];
        }
        return new FxExpression.Value(parameter.rows, parameter.columns, data);
    }

    // -------------
    // Techniques --
    // -------------

    private void parseTechnique() throws FxException {
        int begin = next().begin();
        Technique technique = new Technique();
        if (peek().kind() == Kind.IDENTIFIER) {
            technique.name = next().text();
        }
        technique.annotations = parseAnnotations();
        expect("{");
        while (!accept("}")) {
            if (!peek().text().equalsIgnoreCase("pass")) {
                throw fail("'pass' expected, found '%s'".formatted(peek().text()));
            }
            position[0]++;
            Pass pass = new Pass();
            if (peek().kind() == Kind.IDENTIFIER) {
                pass.name = next().text();
            }
            pass.annotations = parseAnnotations();
            pass.states = parseStates();
            technique.passes.add(pass);
        }
        techniques.add(technique);
        blankFrom(begin);
    }

    /** Reads <code>{ State[index] = value; ... }</code>. */
    private List<StateAssignment> parseStates() throws FxException {
        List<StateAssignment> states = new ArrayList<>();
        expect("{");
        while (!accept("}")) {
            if (peek().kind() == Kind.END) {
                throw fail("a block of states is never closed");
            }
            if (peek().text().equalsIgnoreCase("StateBlock") && peek(1).is("=")) {
                position[0] += 2;
                parseStateBlock(states);
                continue;
            }
            StateAssignment state = parseState();
            // A second value for a state takes the place of the first
            int earlier = 0;
            while (earlier < states.size() && (states.get(earlier).state != state.state
                    || states.get(earlier).index != state.index)) {
                earlier++;
            }
            if (earlier < states.size()) {
                states.set(earlier, state);
            } else {
                states.add(state);
            }
        }
        return states;
    }

    /** The states of a block belong to the pass that names it. */
    private void parseStateBlock(List<StateAssignment> states) throws FxException {
        if (accept("stateblock_state")) {
            states.addAll(parseStates());
            accept(";");
            return;
        }
        boolean parenthesis = accept("(");
        String name = expectName();
        List<StateAssignment> block = stateBlocks.get(name);
        if (block == null) {
            throw fail("unknown block of states '%s'".formatted(name));
        }
        if (parenthesis) {
            expect(")");
        }
        expect(";");
        states.addAll(block);
    }

    private StateAssignment parseState() throws FxException {
        StateAssignment result = new StateAssignment();
        String name = expectName();
        result.state = FxState.find(name);
        if (result.state < 0) {
            throw fail("unknown state '%s'".formatted(name));
        }
        if (accept("[")) {
            result.index = (int) FxExpression.parse(tokens, position).evaluate(constants::get).data()[0];
            expect("]");
        }
        expect("=");
        Type shader = result.state == FxState.VERTEX_SHADER ? Type.VERTEX_SHADER
                : result.state == FxState.PIXEL_SHADER ? Type.PIXEL_SHADER : null;
        if (peek().is("compile")) {
            result.valueType = shader;
            result.words = new int[]{parseCompile()};
        } else if (accept("NULL")) {
            result.valueType = shader != null ? shader : Type.TEXTURE;
            result.words = new int[]{0};
        } else if (peek().is("<") && peek(2).is(">")) {
            // Texture = <BaseTexture>;
            position[0]++;
            reference(result, expectName());
            position[0]++;
        } else {
            parseStateValue(result, FxExpression.parse(tokens, position));
        }
        expect(";");
        return result;
    }

    private void reference(StateAssignment assignment, String parameter) {
        assignment.kind = ValueKind.PARAMETER;
        assignment.parameter = parameter;
        for (Parameter other : parameters) {
            if (other.name.equals(parameter)) {
                assignment.valueType = other.type;
            }
        }
    }

    /** The value of a state is a parameter, a constant, or an expression that is evaluated for every draw. */
    private void parseStateValue(StateAssignment assignment, FxExpression expression) throws FxException {
        String name = expression.singleName();
        if (name != null && parameterNames.contains(name)) {
            reference(assignment, name);
            return;
        }
        if (expression.readsAny(parameterNames)) {
            assignment.kind = ValueKind.SOURCE_EXPRESSION;
            assignment.valueType = Type.FLOAT;
            assignment.source = expression;
            return;
        }
        Map<String, Integer> known = namesOf(assignment.state);
        float[] value;
        try {
            value = expression.evaluate(word -> {
                Integer number = known.get(word.toUpperCase(Locale.ROOT));
                return number != null ? FxExpression.Value.scalar(number) : constants.get(word);
            }).data();
        } catch (FxException e) {
            throw fail("%s: %s".formatted(FxState.name(assignment.state), e.getMessage()));
        }
        boolean isFloat = FxState.isFloat(assignment.state);
        assignment.valueType = isFloat ? Type.FLOAT : Type.INT;
        assignment.words = new int[value.length];
        for (int i = 0; i < value.length; i++) {
            assignment.words[i] = wordOf(value[i], isFloat);
        }
    }

    private static Map<String, Integer> names(int first, String names) {
        Map<String, Integer> result = new HashMap<>();
        for (String name : names.split(" ")) {
            result.put(name, first++);
        }
        return result;
    }

    private static Map<String, Integer> namesOf(int state) {
        return switch (state) {
            case FxState.ZENABLE -> DEPTH;
            case FxState.FILL_MODE -> FILL;
            case FxState.SHADE_MODE -> SHADE;
            case FxState.SRC_BLEND, FxState.DEST_BLEND, FxState.SRC_BLEND_ALPHA, FxState.DEST_BLEND_ALPHA -> BLEND;
            case FxState.CULL_MODE -> CULL;
            case FxState.ZFUNC, FxState.ALPHA_FUNC, FxState.STENCIL_FUNC, FxState.CCW_STENCIL_FUNC -> COMPARE;
            // FogTableMode and FogVertexMode
            case 17, 50 -> FOG;
            case FxState.STENCIL_FAIL, FxState.STENCIL_ZFAIL, FxState.STENCIL_PASS, FxState.CCW_STENCIL_FAIL,
                 FxState.CCW_STENCIL_ZFAIL, FxState.CCW_STENCIL_PASS -> STENCIL;
            case FxState.DIFFUSE_MATERIAL_SOURCE, FxState.SPECULAR_MATERIAL_SOURCE, FxState.AMBIENT_MATERIAL_SOURCE,
                 FxState.EMISSIVE_MATERIAL_SOURCE -> MATERIAL;
            case FxState.VERTEX_BLEND -> VERTEX_BLEND;
            // ColorWriteEnable and those of the other render targets
            case FxState.COLOR_WRITE_ENABLE, 93, 94, 95 -> COLOR_WRITE;
            case FxState.BLEND_OP, FxState.BLEND_OP_ALPHA -> BLEND_OPERATIONS;
            case FxState.COLOR_OP, FxState.ALPHA_OP -> TEXTURE_OPERATIONS;
            case FxState.COLOR_ARG0, FxState.COLOR_ARG1, FxState.COLOR_ARG2, FxState.ALPHA_ARG0, FxState.ALPHA_ARG1,
                 FxState.ALPHA_ARG2, FxState.RESULT_ARG -> TEXTURE_ARGUMENTS;
            case FxState.TEX_COORD_INDEX -> COORDINATES;
            case FxState.TEXTURE_TRANSFORM_FLAGS -> TRANSFORM;
            case FxState.ADDRESS_U, FxState.ADDRESS_V, FxState.ADDRESS_W -> ADDRESS;
            case FxState.MAG_FILTER, FxState.MIN_FILTER, FxState.MIP_FILTER -> FILTER;
            default -> Map.of();
        };
    }

    // ----------
    // Shaders --
    // ----------

    /** Reads {@code compile vs_1_1 function(arguments)} and returns the number of the object the shader becomes. */
    private int parseCompile() throws FxException {
        position[0]++;
        String profile = expectName();
        String function = expectName();
        if (!profile.startsWith("vs") && !profile.startsWith("ps")) {
            throw fail("'%s' is not a profile of vertex or pixel shaders".formatted(profile));
        }
        expect("(");
        List<String> arguments = new ArrayList<>();
        int begin = peek().begin();
        int depth = 0;
        while (true) {
            Token token = peek();
            if (token.kind() == Kind.END) {
                throw fail("a compile statement is never closed");
            }
            position[0]++;
            if (depth == 0 && (token.is(",") || token.is(")"))) {
                String argument = source.substring(begin, token.begin()).strip();
                if (!argument.isEmpty()) {
                    arguments.add(argument);
                }
                if (token.is(")")) {
                    break;
                }
                begin = peek().begin();
            } else {
                depth += token.is("(") ? 1 : token.is(")") ? -1 : 0;
            }
        }
        return requests.computeIfAbsent(new Request(profile, function, arguments), request -> {
            objects.add(new byte[0]);
            return objects.size() - 1;
        });
    }

    private byte[] compileShader(Request request, int object) throws FxException {
        StringBuilder text = new StringBuilder(source);
        blanks.forEach(range -> blank(text, range));
        for (Reservation reservation : reservations) {
            blank(text, reservation.range);
            if (reservation.stage.equals(request.vertex() ? "vs" : "ps")) {
                // Shorter than the original with its stage, so nothing moves
                String register = ":register(%s)".formatted(reservation.register);
                text.replace(reservation.range.begin, reservation.range.begin + register.length(), register);
            }
        }
        String entry = request.function;
        if (!request.arguments.isEmpty()) {
            entry = "ue_entry_" + object;
            text.append(wrapperOf(request, entry));
        }
        // vkd3d-shader cannot create shader model 1. Model 2 runs the same functions, only more exactly. It needs the
        // branches of the higher ones for some functions.
        String stage = request.profile.substring(0, 2);
        List<String> profiles = request.profile.endsWith("_3_0") ? List.of(request.profile)
                : List.of(stage + "_2_0", stage + "_2_a", stage + "_3_0");
        FxException failure = null;
        for (String profile : profiles) {
            try {
                return HlslCompiler.compile(text.toString(), entry, profile);
            } catch (FxException e) {
                failure = failure == null ? e : failure;
            }
        }
        throw new FxException("%s %s: %s".formatted(request.profile, request.function, failure.getMessage()), failure);
    }

    private static void blank(StringBuilder text, Range range) {
        for (int i = range.begin; i < range.end; i++) {
            if (text.charAt(i) != '\n') {
                text.setCharAt(i, ' ');
            }
        }
    }

    /** A function that calls the one to compile with the arguments of the compile statement. */
    private String wrapperOf(Request request, String entry) throws FxException {
        HlslFunction function = functions.get(request.function);
        if (function == null) {
            throw new FxException("function '%s' does not exist".formatted(request.function));
        }
        List<String> inputs = new ArrayList<>();
        List<String> call = new ArrayList<>();
        int argument = 0;
        int index = function.firstParameter;
        while (index < function.endParameter) {
            int first = index;
            int depth = 0;
            String name = "";
            boolean named = false;
            while (index < function.endParameter && !(depth == 0 && tokens.get(index).is(","))) {
                Token token = tokens.get(index++);
                depth += token.is("(") ? 1 : token.is(")") ? -1 : 0;
                named |= token.is(":") || token.is("=") || token.is("[");
                if (!named && token.kind() == Kind.IDENTIFIER) {
                    name = token.text();
                }
            }
            if (tokens.get(first).is("uniform")) {
                if (argument >= request.arguments.size()) {
                    throw new FxException("'%s' gets too few arguments".formatted(request.function));
                }
                call.add(request.arguments.get(argument++));
            } else {
                inputs.add(source.substring(tokens.get(first).begin(), tokens.get(index - 1).end()));
                call.add(name);
            }
            index++;
        }
        return "\n%s %s(%s)%s { return %s(%s); }\n".formatted(
                source.substring(function.typeBegin, function.nameBegin).strip(), entry, String.join(", ", inputs),
                function.semantic.isEmpty() ? "" : " : " + function.semantic, request.function,
                String.join(", ", call));
    }
}
