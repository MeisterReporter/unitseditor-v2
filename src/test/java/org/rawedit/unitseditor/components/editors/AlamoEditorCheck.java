package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.CurveEditor;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.function.Predicate;

/**
 * Uses the Alamo editors like a user would, saves the result and reads it again. Needs a display, so it is started by
 * hand and is not a unit test.
 * <p>
 * Arguments: mod folder, output folder, a model, a particle system, an animation.
 */
public class AlamoEditorCheck extends Application {

    private interface Step {
        void run() throws Exception;
    }

    private static List<String> arguments;

    private final Queue<Step> steps = new ArrayDeque<>();
    private Stage stage;
    private Editor editor;
    private byte[] original;
    private File output;

    public static void main(String[] args) {
        arguments = List.of(args);
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        Instance.project = new Project(arguments.get(0), "Test", GameType.FoC);
        checkModel(new File(arguments.get(2)));
        checkParticles(new File(arguments.get(3)));
        checkAnimation(new File(arguments.get(4)));
        next();
    }

    private void next() {
        Step step = steps.poll();
        if (step == null) {
            System.out.println("CHECK all passed");
            Platform.exit();
            System.exit(0);
        }
        try {
            step.run();
        } catch (Throwable e) {
            System.out.println("CHECK error: " + e);
            e.printStackTrace(System.out);
            System.exit(1);
        }
        PauseTransition pause = new PauseTransition(Duration.millis(400));
        pause.setOnFinished(event -> next());
        pause.play();
    }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
        System.out.println("CHECK ok: " + what);
    }

    private void open(Editor editor, File file) {
        steps.add(() -> {
            this.editor = editor;
            original = Files.readAllBytes(file.toPath());
            output = new File(arguments.get(1), file.getName());
            Files.createDirectories(output.getParentFile().toPath());
            Files.deleteIfExists(output.toPath());
            Scene scene = new Scene((Parent) editor.getNode(), 1500, 850);
            scene.getStylesheets().add("/org/rawedit/unitseditor/assets/css/islands-dark.css");
            stage.setScene(scene);
            stage.show();
            editor.loadFile(file);
            check(editor.getCurrentFile().equals(file), "file is known at once");
        });
        for (int i = 0; i < 4; i++) steps.add(() -> {
        });
    }

    /**
     * Saves, undoes everything and saves again, which has to give the original file.
     */
    private void saveAndUndo(Step checkSaved) {
        steps.add(() -> {
            check(editor.hasUnsavedChanges(), "has unsaved changes");
            editor.saveAs(output);
            check(!editor.hasUnsavedChanges(), "nothing unsaved after saving");
            check(editor.getCurrentFile().equals(output), "goes on with the new file");
            checkSaved.run();
        });
        steps.add(() -> {
            Button undo = undoButton();
            for (int i = 0; i < 100 && !undo.isDisabled(); i++) undo.fire();
            check(editor.hasUnsavedChanges(), "undo after saving counts as a change");
            editor.save();
            check(Arrays.equals(original, Files.readAllBytes(output.toPath())), "undo gives the original file");
            editor.dispose();
        });
    }

    private void checkModel(File file) {
        open(new AlamoObjectViewer(), file);
        steps.add(() -> {
            select("Busted_03");
            field("Name").setText("Renamed");
            commit(field("Name"));
        });
        steps.add(() -> {
            combo("Shader").getSelectionModel().select("MeshGloss.fx");
            field("BaseTexture").setText("w_test.tga");
            commit(field("BaseTexture"));
        });
        steps.add(() -> {
            // Toggle wireframe and bones
            toggles().get(0).fire();
            toggles().get(2).fire();
        });
        steps.add(() -> {
            select("p_debris01");
            button("Add a proxy to the selected bone").fire();
        });
        steps.add(() -> {
            field("Name").setText("p_check");
            commit(field("Name"));
        });
        saveAndUndo(() -> {
            AlamoObjectFile saved = new AlamoParser().parseModel(Files.readAllBytes(output.toPath()));
            check(saved.getMeshChunks().getFirst().getName().equals("Renamed"), "mesh name saved");
            check(saved.getMeshChunks().getFirst().getMeshes().getFirst().getMaterialInfo().getShaderName()
                    .equals("MeshGloss.fx"), "shader saved");
            check(saved.getProxies().getLast().getName().equals("p_check"), "proxy saved");
        });
    }

    private void checkParticles(File file) {
        open(new AlamoParticleEditor(), file);
        steps.add(() -> {
            field("Particles per second").setText("55");
            commit(field("Particles per second"));
            combo("Shape").getSelectionModel().select("Sphere");
        });
        steps.add(() -> {
            field("Radius").setText("12,5");
            commit(field("Radius"));
        });
        steps.add(() -> {
            // A double click adds a point to the curve
            CurveEditor curve = (CurveEditor) find(node -> node instanceof CurveEditor);
            Node plot = curve.getChildren().getLast();
            int before = curve.getPoints().size();
            click(plot, 700, 50, 1);
            click(plot, 700, 50, 2);
            check(curve.getPoints().size() == before + 1, "double click adds a point");
        });
        steps.add(() -> button("Duplicate emitter").fire());
        steps.add(() -> button("Add emitter").fire());
        steps.add(() -> combo("At death").getSelectionModel().select(1));
        saveAndUndo(() -> {
            ParticleFile before = new AlamoParser().parseParticle(original);
            ParticleFile saved = new AlamoParser().parseParticle(Files.readAllBytes(output.toPath()));
            check(saved.getEmitterCount() == before.getEmitterCount() + 2, "two more emitters");
            check(saved.getEmitters().getFirst().getProperties().getNumParticlesPerSecond() == 55, "rate saved");
            check(saved.getEmitters().getFirst().getPropertyGroups().getPosition().toString().contains("12.5"),
                    "shape saved");
            check(saved.getEmitters().getLast().getConnections().getDeathEmitterIndex() == 0, "connection saved");
            check(saved.getEmitters().getFirst().getTracks().getRed().getKeyframes().size()
                    == before.getEmitters().getFirst().getTracks().getRed().getKeyframes().size() + 1, "key saved");
        });
    }

    private void checkAnimation(File file) {
        open(new AlamoAnimationEditor(), file);
        steps.add(() -> {
            field("Frames per second").setText("24");
            commit(field("Frames per second"));
            button("Pause").fire();
            button("To the first frame").fire();
            select("B_Head");
        });
        steps.add(() -> {
            field("Position").setText("33");
            commit(field("Position"));
        });
        saveAndUndo(() -> {
            AlamoAnimation saved = AlamoAnimationParser.parse(Files.readAllBytes(output.toPath()));
            check(saved.getFramesPerSecond() == 24, "frame rate saved");
            check(Math.abs(saved.getTracks().stream().filter(track -> track.getBoneName().equals("B_Head"))
                    .findFirst().orElseThrow().getTranslation().get(0)[0] - 33) < 0.01, "position saved");
        });
    }

    // -----------
    // Controls --
    // -----------

    private Node find(Predicate<Node> predicate) {
        return editor.getNode().lookupAll("*").stream().filter(predicate).findFirst().orElseThrow();
    }

    /**
     * The control in the row with the given label.
     */
    private Node control(String label) {
        Label text = (Label) find(node -> node instanceof Label l && node.getParent() instanceof GridPane
                && l.getText().equals(label));
        Node control = text.getLabelFor();
        return control instanceof ComboBox || control instanceof TextField ? control
                : ((Parent) control).getChildrenUnmodifiable().getFirst();
    }

    private TextField field(String label) {
        return (TextField) control(label);
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> combo(String label) {
        return (ComboBox<String>) control(label);
    }

    private static void commit(TextField field) {
        field.fireEvent(new ActionEvent());
    }

    private Button button(String tooltip) {
        return (Button) find(node -> node instanceof Button b && tooltip.equals(b.getAccessibleText())
                || node instanceof Button c && c.getTooltip() != null && tooltip.equals(c.getTooltip().getText()));
    }

    private Button undoButton() {
        return button("Undo (Ctrl+Z)");
    }

    private List<ToggleButton> toggles() {
        return editor.getNode().lookupAll(".tool-bar").stream().flatMap(bar -> bar.lookupAll(".toggle-button").stream())
                .filter(ButtonBase.class::isInstance).map(ToggleButton.class::cast).toList();
    }

    private static void click(Node node, double x, double y, int count) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            node.fireEvent(new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, count, false, false, false, false,
                    type == MouseEvent.MOUSE_PRESSED, false, false, true, false, true, null));
        }
    }

    @SuppressWarnings("unchecked")
    private void select(String text) {
        for (Node node : editor.getNode().lookupAll(".tree-view")) {
            TreeView<Object> tree = (TreeView<Object>) node;
            tree.getSelectionModel().select(findItem(tree.getRoot(), text));
        }
        for (Node node : editor.getNode().lookupAll(".list-view")) {
            ListView<Object> view = (ListView<Object>) node;
            view.getItems().stream().filter(element -> element.toString().contains(text)).findFirst()
                    .ifPresent(view.getSelectionModel()::select);
        }
    }

    private static TreeItem<Object> findItem(TreeItem<Object> item, String text) {
        if (item.getValue().toString().contains(text)) {
            for (TreeItem<Object> parent = item.getParent(); parent != null; parent = parent.getParent()) {
                parent.setExpanded(true);
            }
            return item;
        }
        for (TreeItem<Object> child : item.getChildren()) {
            TreeItem<Object> found = findItem(child, text);
            if (found != null) return found;
        }
        return null;
    }
}
