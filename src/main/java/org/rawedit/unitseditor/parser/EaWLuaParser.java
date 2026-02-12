package org.rawedit.unitseditor.parser;

import org.antlr.lua.LuaLexer;
import org.antlr.lua.LuaParser;
import org.antlr.lua.LuaParserBaseListener;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.ParseTreeWalker;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.docs.core.TypeMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EaWLuaParser {

    private static final Logger log = Logger.getClientInstance();

    private final TypeMapper typeMapper = new TypeMapper("org/rawedit/unitseditor/mappings/lua-type-mapping.xml");

    /**
     * Current scope for variable types In production: Use Scope tree for nested scopes
     */
    private final Map<String, String> variableTypes = new HashMap<>();

    private final StringBuilder debugOutput = new StringBuilder();

    /**
     * Parse LUA code and infer types
     *
     * @param luaCode The LUA source code
     *
     * @throws ParseCancellationException if parsing fails
     */
    public void parse(String luaCode) throws ParseCancellationException {
        debugOutput.setLength(0);

        // Step 1: Create ANTLR lexer and parser
        CharStream input = CharStreams.fromString(luaCode);
        LuaLexer lexer = new LuaLexer(input);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        LuaParser parser = new LuaParser(tokens);
        parser.addErrorListener(ThrowingErrorListener.INSTANCE);

        // Step 2: Parse to AST
        ParseTree tree = parser.chunk(); // 'chunk' is root rule in LUA grammar

        // Step 3: Walk the tree with custom listener
        ParseTreeWalker walker = new ParseTreeWalker();
        TypeInferenceListener listener = new TypeInferenceListener(this);
        walker.walk(listener, tree);
    }

    /**
     * Looks up the types of each call in the chained expression, to form a generalized type expression.
     * <p>
     * It might look something like this: GameObject.Get_Bone_Position
     *
     * @param expression The expression to generalize
     *
     * @return Generalized expression with inferred types
     */
    public String generalizeExpression(String expression) {
        if (expression.contains(".")) {
            String[] parts = expression.split("[.:]");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                if (i == parts.length - 1) {
                    sb.append(part.replaceAll("\\(.*", ""));
                } else {
                    String type = inferExpressionType(part);
                    if (type == null) return expression; // Cannot generalize
                    sb.append(type).append(expression.charAt(expression.indexOf(part) + part.length()));
                }
            }
            return sb.toString();
        }

        return expression;
    }

    /**
     * Record a variable assignment with type inference
     *
     * @param varName    Variable name
     * @param expression Right-hand side expression
     * @param line       Line number
     */
    private void recordAssignment(String varName, String expression, int line) {
        // Try to infer type from expression
        String type = inferExpressionType(expression);

        if (type != null) {
            variableTypes.put(varName, type);
            debugOutput.append("Line ").append(line)
                    .append(": Inferred ").append(varName)
                    .append(" = ").append(type)
                    .append(System.lineSeparator());
        }
    }

    /**
     * Infer type of an expression
     *
     * @param expression Expression string
     *
     * @return Inferred type or null
     */
    private String inferExpressionType(String expression) {
        // Remove leading/trailing whitespace
        expression = expression.trim();

        // Handle chained calls: Find_First_Object(...).Get_Bone_Position(...)
        // Split by the last dot to get the method being called
        int lastDotIndex = expression.lastIndexOf('.');
        if (lastDotIndex > 0) {
            String previousCall = expression.substring(0, lastDotIndex);
            String methodName = expression.substring(lastDotIndex + 1);
            methodName = methodName.replaceAll("\\(.*", ""); // Remove arguments

            // Recursively infer the type of the previous expression
            String previousType = inferExpressionType(previousCall);

            if (previousType != null) {
                Map<String, String> methods = typeMapper.getMethodTypes(previousType);
                if (methods != null && methods.containsKey(methodName)) {
                    return methods.get(methodName);
                }
            }

            return null;
        }

        // Pattern: functionName(...)
        Pattern pattern = Pattern.compile("([A-Za-z_][A-Za-z0-9_]*)\\s*\\(");
        Matcher matcher = pattern.matcher(expression);

        if (matcher.find()) {
            String funcName = matcher.group(1);
            return typeMapper.getFunctionReturnType(funcName);
        }

        // if not a function it might be a variable
        return variableTypes.get(expression);
    }


    private String inferIterableElementType(String expression) {
        if (expression.startsWith("pairs(") && expression.endsWith(")")) {
            expression = expression.substring(6, expression.length() - 1);
        }
        String type = variableTypes.get(expression);
        if (type != null && type.endsWith("[]")) {
            return type.substring(0, type.length() - 2);
        }
        return type;
    }

    // ---------
    // Getter --
    // ---------

    public int getVariableTypesCount() {
        return variableTypes.size();
    }

    public String getDebugOutput() {
        return debugOutput.toString();
    }

    // ==============
    // Inner Class ==
    // ==============

    /**
     * ANTLR4 Listener for walking the parse tree
     */
    private static class TypeInferenceListener extends LuaParserBaseListener {
        private final EaWLuaParser engine;

        public TypeInferenceListener(EaWLuaParser engine) {
            this.engine = engine;
        }

        @Override
        public void enterStat(LuaParser.StatContext ctx) {
            String statText = ctx.getText();
            // Check for assignment: varName = expression
            if (ctx.varlist() != null && ctx.explist() != null) {
                String varName = ctx.varlist().getText();
                String expression = ctx.explist().getText();
                int line = ctx.getStart().getLine();

                engine.recordAssignment(varName, expression, line);
            }

            // Check for for-in loop: for namelist in explist do block end
            if (statText.startsWith("for") && statText.contains("in") && statText.contains("do")) {
                // Extract variables between "for" and "in"
                int forIdx = statText.indexOf("for");
                int inIdx = statText.indexOf("in");
                String namelistText = statText.substring(forIdx + 3, inIdx).trim();

                // Extract expression between "in" and "do"
                int doIdx = statText.indexOf("do");
                String explistText = statText.substring(inIdx + 2, doIdx).trim();

                // Infer element type
                String elementType = engine.inferIterableElementType(explistText);

                if (elementType != null) {
                    // Assign type to each loop variable
                    String[] vars = namelistText.split(",");
                    for (String var : vars) {
                        var = var.trim();
                        if (!var.equals("_")) {
                            engine.variableTypes.put(var, elementType);
                            int line = ctx.getStart().getLine();
                            engine.debugOutput
                                    .append("Line ").append(line)
                                    .append(": Inferred ")
                                    .append(var).append(" = ").append(elementType)
                                    .append(" (from for-in loop)").append(System.lineSeparator());
                        }
                    }
                }
            }
        }

        @Override
        public void enterFunctioncall(LuaParser.FunctioncallContext ctx) {
            String fullCall = ctx.getText();
            int line = ctx.getStart().getLine();

            // Parse obj.method pattern
            if (fullCall.contains(".")) {
                String[] parts = fullCall.split("\\.");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i];
                    if (i == parts.length - 1) {
                        sb.append(part.replaceAll("\\(.*", ""));
                    } else {
                        String type = engine.inferExpressionType(part);
                        // Instantly drop the call if any part is unresolvable
                        if (type == null) return;
                        sb.append(type).append(".");
                    }
                }
                engine.debugOutput
                        .append("Line ").append(line)
                        .append(": Method call resolved to: ")
                        .append(sb)
                        .append(System.lineSeparator());
            }
        }
    }
}
