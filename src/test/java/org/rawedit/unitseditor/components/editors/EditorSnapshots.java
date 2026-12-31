package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.rawedit.unitseditor.editor.Editor;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Manual helper to check the look of the editors: opens files one after another and saves a picture of each editor.
 * <p>
 * Every argument has the form {@code Editor|file|picture.png[|action]}; the actions are listed in {@link #act}. Start it
 * with a separate {@code user.home} and on a private display.
 */
public class EditorSnapshots extends Application {

    private static final Map<String, Supplier<Editor>> EDITORS = Map.of(
            "texture", TextureEditor::new, "audio", AudioEditor::new, "movie", MoviePlayer::new,
            "camera", CameraPathEditor::new, "hex", HexViewer::new, "text", TextEditor::new,
            "shader", ShaderEditor::new, "dat", DATEditor::new, "mtd", MTDEditor::new);

    private final Deque<String> jobs = new ArrayDeque<>();
    private Stage stage;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        jobs.addAll(getParameters().getRaw());
        next();
    }

    private void next() {
        if (jobs.isEmpty()) {
            Platform.exit();
            return;
        }
        String[] job = jobs.pop().split("\\|");
        Editor editor = EDITORS.get(job[0]).get();
        long started = System.nanoTime();
        editor.loadFile(new File(job[1]));
        BorderPane root = new BorderPane(editor.getNode());
        HBox bottom = new HBox(12, editor.bottomBarItems());
        bottom.setStyle("-fx-padding: 4px 12px; -fx-background-color: -color-panel-gray;");
        root.setBottom(bottom);
        Scene scene = new Scene(root, 1280, 780);
        scene.getStylesheets().add(getClass().getResource(
                "/org/rawedit/unitseditor/assets/css/islands-dark.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        System.out.printf("%s created after %d ms%n", job[0], (System.nanoTime() - started) / 1_000_000);
        pause(3000, () -> {
            if (job.length > 3) {
                try {
                    act(editor, job[3]);
                } catch (RuntimeException e) {
                    System.out.println("Action failed: " + e);
                }
            }
            pause(1500, () -> {
                try {
                    ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", new File(job[2]));
                } catch (Exception e) {
                    e.printStackTrace();
                }
                System.out.println(job[2] + " unsaved: " + editor.hasUnsavedChanges());
                editor.dispose();
                next();
            });
        });
    }

    private static void pause(int milliseconds, Runnable next) {
        PauseTransition pause = new PauseTransition(Duration.millis(milliseconds));
        pause.setOnFinished(event -> next.run());
        pause.play();
    }

    private static void act(Editor editor, String action) {
        String[] parts = action.split("=", 2);
        Node node = editor.getNode();
        switch (parts[0]) {
            case "goto" -> editor.gotoDestination(org.rawedit.unitseditor.editor.EditorDestination.of(
                    parts[1].matches("\\d+") ? new Integer[]{Integer.parseInt(parts[1])} : parts[1]));
            case "seek" -> ((MoviePlayer) editor).seek(Double.parseDouble(parts[1]));
            case "find" -> {
                TextEditor text = (TextEditor) editor;
                text.getFindBar().open(true);
                ((javafx.scene.control.TextField) text.getFindBar().getChildren().getFirst()).setText(parts[1]);
            }
            case "import" -> ((MTDEditor) editor).importImages(List.of(new File(parts[1])));
            case "drag" -> {
                // Drags over the middle of the control with the given style class or type
                Node target = node.lookup(parts[1]);
                for (var type : List.of(javafx.scene.input.MouseEvent.MOUSE_PRESSED,
                        javafx.scene.input.MouseEvent.MOUSE_DRAGGED, javafx.scene.input.MouseEvent.MOUSE_RELEASED)) {
                    double x = target.getLayoutBounds().getWidth()
                            * (type == javafx.scene.input.MouseEvent.MOUSE_PRESSED ? 0.25 : 0.6);
                    target.fireEvent(new javafx.scene.input.MouseEvent(type, x, 50, x, 50,
                            javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                            true, false, false, true, false, false, null));
                }
            }
            case "press" -> node.lookupAll(".button").stream()
                    .map(button -> (javafx.scene.control.Button) button)
                    .filter(button -> button.getText() != null && button.getText().startsWith(parts[1])
                            || button.getTooltip() != null && button.getTooltip().getText().startsWith(parts[1]))
                    .findFirst().orElseThrow().fire();
            default -> throw new IllegalArgumentException(action);
        }
    }
}
