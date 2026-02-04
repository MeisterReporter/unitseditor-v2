package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Tab;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import net.npe.tga.TGAFile;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AssetChooser;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.global.UnitCategory;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointParser;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitParser;
import org.rawedit.unitseditor.unit.UnitType;
import org.rawedit.unitseditor.unit.abilities.UnitAbility;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Element;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.function.Consumer;

public class UnitEditor extends HBox implements Editor {

    public static final String DAT_NOTIFICATION = "SAVING_DAT_ENTRIES";
    public static final String MTD_NOTIFICATION = "SAVING_MTD_ENTRIES";

    private static final Logger log = Logger.getClientInstance();

    private ResourceBundle bundle;

    // ------------------
    // FXML Components --
    // ------------------

    @FXML
    private Tab tabXML;
    private XMLEditor xmlEditor;

    @FXML
    private Tab tabGUI;
    private Pane pageCurrent;
    // General
    @FXML
    private VBox pageGeneral;
    @FXML
    private ComboBox<String> inputUnitTag;
    @FXML
    private TextField inputName;
    @FXML
    private ComboBox<String> inputUnitClass;
    @FXML
    private ComboBox<String> inputAffiliation;
    @FXML
    private ComboBox<String> textLanguage;
    @FXML
    private AutocompletionTextField inputTextId;
    @FXML
    private TextArea displayTextId;
    @FXML
    private AutocompletionTextField inputEncyclopediaText;
    @FXML
    private TextArea displayEncyclopediaText;
    @FXML
    private AutocompletionTextField inputEncyclopediaUnitClass;
    @FXML
    private TextArea displayEncyclopediaUnitClass;
    @FXML
    private Button buttonSaveDAT;
    @FXML
    private Label displayModelName;
    @FXML
    private Spinner<Double> inputScaleFactor;
    @FXML
    private AutocompletionTextField inputIconName;
    @FXML
    private ImageView displayIconName;
    @FXML
    private Button buttonSaveMTD;
    // Stats
    @FXML
    private VBox pageStats;
    @FXML
    private Label totalHealth;
    @FXML
    private Label totalHardpoints;
    @FXML
    private Label hullDamage;
    @FXML
    private Label shieldDamage;
    @FXML
    private Label energyDamage;
    @FXML
    private Label averageDamage;
    @FXML
    private Spinner<Double> inputTacticalHealth;
    @FXML
    private Spinner<Double> inputAutoResolveHealth;
    @FXML
    private ComboBox<String> inputArmorType;
    @FXML
    private Spinner<Double> inputShieldPoints;
    @FXML
    private Spinner<Double> inputShieldRefreshRate;
    @FXML
    private ComboBox<String> inputShieldType;
    @FXML
    private Spinner<Double> inputEnergyCapacity;
    @FXML
    private Spinner<Double> inputEnergyRefreshRate;
    // Hardpoints
    @FXML
    private VBox pageHardpoints;
    @FXML
    private VBox pageSounds;
    @FXML
    private VBox pageAbilities;
    @FXML
    private VBox pageCosts;
    @FXML
    private VBox pageDeathClone;
    @FXML
    private TreeView<String> fileLayout;

    // -------------
    // Attributes --
    // -------------

    private final ArrayList<Consumer<Boolean>> changedCallback = new ArrayList<>();
    private final ArrayList<String> projectileUsage = new ArrayList<>();
    private final HashMap<String, String> damagePerProjectile = new HashMap<>();

    private ProjectSettings settings;

    private File file;

    private List<? extends Unit> units;
    private Map<Unit, List<Hardpoint>> hardpoints;

    private AlamoObjectFile currentModel;
    private Task<AlamoObjectFile> modelLoadingTask;
    private String modelLoadingNotificationID;

    private Task<Void> damageCalculationTask;
    private String damageCalculationNotificationID;

    private int currentUnitIndex = -1;
    private int currentSubPageIndex = -1;

    private final IntegerProperty hardpointCountProperty = new SimpleIntegerProperty(null, "hardpointCount", -1);
    private final DoubleProperty totalHealthProperty = new SimpleDoubleProperty(null, "totalHealth", -1);
    private final DoubleProperty hullDamageProperty = new SimpleDoubleProperty(null, "hullDamage", -1);
    private final DoubleProperty shieldDamageProperty = new SimpleDoubleProperty(null, "shieldDamage", -1);
    private final DoubleProperty energyDamageProperty = new SimpleDoubleProperty(null, "energyDamage", -1);
    private final DoubleProperty averageDamageProperty = new SimpleDoubleProperty(null, "averageDamage", -1);

