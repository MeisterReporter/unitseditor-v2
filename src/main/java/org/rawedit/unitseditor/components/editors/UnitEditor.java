package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.cell.TextFieldTreeCell;
import javafx.scene.effect.Blend;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.ColorInput;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.converter.DefaultStringConverter;
import net.npe.tga.TGAFile;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.renderer.layered.LayerAnimation;
import org.rawedit.javafx.renderer.layered.LayerAnimationBuilder;
import org.rawedit.javafx.renderer.layered.LayerRenderer;
import org.rawedit.javafx.renderer.layered.RenderLayer;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.cells.HardpointListCell;
import org.rawedit.unitseditor.components.cells.ProblemListCell;
import org.rawedit.unitseditor.components.cells.PropertyChangeListCell;
import org.rawedit.unitseditor.components.dialog.AssetChooser;
import org.rawedit.unitseditor.components.dialog.MultiHardpointDialog;
import org.rawedit.unitseditor.components.dialog.ReplaceInHardpointsDialog;
import org.rawedit.unitseditor.components.model.NoSelectionModel;
import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.data.OneOf;
import org.rawedit.unitseditor.data.PropertyChange;
import org.rawedit.unitseditor.data.SeparatedList;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointData;
import org.rawedit.unitseditor.hardpoints.HardpointParser;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.Inaccuracy;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitCategory;
import org.rawedit.unitseditor.unit.UnitParser;
import org.rawedit.unitseditor.unit.UnitType;
import org.rawedit.unitseditor.unit.abilities.UnitAbility;
import org.rawedit.unitseditor.util.CustomMath;
import org.rawedit.unitseditor.util.FXUtil;
import org.rawedit.unitseditor.util.ImageUtil;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Element;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * DOCUMENT ME!
 * <p>
 * Things to do:
 * <ul>
 *     <li>Sidepanel for Damage Calculation</li>
 * </ul>
 */
public class UnitEditor extends HBox implements Editor {

    public static final String DAT_NOTIFICATION = "SAVING_DAT_ENTRIES";
    public static final String MTD_NOTIFICATION = "SAVING_MTD_ENTRIES";

    private static final Logger log = Logger.getClientInstance();

    private ResourceBundle bundle;

    // -------------
    // Components --
    // -------------

    private final List<SidebarItem> sidebarItems = new ArrayList<>();
    private final List<Node> bottomBarItems = new ArrayList<>();
    private final List<TreeItem<String>> editableItems = new ArrayList<>();

    private LayerRenderer rendererSpeed;
    private RenderLayer layerSpaceSpeed;
    private RenderLayer layerFlightPath;
    private RenderLayer layerIsdTop;
    private LayerRenderer rendererBank;
    private RenderLayer layerSpaceBank;
    private RenderLayer layerIsdBack;

    private ListView<PropertyChange<String, String>> changedPropertiesListView;
    private ListView<OneOf<DisplayableProblem, String>> problemsListView;
    private Label problemsNumberLabel;

    // ------------------
    // FXML Components --
    // ------------------

    @FXML
    private TabPane tabPane;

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
    @FXML
    private Spinner<Double> inputMaxSpeed;
    @FXML
    private Spinner<Double> inputMaxTurnRate;
    @FXML
    private ImageView displaySpeedAndTurn;
    @FXML
    private CheckBox inputHyperspace;
    @FXML
    private Spinner<Double> inputHyperspaceSpeed;
    @FXML
    private Spinner<Double> inputBankTurnAngle;
    @FXML
    private Spinner<Double> inputMaxRollRate;
    @FXML
    private ImageView displayBankRoll;
    @FXML
    private ComboBox<String> inputSpaceLayer;
    @FXML
    private Spinner<Double> inputLayerZAdjust;
    // Hardpoints
    @FXML
    private VBox pageHardpoints;
    @FXML
    private ListView<Hardpoint> displayHardpoints;
    @FXML
    private TextField searchInHardpoint;
    @FXML
    private Button previousSearchButton;
    @FXML
    private Button nextSearchButton;
    @FXML
    private Label displaySearchResult;
    // Sounds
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
    // Bottom Bar
    private Label bbTotalHealth;
    private Label bbTotalHardpoints;
    private Label bbHullDamage;
    private Label bbShieldDamage;
    private Label bbEnergyDamage;
    private Label bbAverageDamage;

    // -------------
    // Attributes --
    // -------------

    private final ArrayList<Consumer<Boolean>> changedCallback = new ArrayList<>();
    private final ArrayList<String> projectileUsage = new ArrayList<>();
    private final HashMap<String, String> damagePerProjectile = new HashMap<>();
    private final List<Hardpoint> foundHardpoints = new ArrayList<>();

    private UnitEditorSettings settings;

    private File file;

    private List<? extends Unit> units;
    private Map<Unit, List<Hardpoint>> hardpoints;

    private Task<Void> damageCalculationTask;
    private String damageCalculationNotificationID;

    private int currentUnitIndex = -1;
    private int currentSubPageIndex = -1;
    private int searchIndex = 0;

    private final IntegerProperty hardpointCountProperty = new SimpleIntegerProperty(null, "hardpointCount", -1);
    private final DoubleProperty totalHealthProperty = new SimpleDoubleProperty(null, "totalHealth", -1);
    private final DoubleProperty hullDamageProperty = new SimpleDoubleProperty(null, "hullDamage", -1);
    private final DoubleProperty shieldDamageProperty = new SimpleDoubleProperty(null, "shieldDamage", -1);
    private final DoubleProperty energyDamageProperty = new SimpleDoubleProperty(null, "energyDamage", -1);
    private final DoubleProperty averageDamageProperty = new SimpleDoubleProperty(null, "averageDamage", -1);

    private boolean useEnergyDamage = false;
    private boolean calculateAbilityDamage = true;
    private float shootTime = 1f;

    private boolean doNotParse = false;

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

