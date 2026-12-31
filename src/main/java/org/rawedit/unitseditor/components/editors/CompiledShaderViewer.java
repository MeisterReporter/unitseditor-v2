package org.rawedit.unitseditor.components.editors;

import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.FindBar;
import org.rawedit.unitseditor.components.editors.common.HexView;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect;
import org.rawedit.unitseditor.petroglyph.files.fx.FxException;
import org.rawedit.unitseditor.petroglyph.files.fx.FxProgram;
import org.rawedit.unitseditor.petroglyph.files.fx.FxState;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Shows what a compiled effect ({@code .fxo}) contains: its parameters with their defaults, the techniques with their
 * states, and the shaders in the form the 3D view uses. It cannot be changed, that needs its source.
 */
public class CompiledShaderViewer extends AssetEditor<CompiledShaderViewer.Content> {

    /** A file and its description. */
    protected record Content(byte[] bytes, FxEffect effect, String text) {
    }

    private final CodeArea area = new CodeArea();
    private final HexView bytes = new HexView();
    private final FindBar findBar;
    private final Label parametersValue;
    private final Label techniquesValue;
    private final Label sizeValue;

    public CompiledShaderViewer() {
        super("asset_editors", false);
        area.setEditable(false);
        area.getStyleClass().add("code-area");
        area.setParagraphGraphicFactory(LineNumberFactory.get(area));
        AnchorPane code = new AnchorPane();
        VirtualizedScrollPane<CodeArea> scroll = new VirtualizedScrollPane<>(area);
        AnchorPane.setTopAnchor(scroll, 0.0);
        AnchorPane.setBottomAnchor(scroll, 0.0);
        AnchorPane.setLeftAnchor(scroll, 0.0);
        AnchorPane.setRightAnchor(scroll, 0.0);
        code.getChildren().add(scroll);
        findBar = FindBar.installAbove(code, area);
        bytes.setVisible(false);
        content.getChildren().addAll(code, bytes);

        ToggleGroup views = new ToggleGroup();
        ToggleButton codeButton = EditorUi.textToggle(text("fxo.content"), text("fxo.content"));
        ToggleButton bytesButton = EditorUi.textToggle(text("fxo.bytes"), text("fxo.bytes"));
        codeButton.setToggleGroup(views);
        bytesButton.setToggleGroup(views);
        codeButton.setSelected(true);
        views.selectedToggleProperty().addListener((obs, old, view) -> {
            if (view == null) {
                old.setSelected(true);
                return;
            }
            code.setVisible(view == codeButton);
            bytes.setVisible(view == bytesButton);
        });
        toolbar.getChildren().addAll(codeButton, bytesButton);

        GridPane info = EditorUi.fields();
        parametersValue = EditorUi.addValue(info, text("fxo.parameters"));
        techniquesValue = EditorUi.addValue(info, text("fxo.techniques"));
        sizeValue = EditorUi.addValue(info, text("common.file_size"));
        VBox section = EditorUi.section(text("common.info"), info, EditorUi.hint(text("fxo.hint")),
                EditorUi.actionButton("editor/text", text("fxo.open_source"), this::openSource));
        section.getStyleClass().add("last");
        sidePanel.getChildren().add(section);
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                find(false);
                event.consume();
            }
        });
        finishLayout();
    }

    @Override
    public boolean canFind(boolean replace) {
        return !replace;
    }

    @Override
    public void find(boolean replace) {
        if (area.getParent() != null) findBar.open(false);
    }

    @Override
    protected Content read(byte[] data, String fileName) throws FxException {
        FxEffect effect = FxEffect.parse(data, fileName);
        return new Content(data, effect, describe(effect));
    }

    @Override
    protected void show(Content data) {
        area.replaceText(data.text);
        area.setStyleSpans(0, ShaderEditor.styles(data.text));
        area.getUndoManager().forgetHistory();
        area.moveTo(0);
        area.requestFollowCaret();
        bytes.setData(data.bytes);
        parametersValue.setText(String.valueOf(data.effect.getParameters().size()));
        techniquesValue.setText(data.effect.getTechniques().stream().map(t -> t.name).collect(Collectors.joining(", ")));
        techniquesValue.setWrapText(true);
        sizeValue.setText(EditorUi.formatSize(data.bytes.length));
    }

    @Override
    protected byte[] write() {
        throw new UnsupportedOperationException();
    }

    /** The source with the same name, if the mod or the game has it. */
    private void openSource() {
        ResourceIndex resources = Instance.getResources();
        String name = baseName().toLowerCase() + ".fx";
        ResourceLocation source = resources == null ? null : resources.all().stream()
                .filter(l -> l.fileName().toLowerCase().equals(name)).findFirst().orElse(null);
        if (source == null) setStatus(text("fxo.no_source", baseName() + ".fx"));
        else Instance.openEditor(ResourceCache.fileOf(source), -1, -1);
    }

    // --------------
    // Description --
    // --------------

    static String describe(FxEffect effect) {
        StringBuilder b = new StringBuilder();
        for (FxEffect.Parameter parameter : effect.getParameters()) {
            b.append(type(parameter)).append(' ').append(parameter.name);
            if (parameter.elements > 0) b.append('[').append(parameter.elements).append(']');
            if (!parameter.semantic.isEmpty()) b.append(" : ").append(parameter.semantic);
            String annotations = annotations(effect, parameter.annotations);
            if (!annotations.isEmpty()) b.append(' ').append(annotations);
            if (parameter.type.isNumeric() && parameter.value != null && parameter.value.length <= 16) {
                b.append(" = ").append(value(parameter));
            }
            b.append(";\n");
            for (List<FxEffect.StateAssignment> states : parameter.samplerStates) states(b, effect, states, "    ");
        }
        for (FxEffect.Technique technique : effect.getTechniques()) {
            b.append("\ntechnique ").append(technique.name);
            String annotations = annotations(effect, technique.annotations);
            if (!annotations.isEmpty()) b.append(' ').append(annotations);
            b.append("\n{\n");
            for (FxEffect.Pass pass : technique.passes) {
                b.append("    pass ").append(pass.name).append("\n    {\n");
                states(b, effect, pass.states, "        ");
                b.append("    }\n");
            }
            b.append("}\n");
        }
        for (FxEffect.Technique technique : effect.getTechniques()) {
            try {
                for (FxProgram.PassProgram pass : FxProgram.buildTechnique(effect, technique, false)) {
                    String name = technique.name + " / " + pass.getName();
                    b.append("\n// ---- ").append(name).append(": vertex shader as GLSL ----\n")
                            .append(pass.getVertexSource().strip()).append('\n');
                    b.append("\n// ---- ").append(name).append(": pixel shader as GLSL ----\n")
                            .append(pass.getPixelSource().strip()).append('\n');
                }
            } catch (FxException e) {
                b.append("\n// ").append(technique.name).append(": ").append(e.getMessage()).append('\n');
            }
        }
        return b.toString();
    }

    private static String type(FxEffect.Parameter parameter) {
        String name = parameter.type.name().toLowerCase();
        if (!parameter.type.isNumeric()) return name;
        return switch (parameter.shape) {
            case SCALAR -> name;
            case VECTOR -> name + Math.max(parameter.columns, 1);
            default -> parameter.rows > 0 ? name + parameter.rows + "x" + parameter.columns : name;
        };
    }

    private static String value(FxEffect.Parameter parameter) {
        String values = IntStream.of(parameter.value).mapToObj(word -> parameter.type == FxEffect.Type.FLOAT
                ? number(Float.intBitsToFloat(word)) : parameter.type == FxEffect.Type.BOOL
                ? String.valueOf(word != 0) : String.valueOf(word)).collect(Collectors.joining(", "));
        return parameter.value.length == 1 ? values : "{ " + values + " }";
    }

    private static String number(float value) {
        return value == Math.rint(value) && Math.abs(value) < 1e6 ? (int) value + ".0" : String.valueOf(value);
    }

    private static String annotations(FxEffect effect, List<FxEffect.Parameter> annotations) {
        if (annotations.isEmpty()) return "";
        return annotations.stream().map(a -> a.type.name().toLowerCase() + " " + a.name + " = "
                + (a.type == FxEffect.Type.STRING ? '"' + effect.getStringAnnotation(annotations, a.name) + '"'
                : a.value == null ? "?" : value(a)) + ";").collect(Collectors.joining(" ", "<", ">"));
    }

    private static void states(StringBuilder b, FxEffect effect, List<FxEffect.StateAssignment> states, String indent) {
        for (FxEffect.StateAssignment state : states) {
            b.append(indent).append(FxState.name(state.state));
            if (state.index > 0) b.append('[').append(state.index).append(']');
            b.append(" = ").append(switch (state.kind) {
                case CONSTANT -> state.state == FxState.VERTEX_SHADER || state.state == FxState.PIXEL_SHADER
                        ? "compiled" : IntStream.of(state.words).mapToObj(word -> FxState.isFloat(state.state)
                        ? number(Float.intBitsToFloat(word)) : String.valueOf(word)).collect(Collectors.joining(", "));
                case SHADER_CODE -> "compiled";
                default -> state.parameter != null ? state.parameter : "expression";
            }).append(";\n");
        }
    }
}
