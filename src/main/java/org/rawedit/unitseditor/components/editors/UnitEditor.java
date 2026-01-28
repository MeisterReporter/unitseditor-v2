package org.rawedit.unitseditor.components.editors;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Tab;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitParser;
import org.w3c.dom.Element;

import java.io.File;
import java.io.IOException;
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
    @FXML
    private VBox pageGeneral;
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
            this.setMinWidth(0);
            this.setMinHeight(0);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Copilot.fxml", e);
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
