package org.rawedit.unitseditor.components.editors;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

/**
 * Opens an Alamo file in its editor, selects elements one after the other and saves a picture of each. Not a test, but
 * a way to look at the editors without the rest of the program.
 * <p>
 * Arguments: mod folder, file, output folder, then the texts of the elements to select.
 */
public class AlamoEditorSnapshots extends Application {

    private static List<String> arguments;

    public static void main(String[] args) {
        arguments = List.of(args);
        launch(args);
    }

    @Override
    public void start(Stage stage) throws IOException {
        Instance.project = new Project(arguments.get(0), "Test", GameType.FoC);
        File file = new File(arguments.get(1));
        File output = new File(arguments.get(2));
        Files.createDirectories(output.toPath());
        List<String> elements = arguments.subList(3, arguments.size());

        Editor editor;
        if (file.getName().toLowerCase(Locale.ROOT).endsWith(".ala")) {
            editor = new AlamoAnimationEditor();
        } else if (AlamoParser.isParticleFile(Files.readAllBytes(file.toPath()))) {
            editor = new AlamoParticleEditor();
        } else {
            editor = new AlamoObjectViewer();
        }
        Scene scene = new Scene((Parent) editor.getNode(), 1500, 850);
        scene.getStylesheets().add("/org/rawedit/unitseditor/assets/css/islands-dark.css");
        stage.setScene(scene);
        stage.show();
        editor.loadFile(file);

        Timeline timeline = new Timeline();
        String name = file.getName().replace('.', '_');
        double time = 3;
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(time), event ->
                save(scene, new File(output, name + "_0.png"))));
        for (int i = 0; i < elements.size(); i++) {
            int index = i;
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(time + 0.2), event ->
                    select(scene, elements.get(index))));
            time += 2;
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(time), event ->
                    save(scene, new File(output, name + "_" + (index + 1) + ".png"))));
        }
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(time + 0.5), event -> {
            editor.dispose();
            System.out.println("Unsaved changes: " + editor.hasUnsavedChanges());
            Platform.exit();
            System.exit(0);
        }));
        timeline.play();
    }

    private static void save(Scene scene, File file) {
        try {
            ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @SuppressWarnings("unchecked")
    private static void select(Scene scene, String text) {
        Node list = scene.lookup(".tree-view");
        if (list instanceof TreeView<?> tree) {
            TreeItem<Object> item = find((TreeItem<Object>) tree.getRoot(), text);
            if (item == null) {
                System.out.println("Not found: " + text);
                return;
            }
            for (TreeItem<Object> parent = item.getParent(); parent != null; parent = parent.getParent()) {
                parent.setExpanded(true);
            }
            ((TreeView<Object>) tree).getSelectionModel().select(item);
            return;
        }
        // Combo boxes have hidden lists as well
        for (Node node : scene.getRoot().lookupAll(".list-view")) {
            ListView<Object> view = (ListView<Object>) node;
            view.getItems().stream().filter(element -> element.toString().contains(text)).findFirst()
                    .ifPresent(view.getSelectionModel()::select);
        }
    }

    private static TreeItem<Object> find(TreeItem<Object> item, String text) {
        if (item.getValue() != null && item.getValue().toString().contains(text)) return item;
        for (TreeItem<Object> child : item.getChildren()) {
            TreeItem<Object> found = find(child, text);
            if (found != null) return found;
        }
        return null;
    }
}
