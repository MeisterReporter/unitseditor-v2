package org.rawedit.unitseditor.window;

import javafx.beans.Observable;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.util.Callback;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.File;
import java.util.List;

public class RecentProjectsWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/recent_projects_window.fxml";
    public static final String BUNDLE = "org.rawedit.unitseditor.bundle.recent_projects";
    public static final String TITLE = "Projects";

    private static final int PROJECTS_VIEW = 0;
    private static final int PLUGINS_VIEW = 1;

    @FXML
    private VBox root;
    @FXML
    private StackPane views;
    @FXML
    private ListView<Project> projectList;

    private final SettingsManager settingsManager = SettingsManager.getInstance();

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Setup resize handler and title bar
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 600, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage)
                .setTitle(TITLE)
                .enableMaximize(false)
                .install();
        // Load recent projects
        projectList.setCellFactory(new Callback<>() {
            @Override
            public ListCell<Project> call(ListView<Project> view) {
                return new ListCell<>() {
                    @Override
                    protected void updateItem(Project item, boolean empty) {
                        super.updateItem(item, empty);
                        if (empty || item == null) {
                            setText(null);
                            setGraphic(null);
                        } else {
                            setText(null);
                            HBox hBox = new HBox();
                            hBox.setAlignment(Pos.CENTER_LEFT);
                            hBox.setSpacing(8);
                            ImageView icon = new ImageView();
                            icon.setFitHeight(24);
                            icon.setFitWidth(24);
                            icon.setImage(switch (item.gameType()) {
                                case EaW -> new Image("org/rawedit/unitseditor/assets/eaw.png");
                                case FoC -> new Image("org/rawedit/unitseditor/assets/foc.png");
                            });
                            VBox vBox = new VBox();
                            vBox.setSpacing(4);
                            vBox.setAlignment(Pos.CENTER_LEFT);
                            Label name = new Label(item.name());
                            name.getStyleClass().add("bold");
                            name.setMaxWidth(350);
                            name.setWrapText(true);
                            Label path = new Label(item.path());
                            path.setMaxWidth(350);
                            vBox.getChildren().addAll(name, path);
                            hBox.getChildren().addAll(icon, vBox);
                            setGraphic(hBox);
                        }
                    }
                };
            }
        });
        projectList.getSelectionModel().selectedIndexProperty().addListener(this::onProjectClicked);
        loadProjects();
    }

    private void loadProjects() {
        ProgramSettings settings = settingsManager.getGlobal();
        for (String path : settings.getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class)) {
            Project project = Project.fromPath(path);
            projectList.getItems().add(project);
        }
    }

    private void openProject(String path) {
        Project p = Project.fromPath(path);
        // Update recent projects
        settingsManager.getGlobal().set(ProgramSettings.KEY_LAST_OPEN_PROJECT, p.path());
        List<String> lastProjects = settingsManager.getGlobal()
                .getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class);
        if (!lastProjects.contains(p.path())) {
            lastProjects.add(p.path());
        }
        settingsManager.getGlobal().set(ProgramSettings.KEY_RECENT_PROJECTS, lastProjects);
        settingsManager.getGlobal().save();
        // Open main window
        hideWindow();
        new WindowBuilder()
                .setLayoutFile(MainWindow.LAYOUT)
                .setTitle(MainWindow.TITLE)
                .setResourceBundle(MainWindow.BUNDLE)
                .setMinHeight(720).setMinWidth(1280)
                .setCustomTitleBar(true)
                .setArgs(p)
                .create();
    }

    private void deselectButtonsExcept(ToggleButton button) {
        for (Node n : button.getParent().getChildrenUnmodifiable()) {
            if (n instanceof ToggleButton tb && tb != button) {
                tb.setSelected(false);
            }
        }
        button.setSelected(true);
    }

    private void selectView(int index) {
        for (Node n : views.getChildrenUnmodifiable()) {
            n.setVisible(false);
        }
        if (views.getChildrenUnmodifiable().size() > index && index >= 0) {
            views.getChildrenUnmodifiable().get(index).setVisible(true);
        }
    }

    // -------------
    // FX Actions --
    // -------------

    @FXML
    private void changeToProjects(ActionEvent actionEvent) {
        deselectButtonsExcept((ToggleButton) actionEvent.getSource());
        selectView(PROJECTS_VIEW);
    }

    @FXML
    private void changeToPlugins(ActionEvent actionEvent) {
        deselectButtonsExcept((ToggleButton) actionEvent.getSource());
        selectView(PLUGINS_VIEW);
    }

    @FXML
    private void openSettings(ActionEvent actionEvent) {
        // TODO: Implement Settings Window
        new DialogBuilder().setTitle("Not Implemented")
                .setAlertType(Alert.AlertType.ERROR)
                .setContentText("Settings dialog is not implemented yet.")
                .build()
                .show();
    }

    @FXML
    private void createProject(ActionEvent actionEvent) {
        // TODO: Implement Project Creation
    }

    @FXML
    private void openProject(ActionEvent actionEvent) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(bundle.getString("chooser.open"));
        chooser.setInitialDirectory(new File(System.getProperty("user.home")));
        File selectedDirectory = chooser.showDialog(stage);
        if (selectedDirectory != null && selectedDirectory.isDirectory()) {
            if (!new File(selectedDirectory, "Data").exists()) {
                new DialogBuilder()
                        .setAlertType(Alert.AlertType.ERROR)
                        .setTitle(bundle.getString("chooser.error.title"))
                        .setHeaderText(bundle.getString("chooser.error.header"))
                        .setContentText(bundle.getString("chooser.error.content"))
                        .build()
                        .showAndWait();
                // Cast its required to avoid ambiguity with the other openProject(String) method
                openProject((ActionEvent) null);
            } else {
                openProject(selectedDirectory.getAbsolutePath());
            }
        }
    }

    private void onProjectClicked(Observable obs, Number oldVal, Number newVal) {
        Project p = projectList.getItems().get(newVal.intValue());
        openProject(p.path());
    }
}
