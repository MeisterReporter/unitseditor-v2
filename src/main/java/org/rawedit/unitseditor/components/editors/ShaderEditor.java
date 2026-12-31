package org.rawedit.unitseditor.components.editors;

import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.rawedit.unitseditor.Instance;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Editor for the sources of shaders ({@code .fx}, {@code .fxh}, {@code .hlsl}, {@code .h}) with colours for HLSL and the
 * Direct3D 9 effect language. Ctrl and a click on an {@code #include} opens the included file.
 */
public class ShaderEditor extends TextEditor {

    private static final Set<String> KEYWORDS = Set.of(
            "break", "case", "compile", "compile_fragment", "const", "continue", "default", "discard", "do", "else",
            "extern", "false", "for", "if", "in", "inline", "inout", "out", "packoffset", "pass", "register", "return",
            "sampler_state", "shared", "static", "struct", "switch", "technique", "true", "typedef", "uniform",
            "volatile", "while", "row_major", "column_major", "nointerpolation", "asm", "asm_fragment", "decl", "null",
            "vertexshader", "pixelshader", "stateblock", "stateblock_state", "cbuffer", "tbuffer", "namespace");

    private static final Pattern TYPE = Pattern.compile(
            "(?:bool|int|uint|dword|half|float|double|min16float|min10float|min16int|min12int|min16uint)"
                    + "(?:[1-4](?:x[1-4])?)?"
                    + "|void|string|vector|matrix|texture(?:1D|2D|3D|CUBE)?|sampler(?:1D|2D|3D|CUBE)?"
                    + "|SamplerState|SamplerComparisonState|Texture(?:1D|2D|3D|Cube)(?:Array|MS)?|Buffer");

    private static final Pattern TOKENS = Pattern.compile(
            "(?<comment>//[^\\n]*|/\\*.*?(?:\\*/|\\z))"
                    + "|(?<string>\"(?:\\\\.|[^\"\\\\\\n])*+\"?)"
                    + "|(?<preprocessor>(?<=^|\\n)[ \\t]*#[ \\t]*\\w+)"
                    + "|(?<include><[\\w./\\\\]+\\.\\w+>)"
                    + "|(?<semantic>(?<=:)\\s*[A-Z][A-Z_]*\\d*\\b(?!\\s*\\())"
                    + "|(?<number>\\b0[xX][0-9a-fA-F]+[uUlL]*\\b|(?:\\b\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?[fFhHuUlL]?)"
                    + "|(?<word>[A-Za-z_]\\w*)(?<call>[ \\t]*\\()?",
            Pattern.DOTALL);

    private static final Pattern INCLUDE = Pattern.compile("^\\s*#\\s*include\\s*[\"<]([^\">]+)[\">]");

    public ShaderEditor() {
        codeArea.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.isShortcutDown() && event.getButton() == MouseButton.PRIMARY) {
                openInclude(codeArea.getParagraph(codeArea.getCurrentParagraph()).getText());
            }
        });
    }

    /**
     * Opens the file of an {@code #include} line, whatever the case of its name.
     */
    private void openInclude(String line) {
        Matcher matcher = INCLUDE.matcher(line);
        if (getCurrentFile() == null || !matcher.find()) {
            return;
        }
        File target = getCurrentFile().getAbsoluteFile().getParentFile();
        for (String segment : matcher.group(1).split("[/\\\\]+")) {
            target = segment.equals("..") ? target.getParentFile() : segment.equals(".") ? target
                    : child(target, segment);
            if (target == null) {
                return;
            }
        }
        if (target.isFile()) {
            Instance.openEditor(target, -1, -1);
        }
    }

    private static File child(File folder, String name) {
        File[] matches = folder.listFiles((parent, child) -> child.equalsIgnoreCase(name));
        return matches == null || matches.length == 0 ? null : matches[0];
    }

    @Override
    protected StyleSpans<Collection<String>> highlight(String text) {
        return styles(text);
    }

    static StyleSpans<Collection<String>> styles(String text) {
        StyleSpansBuilder<Collection<String>> builder = new StyleSpansBuilder<>();
        Matcher matcher = TOKENS.matcher(text);
        int position = 0;
        while (matcher.find()) {
            String style = style(matcher);
            if (style == null) {
                continue;
            }
            int end = matcher.group("word") != null ? matcher.end("word") : matcher.end();
            builder.add(List.of(), matcher.start() - position);
            builder.add(List.of(style), end - matcher.start());
            position = end;
        }
        builder.add(List.of(), text.length() - position);
        return builder.create();
    }

    private static String style(Matcher matcher) {
        for (String group : new String[]{"comment", "string", "preprocessor", "semantic", "number"}) {
            if (matcher.group(group) != null) {
                return group;
            }
        }
        if (matcher.group("include") != null) {
            return "string";
        }
        String word = matcher.group("word");
        // The effect language ignores the case of its keywords ("Technique", "VertexShader")
        if (KEYWORDS.contains(word.toLowerCase(Locale.ROOT))) {
            return "keyword";
        }
        if (TYPE.matcher(word).matches()) {
            return "type";
        }
        return matcher.group("call") != null ? "function" : null;
    }
}