    @SuppressWarnings("unchecked")
    private void initialize() {
        // Load default Settings
        settings = SettingsManager.getInstance().getProject(UnitEditorSettings.class);
        loadSettings();
        // Init Renderer
        rendererSpeed = new LayerRenderer(100, 100);
        rendererSpeed.setOnFrameCallback(() -> displaySpeedAndTurn.setImage(rendererSpeed.snapshot()));
        Image space = new Image("org/rawedit/unitseditor/assets/space.png");
        layerSpaceSpeed = new RenderLayer(space);
        layerSpaceSpeed.setLooping(true);
        layerSpaceSpeed.getTransform().setScale(2);
        layerFlightPath = new RenderLayer();
        layerFlightPath.setVisible(false);
        layerIsdTop = new RenderLayer(new Image("org/rawedit/unitseditor/assets/isd_top.png"));
        layerIsdTop.getTransform().setScale(0.5);
        layerIsdTop.getTransform().setPosition(0, 0);
        rendererSpeed.addLayer(layerSpaceSpeed);
        rendererSpeed.addLayer(layerFlightPath);
        rendererSpeed.addLayer(layerIsdTop);
        rendererBank = new LayerRenderer(100, 100);
        rendererBank.setOnFrameCallback(() -> displayBankRoll.setImage(rendererBank.snapshot()));
        layerSpaceBank = new RenderLayer(space);
        layerSpaceBank.setLooping(true);
        layerIsdBack = new RenderLayer(new Image("org/rawedit/unitseditor/assets/isd_back.png"));
        layerIsdBack.getTransform().setPivotCenter();
        rendererBank.addLayer(layerSpaceBank);
        rendererBank.addLayer(layerIsdBack);
        // Initialize basic components
        xmlEditor = new XMLEditor();
        tabXML.setContent(xmlEditor);
        tabXML.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                if (hasUnsavedChangesInUnits()) {
                    boolean returnEarly = shouldSaveChangedUnits();
                    if (returnEarly) return;
                }
                if (!doNotParse) {
                    reloadXMLFromFile();
                } else {
                    doNotParse = false;
                }
            }
        });
        tabGUI.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                if (xmlEditor.hasUnsavedChanges()) {
                    boolean returnEarly = shouldSaveChangedXML();
                    if (returnEarly) return;
                }
                if (!doNotParse) {
                    reloadUnitFromFile();
                    updateGUI();
                    if (currentSubPageIndex >= 0 && currentUnitIndex >= 0) {
                        selectUnitAndPage(units.get(currentUnitIndex), currentSubPageIndex);
                    }
                } else {
                    doNotParse = false;
                }
            }
        });
        fileLayout.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        fileLayout.setOnMouseClicked(this::onGUIUnitSelected);
        fileLayout.addEventFilter(MouseEvent.ANY, event -> {
            if (event.isPopupTrigger()) {
                TreeCell<String> pickResult = null;
                if (event.getPickResult().getIntersectedNode() instanceof TreeCell) {
                    pickResult = (TreeCell<String>) event.getPickResult().getIntersectedNode();
                } else {
                    Node n = event.getPickResult().getIntersectedNode();
                    while (n != null) {
                        if (n instanceof TreeCell<?> cell) {
                            pickResult = (TreeCell<String>) cell;
                            break;
                        }
                        n = n.getParent();
                    }
                }
                if (pickResult != null) {
                    fileLayout.getSelectionModel().select(pickResult.getTreeItem());
                    fileLayout.setContextMenu(createContextMenu());
                }
            }
        });
        fileLayout.setEditable(true);
        fileLayout.setCellFactory(tv -> new TextFieldTreeCell<>(new DefaultStringConverter()) {
            @Override
            public void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setEditable(editableItems.contains(getTreeItem()));
            }
        });
        fileLayout.setOnEditCommit(event -> {
            TreeItem<String> editedItem = event.getTreeItem();
            String value = event.getNewValue();
            int idx = editableItems.indexOf(editedItem);
            int hardpointIdx = idx - 1;
            if (hardpointIdx >= 0) {
                Unit unit = units.get(currentUnitIndex);
                Hardpoint hp = hardpoints.get(unit).get(hardpointIdx);
                hp.setName(value);
            } else {
                for (Unit unit : this.units) {
                    unit.setRoot(value);
                }
            }
            editedItem.setValue(value);
        });
        // Bind Properties
        totalHealthProperty.addListener((obs, oldVal, newVal) -> {
            totalHealth.setText(bundle.getString("uniteditor.label.total_health").formatted(newVal));
            bbTotalHealth.setText(bundle.getString("uniteditor.label.total_health").formatted(newVal));
        });
        hardpointCountProperty.addListener((obs, oldVal, newVal) -> {
            totalHardpoints.setText(bundle.getString("uniteditor.label.hardpoint_count").formatted(newVal));
            bbTotalHardpoints.setText(bundle.getString("uniteditor.label.hardpoint_count").formatted(newVal));
        });
        hullDamageProperty.addListener((obs, oldVal, newVal) -> {
            hullDamage.setText(bundle.getString("uniteditor.label.hull_damage").formatted(newVal));
            bbHullDamage.setText(bundle.getString("uniteditor.label.hull_damage").formatted(newVal));
        });
        shieldDamageProperty.addListener((obs, oldVal, newVal) -> {
            shieldDamage.setText(bundle.getString("uniteditor.label.shield_damage").formatted(newVal));
            bbShieldDamage.setText(bundle.getString("uniteditor.label.shield_damage").formatted(newVal));
        });
        energyDamageProperty.addListener((obs, oldVal, newVal) -> {
            energyDamage.setText(bundle.getString("uniteditor.label.energy_damage").formatted(newVal));
            bbEnergyDamage.setText(bundle.getString("uniteditor.label.energy_damage").formatted(newVal));
        });
        averageDamageProperty.addListener((obs, oldVal, newVal) -> {
            averageDamage.setText(bundle.getString("uniteditor.label.average_damage").formatted(newVal));
            bbAverageDamage.setText(bundle.getString("uniteditor.label.average_damage").formatted(newVal));
        });
        displayHardpoints.setSelectionModel(new NoSelectionModel<>());
        // Initialize main GUI
        initGUI();
        initSidebarItems();
        initBottomBarItems();
    }

    // ──────────────
    // Creating UI ──
    // ──────────────

    private void initGUI() {
        // ---------------
        // General Page --
        // ---------------
        // Unit Type
        inputUnitTag.getItems().clear();
        inputUnitTag.getItems().addAll(UnitType.unitTypes);
        inputUnitTag.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                if (unit != null) {
                    unit.setType(newVal);
                    updateGUIForCurrentUnit();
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

        inputMaxSpeed.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputMaxSpeed.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.MAX_SPEED, newVal);
            updateSpeedRenderer();
        });
        inputMaxTurnRate.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 0.1, 0.01));
        inputMaxTurnRate.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.MAX_RATE_OF_TURN, newVal);
            updateSpeedRenderer();
        });
        inputHyperspace.selectedProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.HYPERSPACE, new EaWBoolean(newVal, EaWBoolean.Variant.YES_NO));
        });
        inputHyperspaceSpeed.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputHyperspaceSpeed.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.HYPERSPACE_SPEED, newVal);
        });

        inputBankTurnAngle.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 5, 0.1));
        inputBankTurnAngle.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.BANK_TURN_ANGLE, newVal);
            updateBankRenderer();
        });
        inputMaxRollRate.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 0.1, 0.01));
        inputMaxRollRate.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.MAX_RATE_OF_ROLL, newVal);
            updateBankRenderer();
        });

        inputSpaceLayer.getItems().clear();
        inputSpaceLayer.getItems().addAll(UnitCategory.categories);
        inputSpaceLayer.getSelectionModel().select(0);
        inputSpaceLayer.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.SPACE_LAYER, newVal);
        });
        inputLayerZAdjust.setValueFactory(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 0.1, 0.01));
        inputLayerZAdjust.valueProperty().addListener((obs, oldVal, newVal) -> {
            setTagInCurrentUnit(Tags.LAYER_Z_ADJUST, newVal);
        });
        // -------------
        // Hardpoints --
        // -------------
        displayHardpoints.setCellFactory(view -> new HardpointListCell());

        searchInHardpoint.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null || newVal.isEmpty()) {
                foundHardpoints.clear();
                displaySearchResult.setText("");
                nextSearchButton.setDisable(false);
                previousSearchButton.setDisable(false);
                return;
            }
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                List<Hardpoint> hps = hardpoints.get(unit);
                foundHardpoints.clear();
                foundHardpoints.addAll(hps.stream().filter(h -> h.getName().contains(newVal)).toList());
                nextSearchButton.setDisable(foundHardpoints.isEmpty());
                previousSearchButton.setDisable(foundHardpoints.isEmpty());
                searchIndex = 0;
                if (foundHardpoints.isEmpty()) {
                    displaySearchResult.setText("No Hardpoints Matching '%s'".formatted(newVal));
                } else {
                    updateFoundHardpointsDisplay();
                    Hardpoint first = foundHardpoints.get(searchIndex);
                    displayHardpoints.scrollTo(first);
                }
            }
        });
    }

    private void initSidebarItems() {
        // ────────────────
        // Changes Panel ──
        // ────────────────
        ToggleButton infoButton = new ToggleButton();
        infoButton.getStyleClass().add("icon-button");
        infoButton.setStyle("-fx-padding: 4;");
        SvgImageView svgInfo = new SvgImageView();
        svgInfo.setFitWidth(16);
        svgInfo.setFitHeight(16);
        svgInfo.setPath("/org/rawedit/unitseditor/assets/icons/track_changes.svg");
        infoButton.setGraphic(svgInfo);
        infoButton.setTooltip(new Tooltip(bundle.getString("uniteditor.sidebar.property_changes")));

        VBox boxInfo = new VBox();
        boxInfo.setPadding(new Insets(8));
        boxInfo.setSpacing(8);
        Label titleInfo = new Label(bundle.getString("uniteditor.sidebar.property_changes"));
        titleInfo.getStyleClass().add("page-header");
        boxInfo.getChildren().add(titleInfo);
        changedPropertiesListView = new ListView<>();
        changedPropertiesListView.setCellFactory(view -> new PropertyChangeListCell<>());
        VBox.setVgrow(changedPropertiesListView, Priority.ALWAYS);
        boxInfo.getChildren().add(changedPropertiesListView);

        SidebarItem infoItem = new SidebarItem(infoButton, boxInfo, SidebarItem.RIGHT);
        this.sidebarItems.add(infoItem);

        // ─────────────────
        // Problems Panel ──
        // ─────────────────

        ToggleButton problemsButton = new ToggleButton();
        problemsButton.getStyleClass().add("icon-button");
        problemsButton.setStyle("-fx-padding: 4;");
        AnchorPane graphic = new AnchorPane();
        SvgImageView svgProblems = new SvgImageView();
        svgProblems.setFitWidth(16);
        svgProblems.setFitHeight(16);
        svgProblems.setPath("/org/rawedit/unitseditor/assets/icons/alert.svg");
        AnchorPane.setTopAnchor(svgProblems, 0.0);
        AnchorPane.setLeftAnchor(svgProblems, 0.0);
        AnchorPane.setRightAnchor(svgProblems, 0.0);
        AnchorPane.setBottomAnchor(svgProblems, 0.0);
        graphic.getChildren().add(svgProblems);
        problemsNumberLabel = new Label();
        problemsNumberLabel.getStyleClass().add("badge");
        problemsNumberLabel.setVisible(false);
        problemsNumberLabel.setText("");
        problemsNumberLabel.setTextAlignment(TextAlignment.CENTER);
        problemsNumberLabel.setAlignment(Pos.CENTER);
        AnchorPane.setTopAnchor(problemsNumberLabel, -5.0);
        AnchorPane.setRightAnchor(problemsNumberLabel, -5.0);
        graphic.getChildren().add(problemsNumberLabel);
        problemsButton.setGraphic(graphic);
        problemsButton.setTooltip(new Tooltip(bundle.getString("uniteditor.sidebar.problems")));

        VBox boxProblems = new VBox();
        boxProblems.setPadding(new Insets(8));
        boxProblems.setSpacing(8);
        Label titleProblems = new Label(bundle.getString("uniteditor.sidebar.problems"));
        titleProblems.getStyleClass().add("page-header");
        boxProblems.getChildren().add(titleProblems);
        problemsListView = new ListView<>();
        problemsListView.setCellFactory(view -> new ProblemListCell());
        problemsListView.setOnMouseClicked(evt -> {
            OneOf<DisplayableProblem, String> item = problemsListView.getSelectionModel().getSelectedItem();
            if (item != null && item.hasA()) {
                inspectProblem(item.getA());
            }
        });
        VBox.setVgrow(problemsListView, Priority.ALWAYS);
        boxProblems.getChildren().add(problemsListView);

        SidebarItem problemsItem = new SidebarItem(problemsButton, boxProblems, SidebarItem.RIGHT);
        this.sidebarItems.add(problemsItem);

        // ─────────────────
        // Settings Panel ──
        // ─────────────────
        ToggleButton settingsButton = new ToggleButton();
        settingsButton.getStyleClass().add("icon-button");
        settingsButton.setStyle("-fx-padding: 4;");
        SvgImageView svgSettings = new SvgImageView();
        svgSettings.setFitWidth(16);
        svgSettings.setFitHeight(16);
        svgSettings.setPath("/org/rawedit/unitseditor/assets/icons/settings.svg");
        settingsButton.setGraphic(svgSettings);
        settingsButton.setTooltip(new Tooltip(bundle.getString("uniteditor.sidebar.settings")));

        VBox settings = new VBox(8);
        settings.setPadding(new Insets(8));
        Label labelSettingsTitle = new Label(bundle.getString("uniteditor.sidebar.settings"));
        labelSettingsTitle.getStyleClass().add("page-header");
        settings.getChildren().add(labelSettingsTitle);
        ScrollPane settingsScroll = new ScrollPane();
        settingsScroll.setFitToWidth(true);
        VBox.setVgrow(settingsScroll, Priority.ALWAYS);
        settings.getChildren().add(settingsScroll);

        VBox options = new VBox(8);
        settingsScroll.setContent(options);
        Label labelCalculation = new Label(bundle.getString("uniteditor.sidebar.settings.damage_calc"));
        labelCalculation.getStyleClass().add("section-header");

        HBox shootTimeContainer = new HBox(8);
        shootTimeContainer.setPadding(new Insets(8));
        shootTimeContainer.setAlignment(Pos.CENTER_LEFT);
        Spinner<Double> shootTimeInput = FXUtil.createDoubleSpinner(
                0, Float.MAX_VALUE,
                this.shootTime >= 60 ? this.shootTime / 60f : this.shootTime,
                1
        );
        shootTimeInput.setPrefWidth(75);
        ComboBox<String> shootTimeFormat = new ComboBox<>(FXCollections.observableArrayList(
                bundle.getString("uniteditor.sidebar.settings.seconds"),
                bundle.getString("uniteditor.sidebar.settings.minutes")
        ));
        shootTimeFormat.getSelectionModel().select(this.shootTime >= 60 ? 1 : 0);
        shootTimeContainer.getChildren().addAll(
                new Label(bundle.getString("uniteditor.sidebar.settings.shoot_time")),
                shootTimeInput,
                shootTimeFormat
        );
        shootTimeInput.getValueFactory().valueProperty().addListener(obs -> {
            double factor = shootTimeFormat.getSelectionModel().getSelectedIndex() == 0 ? 1 : 60;
            this.shootTime = (float) (shootTimeInput.getValue() * factor);
            this.settings.set(UnitEditorSettings.KEY_CALC_SHOOT_TIME, this.shootTime);
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });
        shootTimeFormat.valueProperty().addListener(obs -> {
            double factor = shootTimeFormat.getSelectionModel().getSelectedIndex() == 0 ? 1 : 60;
            this.shootTime = (float) (shootTimeInput.getValue() * factor);
            this.settings.set(UnitEditorSettings.KEY_CALC_SHOOT_TIME, this.shootTime);
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });

        HBox armorTypeContainer = new HBox(8);
        armorTypeContainer.setPadding(new Insets(8));
        armorTypeContainer.setAlignment(Pos.CENTER_LEFT);
        ComboBox<String> armorType = new ComboBox<>(
                FXCollections.observableArrayList(GameConstants.getDATypeData().getArmor())
        );
        armorType.setPrefWidth(150);
        armorType.getSelectionModel().select(this.settings.getString(UnitEditorSettings.KEY_CALC_ARMOR));
        armorType.getSelectionModel().selectedItemProperty().addListener(obs -> {
            this.settings.set(UnitEditorSettings.KEY_CALC_ARMOR, armorType.getSelectionModel().getSelectedItem());
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });
        armorTypeContainer.getChildren().addAll(
                new Label(bundle.getString("uniteditor.sidebar.settings.armor_type")),
                armorType
        );
        HBox shieldTypeContainer = new HBox(8);
        shieldTypeContainer.setPadding(new Insets(8));
        shieldTypeContainer.setAlignment(Pos.CENTER_LEFT);
        ComboBox<String> shieldType = new ComboBox<>(
                FXCollections.observableArrayList(GameConstants.getDATypeData().getArmor())
        );
        shieldType.setPrefWidth(150);
        shieldType.getSelectionModel().select(this.settings.getString(UnitEditorSettings.KEY_CALC_SHIELD));
        shieldType.getSelectionModel().selectedItemProperty().addListener(obs -> {
            this.settings.set(UnitEditorSettings.KEY_CALC_SHIELD, shieldType.getSelectionModel().getSelectedItem());
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });
        shieldTypeContainer.getChildren().addAll(
                new Label(bundle.getString("uniteditor.sidebar.settings.shield_type")),
                shieldType
        );

        options.getChildren().addAll(labelCalculation, shootTimeContainer, armorTypeContainer, shieldTypeContainer);
        options.getChildren().add(new Separator());

        CheckBox legacyMode = new CheckBox(bundle.getString("uniteditor.sidebar.settings.legacy_mode"));
        legacyMode.setSelected(this.settings.getBool(UnitEditorSettings.KEY_CALC_LEGACY));
        legacyMode.selectedProperty().addListener(obs -> {
            this.settings.set(UnitEditorSettings.KEY_CALC_LEGACY, legacyMode.isSelected());
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });
        CheckBox energyDamage = new CheckBox(bundle.getString("uniteditor.sidebar.settings.energy_damage"));
        energyDamage.setSelected(this.settings.getBool(UnitEditorSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE));
        energyDamage.selectedProperty().addListener(obs -> {
            this.settings.set(UnitEditorSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE, energyDamage.isSelected());
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });

        options.getChildren().addAll(legacyMode, energyDamage);
        options.getChildren().add(new Separator());

        HBox excludedProjectilesHeader = new HBox(8);
        excludedProjectilesHeader.setPadding(new Insets(8));
        excludedProjectilesHeader.setAlignment(Pos.CENTER_LEFT);
        AutocompletionTextField projectileToAdd = new AutocompletionTextField();
        projectileToAdd.getEntries().addAll(Instance.getProjectileData().getAllProjectileNames());
        Button addProjectile = new Button("+");
        Button removeProjectile = new Button("-");
        excludedProjectilesHeader.getChildren().addAll(projectileToAdd, addProjectile, removeProjectile);
        ListView<String> excludedProjectilesList = new ListView<>();
        excludedProjectilesList.setMinHeight(0);
        excludedProjectilesList.setMinWidth(0);
        excludedProjectilesList.setPrefHeight(ListView.USE_COMPUTED_SIZE);
        excludedProjectilesList.getItems().addAll(
                this.settings.getList(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, String.class)
        );
        addProjectile.setOnAction(evt -> {
            excludedProjectilesList.getItems().add(projectileToAdd.getText());
            this.settings.set(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES,
                    new ArrayList<>(excludedProjectilesList.getItems()));
            this.settings.save();
            loadSettings();
            updateDamageValues();
        });
        removeProjectile.setOnAction(evt -> {
            if (excludedProjectilesList.getSelectionModel().getSelectedItem() != null) {
                boolean success = excludedProjectilesList.getItems()
                        .remove(excludedProjectilesList.getSelectionModel().getSelectedItem());
                if (success) {
                    this.settings.set(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES,
                            new ArrayList<>(excludedProjectilesList.getItems()));
                    this.settings.save();
                    loadSettings();
                    updateDamageValues();
                }
            }
        });
        Label labelExcludedProjectiles = new Label(bundle.getString("uniteditor.sidebar.settings.excluded_projectile"));
        labelExcludedProjectiles.getStyleClass().add("section-header");
        Label labelExcludedProjectilesAdvice = new Label(
                bundle.getString("uniteditor.sidebar.settings.excluded_projectile.advice")
        );
        labelExcludedProjectilesAdvice.setWrapText(true);
        options.getChildren().addAll(
                labelExcludedProjectiles,
                labelExcludedProjectilesAdvice,
                excludedProjectilesHeader,
                excludedProjectilesList
        );

        options.widthProperty().addListener((obs, oldVal, newVal) -> {
            labelExcludedProjectilesAdvice.setPrefWidth(newVal.doubleValue() - 16);
        });

        SidebarItem settingsItem = new SidebarItem(settingsButton, settings, SidebarItem.RIGHT);
        this.sidebarItems.add(settingsItem);
    }

    private void initBottomBarItems() {
        bbTotalHealth = new Label();
        bbTotalHealth.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbTotalHealth, Priority.ALWAYS);
        bbTotalHardpoints = new Label();
        bbTotalHardpoints.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbTotalHardpoints, Priority.ALWAYS);
        bbHullDamage = new Label();
        bbHullDamage.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbHullDamage, Priority.ALWAYS);
        bbShieldDamage = new Label();
        bbShieldDamage.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbShieldDamage, Priority.ALWAYS);
        bbEnergyDamage = new Label();
        bbEnergyDamage.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbEnergyDamage, Priority.ALWAYS);
        bbAverageDamage = new Label();
        bbAverageDamage.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bbAverageDamage, Priority.ALWAYS);

        bottomBarItems.addAll(List.of(
                bbTotalHealth, new Separator(Orientation.VERTICAL),
                bbTotalHardpoints, new Separator(Orientation.VERTICAL),
                bbHullDamage, new Separator(Orientation.VERTICAL),
                bbShieldDamage, new Separator(Orientation.VERTICAL),
                bbEnergyDamage, new Separator(Orientation.VERTICAL),
                bbAverageDamage
        ));
    }

    @SuppressWarnings("unchecked")
    private ContextMenu createContextMenu() {
        TreeItem<String> selectedItem = fileLayout.getSelectionModel().getSelectedItem();
        if (editableItems.contains(selectedItem)) {
            ContextMenu menu = new ContextMenu();

            MenuItem renameItem = new MenuItem(bundle.getString("uniteditor.hardpoint.menu.rename"));
            renameItem.setOnAction(evt -> {
                fileLayout.edit(selectedItem);
            });
            menu.getItems().add(renameItem);

            // If is hardpoint item add specific options
            if (selectedItem.getParent() != null
                    && selectedItem.getParent().getValue().equalsIgnoreCase("Hardpoints")) {
                // ---------
                // Remove --
                // ---------
                MenuItem deleteItem = new MenuItem(bundle.getString("uniteditor.hardpoint.menu.remove"));
                deleteItem.setOnAction(evt -> {
                    List<TreeItem<String>> selected = fileLayout.getSelectionModel().getSelectedItems();
                    if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                        Unit unit = units.get(currentUnitIndex);
                        List<String> hardpoints = (List<String>) unit.getTag(Tags.HARDPOINTS, List.class);
                        List<Hardpoint> hps = this.hardpoints.get(unit);
                        // Delete Operation
                        for (TreeItem<String> item : selected) {
                            String content = item.getValue();
                            hardpoints.remove(content);
                            for (Hardpoint hp : hps) {
                                if (hp.getName().equals(content)) {
                                    hps.remove(hp);
                                    break;
                                }
                            }
                        }
                        unit.setTag(Tags.HARDPOINTS, hardpoints);
                        // Update
                        updateGUI();
                        loadHardpointsPage(unit);
                    }
                });
                // ---------
                // Insert --
                // ---------
                MenuItem insertItem = new MenuItem(bundle.getString("uniteditor.hardpoint.menu.insert_after"));
                insertItem.setOnAction(evt -> {
                    List<TreeItem<String>> selected = fileLayout.getSelectionModel().getSelectedItems();
                    if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                        Unit unit = units.get(currentUnitIndex);
                        int index = unit.getTag(Tags.HARDPOINTS, List.class).indexOf(selected.getLast().getValue());
                        createHardpointDialog(index + 1);
                        // Update performed by createHardpointDialog after creation
                    }
                });
                // ----------
                // Replace --
                // ----------
                MenuItem replaceTag = new MenuItem(bundle.getString("uniteditor.hardpoint.menu.replace_tag"));
                replaceTag.setOnAction(evt -> {
                    List<TreeItem<String>> selected = fileLayout.getSelectionModel().getSelectedItems();
                    if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                        List<String> hardpointNames = selected.stream().map(TreeItem::getValue).toList();
                        Unit unit = units.get(currentUnitIndex);
                        List<Hardpoint> hardpoints = this.hardpoints.get(unit);
                        List<Hardpoint> selectedHardpoints = hardpoints.stream()
                                .filter(h -> hardpointNames.contains(h.getName()))
                                .toList();
                        ReplaceInHardpointsDialog dialog = new ReplaceInHardpointsDialog(
                                unit.getModel().getBones(), selectedHardpoints
                        );
                        dialog.showAndWait().ifPresent(changes -> {
                            // Replace
                            for (ReplaceInHardpointsDialog.HardpointChange change : changes) {
                                Hardpoint hardpoint = change.getHardpoint();
                                if (change.getTag().equalsIgnoreCase("Name")) {
                                    hardpoint.setName((String) change.getNewValue());
                                } else if (change.getTag().equalsIgnoreCase(Tags.FIRE_INACCURACY_DISTANCE)) {
                                    List<Inaccuracy> inaccuracies = (List<Inaccuracy>) change.getNewValue();
                                    inaccuracies = inaccuracies.stream().filter(i -> i.getInaccuracy() > 0).toList();
                                    hardpoint.setFireInaccuracies(inaccuracies);
                                } else if (change.getTag().equalsIgnoreCase(Tags.FIRE_PROJECTILE_TYPE)) {
                                    String projectileName = (String) change.getNewValue();
                                    hardpoint.setProjectile(projectileName);
                                    hardpoint.setFireProjectile(Instance.getProjectileData().loadProjectileByName(
                                            projectileName, hardpoint.getProblems()
                                    ));
                                } else {
                                    hardpoint.setTag(change.getTag(), change.getNewValue());
                                }
                                hardpoint.validate(null);
                            }
                            // Update
                            updateGUI();
                            loadHardpointsPage(unit);
                        });
                    }
                });
                // -------
                // Copy --
                // -------
                MenuItem copyTag = new MenuItem(bundle.getString("uniteditor.hardpoint.menu.copy_tag"));
                copyTag.setOnAction(evt -> {
                    List<TreeItem<String>> selected = fileLayout.getSelectionModel().getSelectedItems();
                    if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                        List<String> hardpointNames = selected.stream().map(TreeItem::getValue).toList();
                        Unit unit = units.get(currentUnitIndex);
                        List<Hardpoint> hardpoints = this.hardpoints.get(unit);
                        List<Hardpoint> selectedHardpoints = hardpoints.stream()
                                .filter(h -> hardpointNames.contains(h.getName()))
                                .toList();
                        boolean success = copyTagInTag(selectedHardpoints);
                        if (success) {
                            // Update
                            updateGUI();
                            loadHardpointsPage(unit);
                        }
                    }
                });
                menu.getItems().addAll(deleteItem, insertItem, replaceTag, copyTag);
            }
            return menu;
        }
        return null;
    }

    // ──────────────
    // Updating UI ──
    // ──────────────

    private void updateGUI() {
        Element rootElement = UnitParser.getRoot(file);
        if (rootElement != null) {
            TreeItem<String> root = new TreeItem<>(rootElement.getTagName());
            fileLayout.setRoot(root);
            editableItems.clear();
            editableItems.add(root);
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
                if (i == currentUnitIndex) {
                    unitItem.setExpanded(true);
                    // Hardpoint page selected
                    if (currentSubPageIndex == 2) {
                        TreeItem<String> hardpoints = unitItem.getChildren().get(2);
                        hardpoints.setExpanded(true);
                        for (Hardpoint hp : this.hardpoints.get(this.units.get(currentUnitIndex))) {
                            TreeItem<String> item = new TreeItem<>(hp.getName());
                            hardpoints.getChildren().add(item);
                            editableItems.add(item);
                        }
                    }
                }
                root.getChildren().add(unitItem);
            }
            root.setExpanded(true);
        }
        updateGUIForCurrentUnit();
    }

    /**
     * Updated UI Elements that depend on the current unit's properties. It should be called whenever a depending
     * property changed.
     */
    private void updateGUIForCurrentUnit() {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            inputSpaceLayer.setVisible(unit.isSpace());
            inputSpaceLayer.setManaged(unit.isSpace());
            updateChangesForCurrentUnit();
            updateProblemsForCurrentUnit();
        }
    }

    private void updateChangesForCurrentUnit() {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            List<Hardpoint> hardpoints = this.hardpoints.get(unit);
            changedPropertiesListView.getItems().clear();
            List<Object> objects = new ArrayList<>(hardpoints.size() + 1);
            objects.add(unit);
            objects.addAll(hardpoints);
            for (Object obj : objects) {
                List<String> changes = obj instanceof Unit u ? u.getChanges() : ((Hardpoint) obj).getChanges();
                if (changes.isEmpty()) continue;
                // Which object was changed
                if (obj instanceof Unit u) {
                    changedPropertiesListView.getItems().add(PropertyChange.of(
                            "",
                            "Unit: " + u.getName(),
                            null
                    ));
                } else {
                    Hardpoint h = (Hardpoint) obj;
                    changedPropertiesListView.getItems().add(PropertyChange.of(
                            "/org/rawedit/unitseditor/assets/icons/hardpoint.png",
                            h.getName(),
                            null
                    ));
                }
                // Which properties were changed
                for (String property : changes) {
                    PropertyChange<String, String> change;
                    if (property.equalsIgnoreCase(">Name<")) {
                        change = PropertyChange.of(
                                "Name",
                                obj instanceof Unit u ? u.getName() : ((Hardpoint) obj).getName()
                        );
                    } else if (property.equalsIgnoreCase(">Unit Type<")) {
                        change = PropertyChange.of(
                                "Unit Type",
                                unit.getType()
                        );
                    } else if (property.equalsIgnoreCase(">Root<")) {
                        change = PropertyChange.of(
                                "Root",
                                unit.getRoot()
                        );
                    } else {
                        Object tag = obj instanceof TagContainer tc ? tc.getTag(property) : null;
                        change = PropertyChange.of(
                                StringUtil.formatTagSnakeCase(property),
                                tag != null ? tag.toString() : "n/a"
                        );
                    }
                    changedPropertiesListView.getItems().add(change);
                }
            }
        }
    }

    private void onGUIUnitSelected(MouseEvent mouseEvent) {
        if (mouseEvent.getButton() == MouseButton.PRIMARY && mouseEvent.getClickCount() == 1) {
            TreeItem<String> selectedItem = fileLayout.getSelectionModel().getSelectedItem();
            if (selectedItem != null && selectedItem.getParent() != null) {
                TreeItem<String> unitItem = selectedItem.getParent();
                // Hardpoint Handling
                if (unitItem.getValue().equalsIgnoreCase("Hardpoints")) {
                    if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                        Unit unit = units.get(currentUnitIndex);
                        hardpoints.get(unit).stream()
                                .filter(h -> h.getName().equals(selectedItem.getValue()))
                                .findFirst()
                                .ifPresent(hp -> displayHardpoints.scrollTo(hp));
                    }
                } else if (unitItem.getParent() != null) {
                    // Unit Handling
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
                        updateGUI();
                    }
                }
            }
        } else if (mouseEvent.getButton() == MouseButton.PRIMARY && mouseEvent.getClickCount() == 2) {
            TreeItem<String> selectedItem = fileLayout.getSelectionModel().getSelectedItem();
            fileLayout.edit(selectedItem);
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
        for (String category : UnitType.unitTypes) {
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

        inputMaxSpeed.getValueFactory().setValue(unit.getTag(Tags.MAX_SPEED, Number.class).doubleValue());
        inputMaxTurnRate.getValueFactory().setValue(unit.getTag(Tags.MAX_RATE_OF_TURN, Number.class).doubleValue());
        inputHyperspace.setSelected(unit.getTag(Tags.HYPERSPACE, EaWBoolean.class).get());
        inputHyperspaceSpeed.getValueFactory().setValue(unit.getTag(Tags.HYPERSPACE_SPEED, Number.class).doubleValue());

        inputBankTurnAngle.getValueFactory().setValue(unit.getTag(Tags.BANK_TURN_ANGLE, Number.class).doubleValue());
        inputMaxRollRate.getValueFactory().setValue(unit.getTag(Tags.MAX_RATE_OF_ROLL, Number.class).doubleValue());

        for (String category : UnitType.unitTypes) {
            if (category.equalsIgnoreCase(unit.getTag(Tags.SPACE_LAYER, String.class))) {
                inputSpaceLayer.getSelectionModel().select(category);
                break;
            }
        }
        inputSpaceLayer.getParent().setVisible(unit.isSpace());
        inputSpaceLayer.getParent().setManaged(unit.isSpace());
        inputLayerZAdjust.getValueFactory().setValue(unit.getTag(Tags.LAYER_Z_ADJUST, Number.class).doubleValue());

        updateSpeedRenderer();
        updateBankRenderer();
    }

    private void updateSpeedRenderer() {
        rendererSpeed.stop();
        Image path = ImageUtil.generateFlightPathImage(
                100, 100,
                inputMaxSpeed.getValue(), inputMaxTurnRate.getValue(),
                0.5, 0.5,
                3,
                1,
                Color.YELLOW
        );
        layerFlightPath.clearAnimations();
        layerFlightPath.setImage(path);
        layerFlightPath.setVisible(true);
        layerSpaceSpeed.clearAnimations();
        LayerAnimation move = LayerAnimationBuilder
                .animate(LayerAnimation.Property.Y)
                .from(0)
                .to(100)
                .delta(inputMaxSpeed.getValue() / 10.0)
                .loop()
                .build();
        layerSpaceSpeed.addAnimation(move);
        /*LayerAnimation wobble = LayerAnimationBuilder
                .animate(LayerAnimation.Property.X)
                .from(-1.5)
                .to(1.5)
                .duration(Duration.seconds(1))
                .bounce()
                .build();
        layerIsdTop.addAnimation(wobble);*/
        rendererSpeed.start();
    }

    private void updateBankRenderer() {
        rendererBank.stop();
        layerIsdBack.clearAnimations();
        LayerAnimation bank = LayerAnimationBuilder
                .animate(LayerAnimation.Property.ROTATION)
                .from(-inputBankTurnAngle.getValue())
                .to(inputBankTurnAngle.getValue())
                .delta(inputMaxRollRate.getValue())
                .bounce()
                .build();
        layerIsdBack.addAnimation(bank);
        rendererBank.start();
    }

    // ------------------
    // Hardpoints Page --
    // ------------------

    private void loadHardpointsPage(Unit unit) {
        displayHardpoints.getItems().clear();
        displayHardpoints.getItems().addAll(hardpoints.get(unit));

        nextSearchButton.setDisable(foundHardpoints.isEmpty());
        previousSearchButton.setDisable(foundHardpoints.isEmpty());

        updateDamageValues();
    }

    private void updateFoundHardpointsDisplay() {
        displaySearchResult.setText("Found %d Hardpoints (%d/%d)"
                .formatted(foundHardpoints.size(), searchIndex + 1, foundHardpoints.size()));
    }

    // --------------
    // Sounds Page --
    // --------------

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

    private void updateUnitModel(Unit unit) {
        if (unit != null) {
            // Start new loading task
            String notificationID = UUID.randomUUID().toString();
            ProgressNotification notification = ProgressNotificationManager.getInstance()
                    .createNotification(notificationID, "Loading %s".formatted(unit.getModelPath()));
            notification.setIndeterminate(false);
            Task<AlamoObjectFile> modelLoadingTask = new Task<>() {
                @Override
                protected AlamoObjectFile call() throws Exception {
                    AlamoObjectFile result = null;
                    File models = FileUtil.findSubFile(Instance.project.data(), "Art", "Models");
                    // Is the model path really case-sensitive?
                    // => Probably not because windows paths are not case-sensitive
                    File modelFile = FileUtil.findSubFile(models, unit.getModelPath());
                    if (modelFile.exists()) {
                        AlamoParser parser = new AlamoParser();
                        parser.setProgressListener((current, max) -> Platform.runLater(() -> {
                            notification.setProgress((double) current / max);
                            notification.setMessage("%d / %d Bytes".formatted(current, max));
                        }));
                        result = parser.parseModel(new FileInputStream(modelFile));
                    }
                    Platform.runLater(() -> ProgressNotificationManager.getInstance()
                            .removeNotification(notificationID));
                    return result;
                }
            };
            modelLoadingTask.setOnSucceeded(event -> {
                unit.setModel(modelLoadingTask.getValue());
                // Validate Unit & Hardpoints after model is loaded
                validate();
            });
            modelLoadingTask.setOnFailed(event -> {
                log.error("Failed to load model for unit %s".formatted(unit.getName()));
                log.error(new RuntimeException(modelLoadingTask.getException()));
                Platform.runLater(() -> ProgressNotificationManager.getInstance()
                        .removeNotification(notificationID));
            });
            new Thread(modelLoadingTask, "Model Loading Thread").start();
        }
    }

    private void updateDamageValues() {
        if (units == null) return;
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
                    if (hardpoint.getType() != null && !HardpointTypes.isNoWeapon(hardpoint.getType())) {
                        Projectile proj = hardpoint.getFireProjectile();
                        if (proj != null) {
                            Damage dmg = proj.damage;
                            if (dmg != null) {
                                String damageType = proj.getDamageType();
                                if (damageType == null || damageType.isEmpty()) damageType = Damage.DEFAULT_DAMAGE;
                                dmg.recalculateMods(
                                        DATypeData.findModByDamageAndArmor(damageType,
                                                settings.getString(UnitEditorSettings.KEY_CALC_ARMOR)),
                                        DATypeData.findModByDamageAndArmor(damageType,
                                                settings.getString(UnitEditorSettings.KEY_CALC_SHIELD))
                                );
                            }
                            if (!proj.isExcluded()) {
                                // Force Damage Recalculation
                                hardpoint.recalculateDamagePerSecond(shootTime);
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

    private void loadSettings() {
        shootTime = settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME);
        useEnergyDamage = settings.getBool(UnitEditorSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE);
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
        for (Unit unit : units) {
            unit.addChangedCallback((changed) -> {
                for (Consumer<Boolean> listener : changedCallback) {
                    listener.accept(hasUnsavedChanges());
                }
                int idx = this.units.indexOf(unit);
                if (idx == currentUnitIndex) updateChangesForCurrentUnit();
            });
            updateUnitModel(unit);
        }

        // Parse the Hardpoints of each unit
        this.hardpoints = new HashMap<>();
        for (Unit unit : units) {
            List<Hardpoint> hardpoints = HardpointParser.parseUnitHardpoints(unit,
                    (msg, progress) -> Platform.runLater(() -> {
                        notification.setMessage(msg);
                        notification.setProgress(progress);
                    }));
            hardpoints.forEach(h -> h.addChangedCallback(b -> {
                for (Consumer<Boolean> listener : changedCallback) {
                    listener.accept(hasUnsavedChanges());
                }
                int idx = this.units.indexOf(h.getParent());
                if (idx == currentUnitIndex) updateChangesForCurrentUnit();
            }));
            this.hardpoints.put(unit, hardpoints);
        }
        notification.setCompleted(true);
        ProgressNotificationManager.getInstance().removeNotification(notificationID);

        setCurrentUnitIndex(0);
        this.currentSubPageIndex = 0;
    }

    private void validate() {
        CountDownLatch latch = new CountDownLatch(2);
        validateUnit(latch);
        validateHardpoints(latch);
        new Thread(() -> {
            try {
                latch.await();
            } catch (InterruptedException e) {
                log.error(e);
            }
            Platform.runLater(this::updateProblemsForCurrentUnit);
        }).start();
    }

    private void validateUnit(CountDownLatch countDown) {
        String notificationID = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                notificationID, "Validating Unit..."
        );
        notification.setIndeterminate(true);
        new Thread(() -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                CountDownLatch latch = new CountDownLatch(1);
                unit.validate(b -> latch.countDown());
                try {
                    latch.await();
                } catch (InterruptedException e) {
                    log.error("Failed to wait for unit validation:");
                    log.error(e);
                }
                if (countDown != null) countDown.countDown();
                Platform.runLater(() -> {
                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(notificationID);
                });
            }
        }).start();
    }

    private void validateHardpoints(CountDownLatch countDown) {
        String notificationID = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                notificationID, "Validating Hardpoints..."
        );
        new Thread(() -> {
            if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                List<Hardpoint> hardpoints = this.hardpoints.get(unit);
                CountDownLatch latch = new CountDownLatch(hardpoints.size());
                for (Hardpoint hp : hardpoints) {
                    hp.validate(b -> {
                        latch.countDown();
                        Platform.runLater(() ->
                                notification.setProgress((double) (hardpoints.indexOf(hp) + 1) / hardpoints.size()));
                    });
                }
                try {
                    latch.await();
                } catch (InterruptedException e) {
                    log.error("Failed to wait for hardpoint validation:");
                    log.error(e);
                }
                if (countDown != null) countDown.countDown();
                Platform.runLater(() -> {
                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(notificationID);
                });
            }
        }).start();
    }

    private void updateProblemsForCurrentUnit() {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            problemsListView.getItems().clear();
            Unit unit = units.get(currentUnitIndex);
            AtomicInteger sub = new AtomicInteger(0);
            if (!unit.getProblems().isEmpty()) {
                problemsListView.getItems().add(OneOf.b("Unit: " + unit.getName()));
                problemsListView.getItems().addAll(
                        unit.getProblems().stream()
                                .sorted(Collections.reverseOrder(Comparator.comparing(DisplayableProblem::getType)))
                                .map(OneOf::<DisplayableProblem, String>a)
                                .toList()
                );
                sub.incrementAndGet();
            }
            hardpoints.get(unit).forEach(hp -> {
                if (!hp.getProblems().isEmpty()) {
                    problemsListView.getItems().add(OneOf.b("Hardpoint: " + hp.getName()));
                    problemsListView.getItems().addAll(
                            hp.getProblems().stream()
                                    .sorted(Collections.reverseOrder(Comparator.comparing(DisplayableProblem::getType)))
                                    .map(OneOf::<DisplayableProblem, String>a)
                                    .toList()
                    );
                    sub.incrementAndGet();
                }
            });
            if (!problemsListView.getItems().isEmpty()) {
                /*int count = problemsListView.getItems().size() - sub.get();
                problemsNumberLabel.setText(String.valueOf(count));*/
                DisplayableProblem highestProblem = problemsListView.getItems().stream()
                        .filter(OneOf::hasA)
                        .map(OneOf::getA)
                        .max(Comparator.comparing(DisplayableProblem::getType))
                        .orElse(null);
                if (highestProblem != null) {
                    switch (highestProblem.getType()) {
                        case CRITICAL ->
                                problemsNumberLabel.setStyle("-fx-background-color: violet; -fx-text-fill: white;");
                        case PROBLEM ->
                                problemsNumberLabel.setStyle("-fx-background-color: red; -fx-text-fill: white;");
                        case WARNING ->
                                problemsNumberLabel.setStyle("-fx-background-color: orange; -fx-text-fill: white;");
                        case INFO -> problemsNumberLabel.setStyle("-fx-background-color: white; -fx-text-fill: black;");
                    }
                }
                problemsNumberLabel.setVisible(true);
            } else {
                problemsNumberLabel.setVisible(false);
            }
        }
    }

    private void inspectProblem(DisplayableProblem item) {
        VBox content = new VBox();
        final double maxWidth = 500;
        content.setPrefWidth(maxWidth);
        content.setMaxWidth(maxWidth);
        content.setSpacing(8);
        content.setPadding(new Insets(8));

        final double iconSize = 48;
        SvgImageView icon = new SvgImageView();
        icon.setFitWidth(iconSize);
        icon.setFitHeight(iconSize);
        icon.setPath("/org/rawedit/unitseditor/assets/icons/error_filled.svg");
        SvgImageView clip = new SvgImageView();
        clip.setFitWidth(iconSize);
        clip.setFitHeight(iconSize);
        clip.setPath("/org/rawedit/unitseditor/assets/icons/error_filled.svg");
        icon.setClip(clip);
        Color color = switch (item.getType()) {
            case DisplayableProblem.Type.INFO -> Color.WHITE;
            case DisplayableProblem.Type.WARNING -> Color.ORANGE;
            case DisplayableProblem.Type.PROBLEM -> Color.RED;
            case DisplayableProblem.Type.CRITICAL -> Color.VIOLET;
        };
        Blend effect = new Blend(
                BlendMode.MULTIPLY,
                new ColorAdjust(),
                new ColorInput(
                        0, 0,
                        icon.getFitWidth(), icon.getFitHeight(),
                        color
                )
        );
        icon.setEffect(effect);

        Label message = new Label(item.getText());
        message.setWrapText(true);
        message.getStyleClass().add("bold");
        Label subMessage = new Label("Cause: %s, Tag: %s".formatted(
                item.getCause() != null ? item.getCause().toString() : "n/a",
                item.getTag()
        ));
        subMessage.setOpacity(0.5);
        content.getChildren().addAll(icon, message, subMessage);
        subMessage.setWrapText(true);
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.NONE)
                .setTitle("Problem Details")
                .setContent(content)
                .build();
        alert.getButtonTypes().add(ButtonType.OK);
        alert.showAndWait();
    }

    private void createHardpointDialog(int insertIndex) {
        VBox box = new VBox();
        box.setSpacing(8);
        ToggleGroup group = new ToggleGroup();
        RadioButton selection1 = new RadioButton("Single Hardpoint");
        selection1.setToggleGroup(group);
        selection1.setSelected(true);
        box.getChildren().add(selection1);
        RadioButton selection2 = new RadioButton("Multiple Hardpoints");
        selection2.setToggleGroup(group);
        box.getChildren().add(selection2);
        Alert alert = new DialogBuilder()
                .setTitle("Create Hardpoint")
                .setHeaderText("How many hardpoints would you want to add")
                .setContent(box)
                .build();
        alert.getButtonTypes().addAll(ButtonType.OK, ButtonType.CLOSE);
        alert.showAndWait().ifPresent(bt -> {
            if (bt == ButtonType.OK) {
                if (group.getSelectedToggle() == selection1) {
                    createSingleHardpoint(insertIndex);
                } else if (group.getSelectedToggle() == selection2) {
                    createMultiHardpoint(insertIndex);
                }
            }
        });
    }

    private void createSingleHardpoint(int insertIndex) {
        VBox box = new VBox();
        box.setPadding(new Insets(8));
        TextField field = new TextField();
        field.setPromptText("Insert Name");
        box.getChildren().add(field);
        Alert alert = new DialogBuilder()
                .setTitle("Name Hardpoint")
                .setHeaderText("Enter a Name for the new Hardpoint")
                .setContent(box)
                .build();
        alert.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        stage.setAlwaysOnTop(true);
        stage.toFront();
        alert.showAndWait().ifPresent(bt -> {
            // A name is required
            if (field.getText() == null || field.getText().isEmpty()) {
                createSingleHardpoint(insertIndex);
                return;
            }
            // Create the hardpoint
            if (bt == ButtonType.OK && currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
                Unit unit = units.get(currentUnitIndex);
                // Create
                Hardpoint hardpoint = new Hardpoint(unit, field.getText());
                // Add to Editor List
                hardpoints.get(unit).add(insertIndex, hardpoint);
                // Add to unit
                @SuppressWarnings("unchecked")
                List<String> hardpoints = new SeparatedList<String>(unit.getTag(Tags.HARDPOINTS, List.class), ",");
                hardpoints.add(insertIndex, hardpoint.getName());
                unit.setTag(Tags.HARDPOINTS, hardpoints);
                // Update UI
                updateGUI();
                loadHardpointsPage(unit);
                // Finally save the changes
                saveGUI();
            }
        });
    }

    private void createMultiHardpoint(int insertIndex) {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            Unit unit = units.get(currentUnitIndex);
            MultiHardpointDialog dialog = new MultiHardpointDialog(unit.getModel().getBones());
            dialog.showAndWait().ifPresent(list -> {
                @SuppressWarnings("unchecked")
                List<String> hardpoints = new SeparatedList<String>(unit.getTag(Tags.HARDPOINTS, List.class), ",");
                // Create and add hardpoints to unit
                for (int i = 0; i < list.size(); i++) {
                    MultiHardpointDialog.HardpointTemplate template = list.get(i);
                    Hardpoint hardpointToAdd = new Hardpoint(unit);
                    template.apply(hardpointToAdd);
                    // Add to Editor List
                    this.hardpoints.get(unit).add(insertIndex + i, hardpointToAdd);
                    // Add to unit
                    hardpoints.add(insertIndex + i, hardpointToAdd.getName());
                }
                unit.setTag(Tags.HARDPOINTS, hardpoints);
                // Update UI
                updateGUI();
                loadHardpointsPage(unit);
                // Finally save the changes
                saveGUI();
            });
        }
    }

    private boolean copyTagInTag(List<Hardpoint> selected) {
        VBox box = new VBox();
        box.setSpacing(8);
        Label advice = new Label();
        advice.setWrapText(true);
        advice.setText(bundle.getString("uniteditor.copy_tag.advice"));
        Label error = new Label();
        error.getStyleClass().add("error-label");
        error.setWrapText(true);
        error.setText(bundle.getString("uniteditor.copy_tag.error"));
        error.setVisible(false);
        HBox sourceContainer = new HBox();
        sourceContainer.setSpacing(8);
        sourceContainer.setAlignment(Pos.CENTER_LEFT);
        ComboBox<String> source = new ComboBox<>();
        source.getItems().addAll(HardpointData.COPYABLE_HARDPOINTS);
        sourceContainer.getChildren().addAll(new Label(bundle.getString("uniteditor.copy_tag.source")), source);
        HBox targetContainer = new HBox();
        targetContainer.setSpacing(8);
        targetContainer.setAlignment(Pos.CENTER_LEFT);
        ComboBox<String> target = new ComboBox<>();
        targetContainer.getChildren().addAll(new Label(bundle.getString("uniteditor.copy_tag.target")), target);
        target.getItems().addAll(HardpointData.COPYABLE_HARDPOINTS);
        box.getChildren().addAll(advice, error, sourceContainer, targetContainer);

        Alert alert = new DialogBuilder()
                .setTitle(bundle.getString("uniteditor.copy_tag.title"))
                .setContent(box)
                .build();
        alert.getButtonTypes().addAll(ButtonType.APPLY, ButtonType.CANCEL);
        final Button applyButton = (Button) alert.getDialogPane().lookupButton(ButtonType.APPLY);
        ChangeListener<String> listener = (observable, oldValue, newValue) -> {
            if (source.getSelectionModel().getSelectedItem().equals(target.getSelectionModel().getSelectedItem())) {
                applyButton.setDisable(true);
                error.setVisible(true);
            } else {
                applyButton.setDisable(false);
                error.setVisible(false);
            }
        };
        source.getSelectionModel().selectedItemProperty().addListener(listener);
        target.getSelectionModel().selectedItemProperty().addListener(listener);
        source.getSelectionModel().selectFirst();
        target.getSelectionModel().selectFirst();
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.APPLY) {
            String sourceTag = source.getSelectionModel().getSelectedItem();
            String targetTag = target.getSelectionModel().getSelectedItem();
            for (Hardpoint hardpoint : selected) {
                Object content = hardpoint.getTag(sourceTag);
                hardpoint.setTag(targetTag, content);
                hardpoint.validate(null);
            }
            return true;
        }
        return false;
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

    @FXML
    private void createHardpoint() {
        if (currentUnitIndex >= 0 && currentUnitIndex < units.size()) {
            createHardpointDialog(hardpoints.get(units.get(currentUnitIndex)).size());
        }
    }

    @FXML
    private void previousSearch(ActionEvent event) {
        searchIndex = CustomMath.wrap(searchIndex - 1, 0, foundHardpoints.size());
        displayHardpoints.scrollTo(foundHardpoints.get(searchIndex));
        updateFoundHardpointsDisplay();
    }

    @FXML
    private void nextSearch(ActionEvent event) {
        searchIndex = CustomMath.wrap(searchIndex + 1, 0, foundHardpoints.size());
        displayHardpoints.scrollTo(foundHardpoints.get(searchIndex));
        updateFoundHardpointsDisplay();
    }

    private boolean shouldSaveChangedUnits() {
        if (units != null) {
            // Which units got changed?
            List<String> changedUnits = new ArrayList<>(
                    units.stream().filter(Unit::hasChanges).map(Unit::getName).toList()
            );
            for (Unit unit : units) {
                List<Hardpoint> hps = hardpoints.get(unit);
                for (Hardpoint hp : hps) {
                    if (hp.hasChanges() && !changedUnits.contains(unit.getName())) {
                        changedUnits.add(unit.getName());
                        break;
                    }
                }
            }
            // Create Alert Dialog
            Alert alert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.WARNING)
                    .setTitle("Unsaved Changes")
                    .setHeaderText("Units  \"%s\" where changed".formatted(String.join(", ", changedUnits)))
                    .setContentText("Do you want to save the changes before switching the view?")
                    .build();
            alert.setWidth(400);
            alert.getButtonTypes().clear();
            alert.getButtonTypes().add(ButtonType.YES);
            alert.getButtonTypes().add(ButtonType.NO);
            alert.getButtonTypes().add(ButtonType.CANCEL);
            // Show and parse result
            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.YES) {
                saveGUI();
                Platform.runLater(() -> changedCallback.forEach(c -> c.accept(false)));
            } else if (result.isPresent() && result.get() == ButtonType.NO) {
                for (Unit unit : units) {
                    unit.clearChanges();
                    for (Hardpoint hp : hardpoints.get(unit)) {
                        hp.clearChanges();
                    }
                }
                Platform.runLater(() -> changedCallback.forEach(c -> c.accept(false)));
            } else if (result.isPresent() && result.get() == ButtonType.CANCEL) {
                // Go back to GUI Tab
                doNotParse = true;
                tabPane.getSelectionModel().select(tabGUI);
                Platform.runLater(() -> changedCallback.forEach(c -> c.accept(true)));
                return false;
            }
        }
        return true;
    }

    private boolean shouldSaveChangedXML() {
        // Create Alert Dialog
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.WARNING)
                .setTitle("Unsaved Changes")
                .setHeaderText("XML of File \"%s\" was changed".formatted(file.getName()))
                .setContentText("Do you want to save the changes before switching the view?")
                .build();
        alert.setWidth(400);
        alert.getButtonTypes().clear();
        alert.getButtonTypes().add(ButtonType.YES);
        alert.getButtonTypes().add(ButtonType.NO);
        alert.getButtonTypes().add(ButtonType.CANCEL);
        // Show and parse result
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.YES) {
            saveXML();
            Platform.runLater(() -> changedCallback.forEach(c -> c.accept(false)));
        } else if (result.isPresent() && result.get() == ButtonType.NO) {
            reloadXMLFromFile();
            Platform.runLater(() -> changedCallback.forEach(c -> c.accept(false)));
        } else if (result.isPresent() && result.get() == ButtonType.CANCEL) {
            doNotParse = true;
            tabPane.getSelectionModel().select(tabXML);
            Platform.runLater(() -> changedCallback.forEach(c -> c.accept(true)));
            return false;
        }
        return true;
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
            saveXML();
        }
        if (tabGUI.isSelected()) {
            saveGUI();
        }
    }

    private void saveXML() {
        xmlEditor.save();
    }

    private void saveGUI() {
        for (Unit unit : units) {
            // Update references
            for (Hardpoint hp : hardpoints.get(unit)) {
                if (!hp.getName().equals(hp.getImportName())) {
                    @SuppressWarnings("unchecked")
                    List<String> hardpointNames = new SeparatedList<String>(unit.getTag(Tags.HARDPOINTS, List.class),
                            ",");
                    int idx = hardpointNames.indexOf(hp.getImportName());
                    if (hp.getImportName() == null) idx = hardpointNames.indexOf(hp.getName());
                    if (idx >= 0 && idx < hardpointNames.size()) {
                        hardpointNames.set(idx, hp.getName());
                    } else {
                        hardpointNames.add(hp.getName());
                    }
                    unit.setTag(Tags.HARDPOINTS, hardpointNames);
                }
            }
            // Save Unit
            unit.updateFile(file, null);
            // Save Hardpoints
            File lastFile = null;
            ArrayList<Hardpoint> missedHPs = new ArrayList<>();
            for (Hardpoint hp : hardpoints.get(unit)) {
                List<File> hpFiles = Instance.lookupHardpointIdentifier(hp.getImportName());
                if (hp.hasChanges() && !hpFiles.isEmpty()) {
                    hp.updateFile(hpFiles.getFirst(), null);
                    lastFile = hpFiles.getFirst();
                } else if (hp.hasChanges()) {
                    missedHPs.add(hp);
                }
                // Try to always find a file for new hardpoints, based on existing hardpoints
                if (lastFile == null) {
                    lastFile = hpFiles.isEmpty() ? null : hpFiles.getFirst();
                }
            }
            if (lastFile != null) {
                for (Hardpoint hp : missedHPs) {
                    hp.updateFile(lastFile, null);
                }
            } else if (!missedHPs.isEmpty()) {
                log.error("Failed to save %d hardpoints, no file to save to. %s".formatted(missedHPs.size(),
                        missedHPs));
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
                || (tabGUI.isSelected() && hasUnsavedChangesInUnits());
    }

    private boolean hasUnsavedChangesInUnits() {
        return units.stream().anyMatch(Unit::hasChanges) || hardpoints.values().stream()
                .anyMatch(l -> l.stream().anyMatch(Hardpoint::hasChanges));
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
    public void gotoDestination(EditorDestination<?> destination) {
        if (tabXML.isSelected()) {
            xmlEditor.gotoDestination(destination);
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        xmlEditor.addOnUnsavedChangesListener(listener);
        changedCallback.add(listener);
    }

    @Override
    public SidebarItem[] sidebarItems() {
        return this.sidebarItems.toArray(SidebarItem[]::new);
    }

    @Override
    public Node[] bottomBarItems() {
        return this.bottomBarItems.toArray(Node[]::new);
    }
}
