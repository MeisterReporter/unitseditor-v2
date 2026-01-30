package org.rawedit.unitseditor.components.editors;

import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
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
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.global.UnitCategory;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitParser;
import org.w3c.dom.Element;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class UnitEditor extends HBox implements Editor {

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
    private ComboBox<String> inputTextId;
    @FXML
    private TextArea displayTextId;
    @FXML
    private ComboBox<String> inputEncyclopediaText;
    @FXML
    private TextArea displayEncyclopediaText;
    @FXML
    private ComboBox<String> inputEncyclopediaUnitClass;
    @FXML
    private TextArea displayEncyclopediaUnitClass;
    @FXML
    private Label displayModelName;
    @FXML
    private Spinner<Double> inputScaleFactor;
    @FXML
    private ComboBox<String> inputIconName;
    @FXML
    private ImageView displayIconName;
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

    private void loadGeneralPage(Unit unit) {
        inputName.setText(unit.getName());
        inputUnitClass.getItems().clear();
        inputUnitClass.getItems().addAll(UnitCategory.categories);
        for (String category : UnitCategory.categories) {
            if (category.equalsIgnoreCase(unit.getUnitCategory())) {
                inputUnitClass.getSelectionModel().select(category);
                break;
            }
        }
        inputAffiliation.getItems().clear();
        inputAffiliation.getItems().addAll(Instance.listFactionIdentifiers());
        inputAffiliation.getSelectionModel().select(unit.getTag(Tags.AFFILIATION, String.class));
        // Text
        textLanguage.getItems().clear();
        textLanguage.getItems().addAll(Instance.getLanguageCollection().getLanguages());
        textLanguage.getSelectionModel().select(0);
        inputTextId.getItems().clear();
        DATKeyRecord[] records = Instance.getLanguageCollection().getKeys(textLanguage.getValue());
        inputTextId.getItems().addAll(Arrays.stream(records).map(r -> r.key).toList());
        inputTextId.setValue(unit.getTag(Tags.TEXT_ID, String.class));
        displayTextId.setText(
                Instance.getLanguageCollection().getValue(textLanguage.getValue(), inputTextId.getValue()));
        inputEncyclopediaText.getItems().clear();
        inputEncyclopediaText.getItems().addAll(Arrays.stream(records).map(r -> r.key).toList());
        inputEncyclopediaText.setValue(unit.getTag(Tags.ENCYCLOPEDIA_TEXT, String.class));
        displayEncyclopediaText.setText(Instance.getLanguageCollection()
                .getValue(textLanguage.getValue(), inputEncyclopediaText.getValue()));
        inputEncyclopediaUnitClass.getItems().clear();
        inputEncyclopediaUnitClass.getItems().addAll(Arrays.stream(records).map(r -> r.key).toList());
        inputEncyclopediaUnitClass.setValue(unit.getTag(Tags.ENCYCLOPEDIA_UNIT_CLASS, String.class));
        displayEncyclopediaUnitClass.setText(Instance.getLanguageCollection()
                .getValue(textLanguage.getValue(), inputEncyclopediaUnitClass.getValue()));
        // Graphical
        displayModelName.setText(unit.getModelPath());
        inputScaleFactor.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, Float.MAX_VALUE, 1, 0.1));
        inputScaleFactor.getValueFactory().setValue(unit.getTag(Tags.SCALE_FACTOR, Double.class));
        inputIconName.getItems().clear();
        inputIconName.getItems().addAll(Instance.getMegaTextureDirectory().getTextureDirectory().getKeys());
        inputIconName.getSelectionModel().select(unit.getTag(Tags.ICON_NAME, String.class));
        BufferedImage img = Instance.getMegaTextureDirectory().getTexture(inputIconName.getValue());
        if (img != null) {
            WritableImage wimg = SwingFXUtils.toFXImage(img, null);
            displayIconName.setImage(wimg);
            displayIconName.setFitHeight(img.getHeight());
            displayIconName.setFitWidth(img.getWidth());
        }
    }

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

    // -------------
    // FX Actions --
    // -------------

    @FXML
    private void selectModelFromAsset() {

    }

    @FXML
    private void saveText() {

    }

    @FXML
    private void saveIcon() {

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
