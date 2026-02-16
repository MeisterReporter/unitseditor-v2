package org.rawedit.unitseditor.components.cells;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.ResourceBundle;

public class HardpointListCell extends ListCell<Hardpoint> {

    private ResourceBundle bundle;

    private Hardpoint hardpoint;

    // -------------
    // Components --
    // -------------

    private Parent container;

    @FXML
    private TextField inputName;
    @FXML
    private CheckBox inputIsDestroyable;
    @FXML
    private CheckBox inputIsTargetable;
    @FXML
    private AutocompletionTextField inputTooltipText;
    @FXML
    private AutocompletionTextField inputAttachmentBone;
    @FXML
    private AutocompletionTextField inputCollisionBone;
    @FXML
    private AutocompletionTextField inputDamageBone;
    @FXML
    private AutocompletionTextField inputParticleBone;
    @FXML
    private AutocompletionTextField inputFireBoneA;
    @FXML
    private AutocompletionTextField inputFireBoneB;
    @FXML
    private AutocompletionTextField inputFireProjectile;
    @FXML
    private AutocompletionTextField inputFireSFXEvent;
    @FXML
    private ComboBox<String> inputType;
    @FXML
    private Spinner<Double> inputHealth;
    @FXML
    private Spinner<Double> inputMinRecharge;
    @FXML
    private Spinner<Double> inputMaxRecharge;
    @FXML
    private Spinner<Integer> inputFireCount;
    @FXML
    private Spinner<Double> inputFireDelay;
    @FXML
    private Spinner<Double> inputFireRange;
    @FXML
    private TitledPane paneBoneConfig;
    @FXML
    private TitledPane paneWeaponConfig;
    @FXML
    private HBox paneFireBones;