    private boolean useEnergyDamage = false;
    private boolean calculateAbilityDamage = true;
    private float shootTime = 1f;

    private boolean mtdDirty = false;

    public UnitEditor() {
        loadFXML();
        initialize();
    }

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/unit_editor.fxml")
        );
        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(this.bundle);
        loader.setController(this);

        try {
            HBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            this.setMinWidth(100);
            this.setMinHeight(0);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load UnitEditor.fxml", e);
        }
    }

    private void initialize() {
        // Load default Settings
        settings = SettingsManager.getInstance().getProject(ProjectSettings.class);
        shootTime = settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME);
        useEnergyDamage = settings.getBool(ProjectSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE);
        // Initialize basic components
        xmlEditor = new XMLEditor();
        tabXML.setContent(xmlEditor);
        tabXML.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                reloadXMLFromFile();
            }
        });
        tabGUI.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                reloadUnitFromFile();
                updateGUI();
                if (currentSubPageIndex >= 0 && currentUnitIndex >= 0) {
                    selectUnitAndPage(units.get(currentUnitIndex), currentSubPageIndex);
                }
            }
        });
        fileLayout.setOnMouseClicked(this::onGUIUnitSelected);
        // Bind Properties
        totalHealthProperty.addListener((obs, oldVal, newVal) -> {
            totalHealth.setText(bundle.getString("uniteditor.label.total_health").formatted(newVal));
        });
        hardpointCountProperty.addListener((obs, oldVal, newVal) -> {
            totalHardpoints.setText(bundle.getString("uniteditor.label.hardpoint_count").formatted(newVal));
        });
        hullDamageProperty.addListener((obs, oldVal, newVal) -> {
            hullDamage.setText(bundle.getString("uniteditor.label.hull_damage").formatted(newVal));
        });
        shieldDamageProperty.addListener((obs, oldVal, newVal) -> {
            shieldDamage.setText(bundle.getString("uniteditor.label.shield_damage").formatted(newVal));
        });
        energyDamageProperty.addListener((obs, oldVal, newVal) -> {
            energyDamage.setText(bundle.getString("uniteditor.label.energy_damage").formatted(newVal));
        });
        averageDamageProperty.addListener((obs, oldVal, newVal) -> {
            averageDamage.setText(bundle.getString("uniteditor.label.average_damage").formatted(newVal));
        });
        // Initialize main GUI
        initGUI();
    }

    private void initGUI() {
        // ---------------
        // General Page --
        // ---------------
        // Unit Type
        inputUnitTag.getItems().clear();
        inputUnitTag.getItems().addAll(UnitType.UNIT_TYPES);
        inputUnitTag.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                if (unit != null) {
                    unit.setType(newVal);
                }
            }
        });

        // name
        inputName.textProperty().addListener((obs, oldVal, newVal) -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                if (unit != null) {
                    unit.setName(newVal);
                    updateGUI();
                }
            }
        });

        // unit class
        inputUnitClass.getItems().clear();
        inputUnitClass.getItems().addAll(UnitCategory.categories);
        inputUnitClass.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                if (unit != null) {
                    unit.setUnitCategory(newVal);
                }
            }
        });

        // affiliation
        inputAffiliation.getItems().clear();
        inputAffiliation.getItems().addAll(Instance.listFactionIdentifiers());
        inputAffiliation.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.AFFILIATION, newVal);
        });

        // language and text keys
        textLanguage.getItems().clear();
        textLanguage.getItems().addAll(Instance.getLanguageCollection().getLanguages());
        textLanguage.getSelectionModel().selectedItemProperty().addListener((obs, oldLang, newLang) -> {
            if (newLang != null) {
                updateTextKeysForLanguage(newLang);
                updateTextDisplays();
            }
        });
        inputTextId.textProperty().addListener((obs, oldVal, newVal) -> {
            updateDisplayText(displayTextId, textLanguage.getValue(), inputTextId.getText());
            setTagInCurrentUnit(Tags.TEXT_ID, newVal);
        });
        displayTextId.textProperty().addListener((obs, oldVal, newVal) -> {
            if (inputTextId.getText() != null && !inputTextId.getText().isEmpty()) {
                updateDATEntry(inputTextId.getText(), newVal);
            }
        });
        inputEncyclopediaText.textProperty().addListener((obs, oldVal, newVal) -> {
            updateDisplayText(displayEncyclopediaText, textLanguage.getValue(), inputEncyclopediaText.getText());
            setTagInCurrentUnit(Tags.ENCYCLOPEDIA_TEXT, newVal);
        });
        displayEncyclopediaText.textProperty().addListener((obs, oldVal, newVal) -> {
            if (inputEncyclopediaText.getText() != null && !inputEncyclopediaText.getText().isEmpty()) {
                updateDATEntry(inputEncyclopediaText.getText(), newVal);
            }
        });
        inputEncyclopediaUnitClass.textProperty().addListener((obs, oldVal, newVal) -> {
            updateDisplayText(displayEncyclopediaUnitClass, textLanguage.getValue(),
                    inputEncyclopediaUnitClass.getText());
            setTagInCurrentUnit(Tags.ENCYCLOPEDIA_UNIT_CLASS, newVal);
        });
        displayEncyclopediaUnitClass.textProperty().addListener((obs, oldVal, newVal) -> {
            if (inputEncyclopediaUnitClass.getText() != null && !inputEncyclopediaUnitClass.getText().isEmpty()) {
                updateDATEntry(inputEncyclopediaUnitClass.getText(), newVal);
            }
        });

        // spinner factory
        inputScaleFactor.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputScaleFactor.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.SCALE_FACTOR, newVal);
        });

        // icons
        updateIconNames();
        inputIconName.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                BufferedImage img = Instance.getMegaTextureDirectory().getTexture(newVal);
                if (img != null) {
                    WritableImage wimg = SwingFXUtils.toFXImage(img, null);
                    displayIconName.setImage(wimg);
                    displayIconName.setFitHeight(img.getHeight());
                    displayIconName.setFitWidth(img.getWidth());
                    setTagInCurrentUnit(Tags.ICON_NAME, newVal);
                } else {
                    displayIconName.setImage(null);
                }
            } else {
                displayIconName.setImage(null);
            }
        });

        // ensure at least a language is selected
        if (!textLanguage.getItems().isEmpty() && textLanguage.getSelectionModel().isEmpty()) {
            textLanguage.getSelectionModel().select(0);
        }
        // initialize text key lists for the selected language
        if (textLanguage.getValue() != null) {
            updateTextKeysForLanguage(textLanguage.getValue());
        }
        // -------------
        // Stats Page --
        // -------------
        inputTacticalHealth.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputTacticalHealth.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.TACTICAL_HEALTH, newVal);
        });
        inputAutoResolveHealth.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputAutoResolveHealth.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.AUTORESOLVE_HEALTH, newVal);
        });
        inputArmorType.getItems().clear();
        inputArmorType.getItems().addAll(GameConstants.getDATypeData().getArmor());
        inputArmorType.getSelectionModel().select(0);

        inputShieldPoints.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputShieldPoints.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.SHIELD_POINTS, newVal);
        });
        inputShieldRefreshRate.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 10, 1));
        inputShieldRefreshRate.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.SHIELD_REFRESH_RATE, newVal);
        });
        inputShieldType.getItems().clear();
        inputShieldType.getItems().addAll(GameConstants.getDATypeData().getArmor());
        inputShieldType.getSelectionModel().select(0);

        inputEnergyCapacity.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1000, 100));
        inputEnergyCapacity.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.ENERGY_CAPACITY, newVal);
        });
        inputEnergyRefreshRate.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 10, 1));
        inputEnergyRefreshRate.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.ENERGY_REFRESH_RATE, newVal);
        });
    }

    private void updateGUI() {
        Element rootElement = UnitParser.getRoot(file);
        if (rootElement != null) {
            TreeItem<String> root = new TreeItem<>(rootElement.getTagName());
            fileLayout.setRoot(root);
            for (int i = 0; i < units.size(); i++) {
                Unit u = this.units.get(i);
                TreeItem<String> unitItem = new TreeItem<>(u.getName());
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.general")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.stats")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.hardpoints")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.sounds")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.abilities")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.costs")));
                unitItem.getChildren().add(new TreeItem<>(bundle.getString("uniteditor.death_clone")));
                if (i == currentUnitIndex) unitItem.setExpanded(true);
                root.getChildren().add(unitItem);
            }
            root.setExpanded(true);
        }
    }

    private void onGUIUnitSelected(MouseEvent mouseEvent) {
        TreeItem<String> selectedItem = fileLayout.getSelectionModel().getSelectedItem();
        if (selectedItem != null && selectedItem.getParent() != null) {
            TreeItem<String> unitItem = selectedItem.getParent();
            if (unitItem.getParent() != null) {
                int unitIndex = -1;
                for (int i = 0; i < units.size(); i++) {
                    Unit u = this.units.get(i);
                    if (u.getName().equals(unitItem.getValue())) {
                        unitIndex = i;
                        break;
                    }
                }
                if (unitIndex >= 0) {
                    int subGroupIndex = unitItem.getChildren().indexOf(selectedItem);
                    setCurrentUnitIndex(unitIndex);
                    selectUnitAndPage(units.get(unitIndex), subGroupIndex);
                }
            }
        }
    }

    private void selectUnitAndPage(Unit unit, int pageIndex) {
        if (pageCurrent != null) pageCurrent.setVisible(false);
        this.currentSubPageIndex = pageIndex;
        // Hide all pages
        for (Node node : pageGeneral.getParent().getChildrenUnmodifiable()) {
            node.setVisible(false);
            node.setManaged(false);
        }
        // Show selected page
        switch (pageIndex) {
            case 0 -> {
                loadGeneralPage(unit);
                pageGeneral.setVisible(true);
                pageGeneral.setManaged(true);
                pageCurrent = pageGeneral;
            }
            case 1 -> {
                loadStatsPage(unit);
                pageStats.setVisible(true);
                pageStats.setManaged(true);
                pageCurrent = pageStats;
            }
            case 2 -> {
                loadHardpointsPage(unit);
                pageHardpoints.setVisible(true);
                pageHardpoints.setManaged(true);
                pageCurrent = pageHardpoints;
            }
            case 3 -> {
                loadSoundsPage(unit);
                pageSounds.setVisible(true);
                pageSounds.setManaged(true);
                pageCurrent = pageSounds;
            }
            case 4 -> {
                loadAbilitiesPage(unit);
                pageAbilities.setVisible(true);
                pageAbilities.setManaged(true);
                pageCurrent = pageAbilities;
            }
            case 5 -> {
                loadCostsPage(unit);
                pageCosts.setVisible(true);
                pageCosts.setManaged(true);
                pageCurrent = pageCosts;
            }
            case 6 -> {
                loadDeathClonePage(unit);
                pageDeathClone.setVisible(true);
                pageDeathClone.setManaged(true);
                pageCurrent = pageDeathClone;
            }
        }
    }

    // ---------------
    // General Page --
    // ---------------

    private void loadGeneralPage(Unit unit) {
        // unit type selection
        for (String category : UnitType.UNIT_TYPES) {
            if (category.equalsIgnoreCase(unit.getType())) {
                inputUnitTag.getSelectionModel().select(category);
                break;
            }
        }

        inputName.setText(unit.getName());

        // unit class selection
        for (String category : UnitCategory.categories) {
            if (category.equalsIgnoreCase(unit.getUnitCategory())) {
                inputUnitClass.getSelectionModel().select(category);
                break;
            }
        }

        // affiliation
        inputAffiliation.getSelectionModel().select(unit.getTag(Tags.AFFILIATION, String.class));

        // text keys for current language
        String lang = textLanguage.getValue();
        if (lang != null) {
            updateTextKeysForLanguage(lang);
        }

        inputTextId.setTextNoUpdate(unit.getTag(Tags.TEXT_ID, String.class));
        inputEncyclopediaText.setTextNoUpdate(unit.getTag(Tags.ENCYCLOPEDIA_TEXT, String.class));
        inputEncyclopediaUnitClass.setTextNoUpdate(unit.getTag(Tags.ENCYCLOPEDIA_UNIT_CLASS, String.class));
        updateTextDisplays();

        // Graphical
        displayModelName.setText(unit.getModelPath());

        if (inputScaleFactor.getValueFactory() == null) {
            inputScaleFactor.setValueFactory(
                    new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        }
        Number scale = unit.getTag(Tags.SCALE_FACTOR, Number.class);
        if (scale != null) inputScaleFactor.getValueFactory().setValue(scale.doubleValue());

        inputIconName.setTextNoUpdate(unit.getTag(Tags.ICON_NAME, String.class));
        BufferedImage img = Instance.getMegaTextureDirectory().getTexture(inputIconName.getText());
        if (img != null) {
            WritableImage wimg = SwingFXUtils.toFXImage(img, null);
            displayIconName.setImage(wimg);
            displayIconName.setFitHeight(img.getHeight());
            displayIconName.setFitWidth(img.getWidth());
        } else {
            displayIconName.setImage(null);
        }
    }

    private void updateTextKeysForLanguage(String lang) {
        DATKeyRecord[] records = Instance.getLanguageCollection().getKeys(lang);
        List<String> keys = Arrays.stream(records).map(r -> r.key).toList();
        inputTextId.getEntries().clear();
        inputTextId.getEntries().addAll(keys);
        inputEncyclopediaText.getEntries().clear();
        inputEncyclopediaText.getEntries().addAll(keys);
        inputEncyclopediaUnitClass.getEntries().clear();
        inputEncyclopediaUnitClass.getEntries().addAll(keys);
    }

    private void updateIconNames() {
        inputIconName.getEntries().clear();
        inputIconName.getEntries().addAll(Instance.getMegaTextureDirectory().getTextureDirectory().getKeys());
    }

    private void updateTextDisplays() {
        if (inputTextId.getText() != null) {
            updateDisplayText(displayTextId, textLanguage.getValue(), inputTextId.getText());
        }
        if (inputEncyclopediaText.getText() != null) {
            updateDisplayText(displayEncyclopediaText, textLanguage.getValue(), inputEncyclopediaText.getText());
        }
        if (inputEncyclopediaUnitClass.getText() != null) {
            updateDisplayText(displayEncyclopediaUnitClass, textLanguage.getValue(),
                    inputEncyclopediaUnitClass.getText());
        }
    }

    private void updateDisplayText(TextArea field, String lang, String keyCandidate) {
        if (keyCandidate != null && Arrays.stream(Instance.getLanguageCollection().getKeys(lang))
                .map(r -> r.key).toList().contains(keyCandidate)) {
            field.setText(Instance.getLanguageCollection().getValue(lang, keyCandidate));
        }
    }

    /**
     * Update or add a DAT entry for the given key and value in the selected language.
     *
     * @param key   The key of the DAT entry.
     * @param value The value to set for the DAT entry.
     *
     * @return The index of the updated entry, or the index of the newly added entry.
     */
    private int updateDATEntry(String key, String value) {
        String language = textLanguage.getValue();
        DATFile file = Instance.getLanguageCollection().getDAT(language);
        int index = file.getKeyTable().indexOf(new DATKeyRecord(key));
        if (index != -1) {
            file.editValue(key, value);
            buttonSaveDAT.setDisable(!file.isChanged());
            return index;
        } else {
            buttonSaveDAT.setDisable(false);
            return Instance.getLanguageCollection().addEntry(key, value, language);
        }
    }

    private boolean removeDATEntry(String key) {
        for (String lang : Instance.getLanguageCollection().getLanguages()) {
            DATFile dat = Instance.getLanguageCollection().getDAT(lang);
            boolean removed = dat.removeEntry(key);
            buttonSaveMTD.setDisable(!dat.isChanged());
            if (!removed) return false;
        }

        return true;
    }

    // -------------
    // Stats Page --
    // -------------

    private void loadStatsPage(Unit unit) {
        if (!inputTacticalHealth.isDisable()) {
            inputTacticalHealth.getValueFactory()
                    .setValue(unit.getTag(Tags.TACTICAL_HEALTH, Number.class).doubleValue());
        }
        inputAutoResolveHealth.getValueFactory()
                .setValue(unit.getTag(Tags.AUTORESOLVE_HEALTH, Number.class).doubleValue());
        inputArmorType.getSelectionModel().select(unit.getTag(Tags.ARMOR_TYPE, String.class));

        inputShieldPoints.getValueFactory().setValue(unit.getTag(Tags.SHIELD_POINTS, Number.class).doubleValue());
        inputShieldRefreshRate.getValueFactory()
                .setValue(unit.getTag(Tags.SHIELD_REFRESH_RATE, Number.class).doubleValue());
        inputShieldType.getSelectionModel().select(unit.getTag(Tags.SHIELD_ARMOR_TYPE, String.class));

        inputEnergyCapacity.getValueFactory().setValue(unit.getTag(Tags.ENERGY_CAPACITY, Number.class).doubleValue());
        inputEnergyRefreshRate.getValueFactory()
                .setValue(unit.getTag(Tags.ENERGY_REFRESH_RATE, Number.class).doubleValue());
    }

    private void loadHardpointsPage(Unit unit) {

    }

    private void loadSoundsPage(Unit unit) {

    }

    private void loadAbilitiesPage(Unit unit) {

    }

    private void loadCostsPage(Unit unit) {

    }

    private void loadDeathClonePage(Unit unit) {

    }

    private void setTagInCurrentUnit(String key, Object value) {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            if (unit != null) {
                unit.setTag(key, value);
            }
        }
    }

    private <T> T getTagInCurrentUnit(String key, Class<T> type) {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            if (unit != null) {
                return unit.getTag(key, type);
            }
        }
        return null;
    }

    // --------------------
    // Update Datamodels --
    // --------------------

    private void updateUnitModel() {
        if (currentUnitIndex >= 0) {
            Unit unit = units.get(currentUnitIndex);
            if (unit != null) {
                // Stop previous loading task
                if (modelLoadingTask != null && modelLoadingTask.isRunning()) {
                    modelLoadingTask.cancel(true);
                }
                if (modelLoadingNotificationID != null) {
                    ProgressNotificationManager.getInstance().removeNotification(modelLoadingNotificationID);
                }
                // Start new loading task
                modelLoadingNotificationID = UUID.randomUUID().toString();
                ProgressNotification notification = ProgressNotificationManager.getInstance()
                        .createNotification(modelLoadingNotificationID, "Loading %s".formatted(unit.getModelPath()));
                notification.setIndeterminate(false);
                modelLoadingTask = new Task<>() {
                    @Override
                    protected AlamoObjectFile call() throws Exception {
                        AlamoObjectFile result = null;
                        File models = FileUtil.findSubFile(Instance.project.data(), "Art", "Models");
                        // TODO: Is the model path really case sensitive?
                        // => Probably not because windows paths are not case sensitive
                        File modelFile = FileUtil.findSubFile(models, unit.getModelPath());
                        if (modelFile.exists()) {
                            AlamoParser parser = new AlamoParser();
                            parser.setProgressListener((current, max) -> Platform.runLater(() -> {
                                notification.setProgress((double) current / max);
                                notification.setMessage("%d / %d Bytes".formatted(current, max));
                            }));
                            result = parser.parse(new FileInputStream(modelFile));
                        }
                        Platform.runLater(() -> ProgressNotificationManager.getInstance()
                                .removeNotification(modelLoadingNotificationID));
                        return result;
                    }
                };
                modelLoadingTask.setOnSucceeded(event -> currentModel = modelLoadingTask.getValue());
                modelLoadingTask.setOnFailed(event -> {
                    log.error("Failed to load model for unit %s".formatted(unit.getName()));
                    log.error(new RuntimeException(modelLoadingTask.getException()));
                    Platform.runLater(() -> ProgressNotificationManager.getInstance()
                            .removeNotification(modelLoadingNotificationID));
                });
                new Thread(modelLoadingTask, "Model Loading Thread").start();
            }
        }
    }

    private void updateDamageValues() {
        if (damageCalculationTask != null && damageCalculationTask.isRunning()) {
            damageCalculationTask.cancel(true);
        }
        if (damageCalculationNotificationID != null) {
            ProgressNotificationManager.getInstance().removeNotification(damageCalculationNotificationID);
        }
        damageCalculationNotificationID = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(damageCalculationNotificationID, "Calculating Damage...");
        damageCalculationTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                Unit unit = units.get(currentUnitIndex);
                double hullDamage = 0;
                double shieldDamage = 0;
                double energyDamage = 0;
                // Damage by Hardpoints
                int current = 0;
                for (Hardpoint hardpoint : hardpoints.get(unit)) {
                    if (!HardpointTypes.isNoWeapon(hardpoint.getType())) {
                        Projectile proj = hardpoint.getFireProjectile();
                        if (proj != null) {
                            if (!proj.isExcluded()) {
                                // Force Damage Recalculation
                                hardpoint.recalculateDamagePerSecond(shootTime);
                                Damage dmg = proj.damage;
                                if (dmg != null) {
                                    hullDamage = hullDamage + dmg.getHullDamage();
                                    shieldDamage = shieldDamage + dmg.getShieldDamage();
                                    energyDamage = energyDamage + dmg.getEnergyDamage();
                                } else {
                                    log.message("Damage of HP " + hardpoint.getName() + " is null");
                                }
                            }
                        } else {
                            log.message(
                                    "Projectile of Hardpoint " + hardpoint.getName() + " is null, did you select the correct Projetiles files?");
                        }
                    }
                    current++;
                    final int finalCurrent = current;
                    Platform.runLater(() -> {
                        notification.setProgress((double) finalCurrent / hardpoints.get(unit).size());
                        notification.setMessage("Processing Hardpoint %d of %d".formatted(
                                finalCurrent, hardpoints.get(unit).size()));
                    });
                }
                updateDamagePerProjectile();
                // Finish Notification
                Platform.runLater(() -> {
                    notification.setProgress(1d);
                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(damageCalculationNotificationID);
                });
                // Damage by Abilities
                if (calculateAbilityDamage) {
                    for (UnitAbility abilityData : unit.getUnitAbilities()) {
                        hullDamage += abilityData.getDamage();
                        shieldDamage += abilityData.getDamage();
                    }
                }
                final double finalHullDamage = hullDamage;
                final double finalShieldDamage = shieldDamage;
                final double finalEnergyDamage = energyDamage;
                final double finalAverageDamage = (hullDamage + shieldDamage + (useEnergyDamage ? energyDamage : 0d)) / (useEnergyDamage ? 3d : 2d);
                Platform.runLater(() -> {
                    hullDamageProperty.set(finalHullDamage);
                    shieldDamageProperty.set(finalShieldDamage);
                    energyDamageProperty.set(finalEnergyDamage);
                    averageDamageProperty.set(finalAverageDamage);
                });
                return null;
            }
        };
        damageCalculationTask.setOnFailed(evt -> {
            log.error("Calculate Damage Task crashed:");
            log.error(new RuntimeException(damageCalculationTask.getException()));
        });

        new Thread(damageCalculationTask).start();
    }

    private void updateDamagePerProjectile() {
        ArrayList<String> projectiles = new ArrayList<>();
        damagePerProjectile.clear();
        // Hp Projectiles
        for (Hardpoint hardpoint : hardpoints.get(units.get(currentUnitIndex))) {
            Projectile projectile = hardpoint.getFireProjectile();
            if (projectile != null) {
                Damage dmg = projectile.getDamage();
                if (dmg != null) {
                    double hull = dmg.getHullDamage();
                    double shield = dmg.getShieldDamage();
                    if (!damagePerProjectile.containsKey(projectile.getName())) {
                        String entry = bundle.getString("uniteditor.armorDamage") + ";" + hull + "; "
                                + bundle.getString("uniteditor.shieldDamage") + ";" + shield;
                        damagePerProjectile.put(projectile.getName(), entry);
                    } else {
                        String entry = damagePerProjectile.get(projectile.getName());
                        String[] splitEntry = entry.split(";");
                        double hull2 = Double.parseDouble(splitEntry[1]) + hull;
                        double shield2 = Double.parseDouble(splitEntry[3]) + shield;
                        String entry2 = bundle.getString("uniteditor.armorDamage") + ";" + hull2 + "; "
                                + bundle.getString("uniteditor.shieldDamage") + ";" + shield2;
                        damagePerProjectile.replace(projectile.getName(), entry2);
                    }
                }
                if (!projectiles.contains(hardpoint.getProjectile()))
                    projectiles.add(hardpoint.getProjectile());
            }
        }
        projectileUsage.clear();
        for (String projectile : projectiles) {
            projectileUsage.add(projectile + "," + Collections.frequency(projectiles, projectile));
        }
    }

    private void updateHardpoints() {
        Unit unit = units.get(currentUnitIndex);
        List<Hardpoint> hardpoints = this.hardpoints.get(unit);
        // Update the count
        hardpointCountProperty.set(hardpoints.size());
        // Update the health
        double health = -1;
        for (Hardpoint hardpoint : hardpoints) {
            if (hardpoint.isTargetable() && hardpoint.isDestroyable()) {
                health += hardpoint.getHealth();
            }
        }
        totalHealthProperty.set(health);
        inputTacticalHealth.getValueFactory().setValue(health);
        inputTacticalHealth.setEditable(true);
        inputTacticalHealth.setDisable(health > 0);
    }

    private void reloadXMLFromFile() {
        xmlEditor.saveLastCursorPosition();
        xmlEditor.loadFile(file);
    }

    private void reloadUnitFromFile() {
        if (units != null) {
            for (Unit unit : units) {
                unit.dispose();
            }
        }
        String notificationID = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(notificationID, "Parsing Units...");
        // Parse units
        this.units = UnitParser.parseUnits(file, (current, count) -> Platform.runLater(() -> {
            notification.setMessage("Parsing Unit %d od %d".formatted(current, count));
            notification.setProgress((double) current / count);
        }));
        for (Consumer<Boolean> listener : changedCallback) {
            for (Unit unit : units) {
                unit.addChangedCallback(listener);
            }
        }
        // Parse the Hardpoints of each unit
        this.hardpoints = new HashMap<>();
        for (Unit unit : units) {
            List<Hardpoint> hardpoints = HardpointParser.parseUnitHardpoints(unit,
                    (msg, progress) -> Platform.runLater(() -> {
                        notification.setMessage(msg);
                        notification.setProgress(progress);
                    }));
            this.hardpoints.put(unit, hardpoints);
        }
        notification.setCompleted(true);
        ProgressNotificationManager.getInstance().removeNotification(notificationID);

        setCurrentUnitIndex(0);
        this.currentSubPageIndex = 0;
    }

    // ---------
    // Setter --
    // ---------

    private void setCurrentUnitIndex(int index) {
        if (index < 0 || index >= units.size()) {
            throw new IllegalArgumentException("Index out of bounds: " + index);
        }
        // Update only if changed
        if (index != currentUnitIndex) {
            currentUnitIndex = index;
            updateHardpoints();
            updateDamageValues();
            updateUnitModel();
        }
    }

    // -------------
    // FX Actions --
    // -------------

    @FXML
    private void removeTextId() {
        removeDATEntry(inputTextId.getText());
        displayTextId.setText("");
    }

    @FXML
    private void removeEncyclopediaText() {
        removeDATEntry(inputEncyclopediaText.getText());
        displayEncyclopediaText.setText("");
    }

    @FXML
    private void removeEncyclopediaUnitClass() {
        removeDATEntry(inputEncyclopediaUnitClass.getText());
        displayEncyclopediaUnitClass.setText("");
    }

    @FXML
    private void saveText() {
        setCursor(Cursor.WAIT);
        buttonSaveDAT.setDisable(true);
        final ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                DAT_NOTIFICATION, bundle.getString("notification.save_dat")
        );
        notification.setIndeterminate(true);
        new Thread(() -> {
            try {
                Instance.getLanguageCollection().saveToFile(msg ->
                        Platform.runLater(() -> notification.setMessage(msg))
                );
            } catch (Exception e) {
                Platform.runLater(() -> buttonSaveDAT.setDisable(false));
            }
            Platform.runLater(() -> {
                setCursor(Cursor.DEFAULT);
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(DAT_NOTIFICATION);
            });
        }, "Save DAT Thread").start();
    }

    @FXML
    private void selectModelFromAsset() {
        AssetChooser chooser = new AssetChooser(
                FileUtil.findSubFile(FileUtil.findSubFile(Instance.project.data(), "Art"), "Models"),
                ".alo",
                file -> {
                    try {
                        String header = AlamoParser.getHeader(file);
                        // Check for model Headers
                        if (List.of(AlamoParser.SKELETON, AlamoParser.MESH, AlamoParser.LIGHTS,
                                AlamoParser.OBJECTS_AND_PROXIES).contains(header)) {
                            return IconManager.getIcon("alo.svg", 50);
                        }
                    } catch (IOException e) {
                        // Ignore
                    }
                    return IconManager.getIcon("file.svg", 50);
                }
        );
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            if (unit != null) {
                chooser.setInitialAsset(unit.getModelPath());
            }
        }
        Optional<File> file = chooser.showAndWait();
        if (file.isPresent()) {
            String name = file.get().getName();
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                if (unit != null) {
                    unit.setModelPath(name);
                    displayModelName.setText(unit.getModelPath());
                }
            }
        }
    }

    @FXML
    private void addImageIcon() {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                bundle.getString("filechooser.tga_filter"), "*.TGA"));
        chooser.setTitle(bundle.getString("filechooser.choose_icon"));
        File file = chooser.showOpenDialog(null);
        if (file != null && file.exists()) {
            TGAFile tga = new TGAFile(file);
            BufferedImage img = tga.getImage(0, 0, tga.getWidth(), tga.getHeight());
            String key = file.getName().toUpperCase();
            Instance.getMegaTextureDirectory().addTexture(key, img);
            updateIconNames();
            inputIconName.setTextNoUpdate(key);
            buttonSaveMTD.setDisable(false);
        }
    }

    @FXML
    private void saveIcon() {
        setCursor(Cursor.WAIT);
        buttonSaveMTD.setDisable(true);
        final ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                MTD_NOTIFICATION, bundle.getString("notification.save_mtd")
        );
        notification.setIndeterminate(true);
        new Thread(() -> {
            try {
                Instance.getMegaTextureDirectory().saveFiles();
            } catch (Exception e) {
                Platform.runLater(() -> buttonSaveMTD.setDisable(false));
            }
            Platform.runLater(() -> {
                setCursor(Cursor.DEFAULT);
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(MTD_NOTIFICATION);
            });
        }, "Save MTD Thread").start();
    }

    // ---------
    // Editor --
    // ---------

    @Override
    public void loadFile(File file) {
        this.file = file;
        reloadXMLFromFile();
    }

    @Override
    public void save() {
        if (tabXML.isSelected()) {
            xmlEditor.save();
        }
        if (tabGUI.isSelected()) {
            for (Unit unit : units) {
                unit.updateFile(file, null);
            }
        }
    }

    @Override
    public void saveAs(File file) {
        if (tabXML.isSelected()) {
            xmlEditor.saveAs(file);
        }
        if (tabGUI.isSelected()) {
            for (Unit unit : units) {
                unit.updateFile(file, null);
            }
        }
        this.file = file;
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return (tabXML.isSelected() && xmlEditor.hasUnsavedChanges())
                || (tabGUI.isSelected() && units.stream().anyMatch(Unit::hasChanges));
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        file = null;
        units = null;
        xmlEditor.dispose();
    }

    @Override
    public void gotoLineColumn(int line, int column) {
        if (tabXML.isSelected()) {
            xmlEditor.gotoLineColumn(line, column);
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        xmlEditor.addOnUnsavedChangesListener(listener);
        changedCallback.add(listener);
    }
}
