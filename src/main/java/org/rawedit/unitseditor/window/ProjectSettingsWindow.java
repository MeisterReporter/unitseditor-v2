package org.rawedit.unitseditor.window;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.hardpoints.projectiles.ProjectileData;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.util.List;

public class ProjectSettingsWindow extends BaseWindow {

    private static final Logger log = Logger.getClientInstance();

    public static final String LAYOUT = "org/rawedit/unitseditor/window/project_settings_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/project_settings";
    public static final String TITLE = "Settings";

    @FXML
    private VBox root;
    @FXML
    private Spinner<Integer> datBackups;
    @FXML
    private Spinner<Integer> mtdBackups;
    @FXML
    private Label projectileFiles;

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
        // Load settings and Display them
        ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
        int dat = settings.getInt(ProjectSettings.KEY_DAT_BACKUPS);
        int mtd = settings.getInt(ProjectSettings.KEY_MTD_BACKUPS);
        datBackups.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, Integer.MAX_VALUE, dat));
        mtdBackups.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, Integer.MAX_VALUE, mtd));
        List<String> files = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
        projectileFiles.setText(bundle.getString("projectile_files.label").formatted(
                String.join(", ", files)
        ));
    }

    // ------------
    // Fx Events --
    // ------------

    @FXML
    private void onChooseProjectileFiles(ActionEvent actionEvent) {
        ProjectileData data = Instance.getProjectileData();
        if (data != null) {
            boolean success = data.changeFile();
            if (success) {
                // Reload projectile data to reflect changes
                Instance.loadProjectileData();
                // Update displayed file names
                ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
                List<String> files = settings.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class);
                projectileFiles.setText(bundle.getString("projectile_files.label").formatted(
                        String.join(", ", files)
                ));
            }
        } else {
            log.error("Projectile data instance is null, cannot change projectile files.");
        }
    }

    @FXML
    private void onApplyAndClose(ActionEvent actionEvent) {
        onApply(actionEvent);
        hideWindow();
    }

    @FXML
    private void onApply(ActionEvent actionEvent) {
        ProjectSettings settings = settingsManager.getProject(ProjectSettings.class);
        settings.set(ProjectSettings.KEY_DAT_BACKUPS, datBackups.getValue());
        settings.set(ProjectSettings.KEY_MTD_BACKUPS, mtdBackups.getValue());
        // Info: Projectile files get saved immediately when chosen. See ProjectileData#changeFile().
        settings.save();
    }
}