    public HardpointListCell() {
        super();
        loadFXML();
        getStyleClass().add("no-selection");

        inputName.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setName(newVal);
            }
        });

        inputIsDestroyable.selectedProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setDestroyable(newVal);
            }
        });
        inputIsTargetable.selectedProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setTargetable(newVal);
            }
        });

        String[] lang = Instance.getLanguageCollection().getLanguages();
        inputTooltipText.getEntries().clear();
        inputTooltipText.getEntries().addAll(Arrays.asList(Instance.getLanguageCollection().getKeyStrings(lang[0])));
        inputTooltipText.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setTooltipText(newVal);
            }
        });

        inputAttachmentBone.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setAttachmentBone(newVal);
            }
        });
        inputCollisionBone.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setCollisionBone(newVal);
            }
        });
        inputDamageBone.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setDamageBone(newVal);
            }
        });
        inputParticleBone.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setParticlesBone(newVal);
            }
        });
        inputFireBoneA.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireBoneA(newVal);
            }
        });
        inputFireBoneB.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireBoneB(newVal);
            }
        });

        inputFireProjectile.getEntries().clear();
        inputFireProjectile.getEntries().addAll(Instance.getProjectileData().getAllProjectileNames());
        inputFireProjectile.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                Projectile projectile = Instance.getProjectileData()
                        .loadProjectileByName(newVal, hardpoint.getProblems());
                if (projectile != null) hardpoint.setFireProjectile(projectile);
            }
        });

        inputFireSFXEvent.textProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireSound(newVal);
            }
        });

        inputType.getItems().clear();
        inputType.getItems().addAll(HardpointTypes.getTypes());
        inputType.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setType(newVal);
                boolean v = !HardpointTypes.isNoWeapon(newVal);
                paneWeaponConfig.setVisible(v);
                paneWeaponConfig.setManaged(v);
                paneFireBones.setVisible(v);
                paneFireBones.setManaged(v);
                // Update style
                if (v) {
                    paneBoneConfig.getStyleClass().removeAll("last-titled-pane");
                } else if (!paneBoneConfig.getStyleClass().contains("last-titled-pane")) {
                    paneBoneConfig.getStyleClass().add("last-titled-pane");
                }
            }
        });

        inputHealth.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputHealth.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null) {
                hardpoint.setHealth(newVal.floatValue());
            }
        });
        inputMinRecharge.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputMinRecharge.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setMinRechargeSeconds(newVal.floatValue());
            }
        });
        inputMaxRecharge.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputMaxRecharge.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setMaxRechargeSeconds(newVal.floatValue());
            }
        });
        inputFireDelay.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 0.1, 0.1));
        inputFireDelay.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireDelay(newVal.floatValue());
            }
        });
        inputFireRange.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputFireRange.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireRange(newVal.floatValue());
            }
        });

        inputFireCount.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, Integer.MAX_VALUE, 1));
        inputFireCount.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (hardpoint != null && newVal != null && isWeapon()) {
                hardpoint.setFireCount(newVal);
            }
        });
    }

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/hardpoint_cell.fxml")
        );
        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(this.bundle);
        loader.setController(this);

        try {
            container = loader.load();
        } catch (IOException e) {
            throw new RuntimeException("Failed to load HardpointCell.fxml", e);
        }
    }

    @Override
    protected void updateItem(Hardpoint hardpoint, boolean empty) {
        super.updateItem(hardpoint, empty);

        if (empty || hardpoint == null) {
            setGraphic(null);
            this.hardpoint = null;
            this.paneBoneConfig.setExpanded(false);
            this.paneWeaponConfig.setExpanded(false);
        } else {
            setGraphic(container);
            if (this.hardpoint != hardpoint) {
                this.paneBoneConfig.setExpanded(false);
                this.paneWeaponConfig.setExpanded(false);
            }
            this.hardpoint = hardpoint;
            updateEntries(inputAttachmentBone, inputCollisionBone, inputDamageBone, inputParticleBone, inputFireBoneA,
                    inputFireBoneB);
            // Set values
            // TODO: Not all hardpoints have these properties set, add a null check to prevent exceptions
            inputName.setText(hardpoint.getName());
            if (hardpoint.getType() != null)
                inputType.getSelectionModel().select(hardpoint.getType().toUpperCase());
            inputIsDestroyable.setSelected(hardpoint.isDestroyable());
            inputIsTargetable.setSelected(hardpoint.isTargetable());
            inputHealth.getValueFactory().setValue((double) hardpoint.getHealth());
            inputTooltipText.setTextNoUpdate(hardpoint.getTooltipText());
            inputAttachmentBone.setTextNoUpdate(hardpoint.getAttachmentBone());
            inputCollisionBone.setTextNoUpdate(hardpoint.getCollisionBone());
            inputDamageBone.setTextNoUpdate(hardpoint.getDamageBone());
            inputParticleBone.setTextNoUpdate(hardpoint.getParticlesBone());
            inputFireBoneA.setTextNoUpdate(hardpoint.getFireBoneA());
            inputFireBoneB.setTextNoUpdate(hardpoint.getFireBoneB());
            inputFireProjectile.setTextNoUpdate(hardpoint.getProjectile());
            inputFireSFXEvent.setTextNoUpdate(hardpoint.getFireSound());
            inputMinRecharge.getValueFactory().setValue((double) hardpoint.getMinRechargeSeconds());
            inputMaxRecharge.getValueFactory().setValue((double) hardpoint.getMaxRechargeSeconds());
            inputFireCount.getValueFactory().setValue(hardpoint.getFireCount());
            inputFireDelay.getValueFactory().setValue((double) hardpoint.getFireDelay());
            inputFireRange.getValueFactory().setValue((double) hardpoint.getFireRange());
        }
    }

    private void updateEntries(AutocompletionTextField... fields) {
        if (hardpoint == null) return;
        AlamoObjectFile model = hardpoint.getParent().getModel();
        ArrayList<String> boneNames = new ArrayList<>();
        if (model != null) {
            boneNames = new ArrayList<>(model.getBones().stream().map(Bone::getName).toList());
        }
        for (AutocompletionTextField textField : fields) {
            textField.getEntries().clear();
            textField.getEntries().addAll(boneNames);
        }
    }

    private boolean isWeapon() {
        return hardpoint.getType() != null && !HardpointTypes.isNoWeapon(hardpoint.getType());
    }
}
