package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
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
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AssetChooser;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.global.UnitCategory;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitParser;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Element;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class UnitEditor extends HBox implements Editor {

    public static final String DAT_NOTIFICATION = "SAVING_DAT_ENTRIES";
    public static final String MTD_NOTIFICATION = "SAVING_MTD_ENTRIES";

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

    private File file;

    private List<? extends Unit> units;
    private int currentUnitIndex = -1;
    private int currentSubPageIndex = -1;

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
        xmlEditor = new XMLEditor();
        tabXML.setContent(xmlEditor);
        tabGUI.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                updateGUI();
                if (currentSubPageIndex >= 0 && currentUnitIndex >= 0) {
                    selectUnitAndPage(units.get(currentUnitIndex), currentSubPageIndex);
                }
            }
        });
        fileLayout.setOnMouseClicked(this::onGUIUnitSelected);
        initGUI();
    }

    private void initGUI() {
        // ---------------
        // General Page --
        // ---------------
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
    }

    private void updateUI() {
        // XML
        xmlEditor.loadFile(file);
        // GUI
        updateGUI();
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
                    currentUnitIndex = unitIndex;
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
        Double scale = unit.getTag(Tags.SCALE_FACTOR, Double.class);
        if (scale != null) inputScaleFactor.getValueFactory().setValue(scale);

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
        this.units = UnitParser.parseUnits(file);
        System.out.println("--- Loaded Units ---");
        System.out.println(units);

        this.file = file;
        this.currentUnitIndex = 0;
        this.currentSubPageIndex = 0;

        updateUI();
    }

    @Override
    public void save() {
        if (tabXML.isSelected()) {
            xmlEditor.save();
        }
    }

    @Override
    public void saveAs(File file) {
        if (tabXML.isSelected()) {
            xmlEditor.saveAs(file);
        }
        this.file = file;
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return (tabXML.isSelected() && xmlEditor.hasUnsavedChanges());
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
    }
}
