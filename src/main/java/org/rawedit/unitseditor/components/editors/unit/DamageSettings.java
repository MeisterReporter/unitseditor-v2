package org.rawedit.unitseditor.components.editors.unit;

import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.TreeSet;

/**
 * The settings for the calculation of the damage.
 */
public final class DamageSettings extends VBox {

    private final UnitEditorSettings settings;
    private final ResourceBundle texts;
    private final Runnable onChanged;

    public DamageSettings(UnitEditorSettings settings, ResourceBundle texts, Runnable onChanged) {
        this.settings = settings;
        this.texts = texts;
        this.onChanged = onChanged;
        getStyleClass().add("side-panel");

        GridPane fields = EditorUi.fields();
        double seconds = settings.getDouble(UnitEditorSettings.KEY_CALC_SHOOT_TIME);
        Spinner<Double> time = FXUtil.createDoubleSpinner(0, 3600, seconds, 1);
        time.setMinWidth(80);
        time.valueProperty().addListener((obs, old, value) -> {
            if (value != null) set(UnitEditorSettings.KEY_CALC_SHOOT_TIME, value.floatValue());
        });
        EditorUi.addField(fields, texts.getString("settings.time"), time);
        EditorUi.addField(fields, texts.getString("settings.armor"), types(UnitEditorSettings.KEY_CALC_ARMOR));
        EditorUi.addField(fields, texts.getString("settings.shield"), types(UnitEditorSettings.KEY_CALC_SHIELD));

        getChildren().addAll(
                EditorUi.section(texts.getString("settings.damage"), fields,
                        check(UnitEditorSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE, "settings.energy"),
                        check(UnitEditorSettings.KEY_CALC_LEGACY, "settings.legacy")),
                excluded());
    }

    private void set(String key, Object value) {
        settings.set(key, value);
        settings.save();
        onChanged.run();
    }

    private ComboBox<String> types(String key) {
        ComboBox<String> box = new ComboBox<>();
        if (GameConstants.getDATypeData() != null) {
            box.getItems().setAll(new TreeSet<>(GameConstants.getDATypeData().getArmor()));
        }
        box.setValue(settings.getString(key));
        box.setMinWidth(0);
        box.setPrefWidth(160);
        box.setOnAction(event -> {
            if (box.getValue() != null) set(key, box.getValue());
        });
        return box;
    }

    private CheckBox check(String key, String text) {
        CheckBox box = new CheckBox(texts.getString(text));
        box.setWrapText(true);
        box.setMnemonicParsing(false);
        box.setSelected(settings.getBool(key));
        box.setOnAction(event -> set(key, box.isSelected()));
        return box;
    }

    /** Projectiles that do not count. */
    private VBox excluded() {
        ListView<String> list = new ListView<>();
        list.setPrefHeight(140);
        List<String> known = settings.getList(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, String.class);
        if (known != null) list.getItems().setAll(known);
        AutocompletionTextField input = new AutocompletionTextField();
        input.setPromptText(texts.getString("settings.excluded.add"));
        if (Instance.getProjectileData() != null) {
            input.getEntries().addAll(Instance.getProjectileData().getAllProjectileNames());
        }
        input.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) add(list, input);
        });
        HBox.setHgrow(input, Priority.ALWAYS);
        HBox bar = new HBox(4, input,
                EditorUi.iconButton("add", texts.getString("settings.excluded.add"), () -> add(list, input)),
                EditorUi.iconButton("delete", texts.getString("settings.excluded.remove"), () -> {
                    String selected = list.getSelectionModel().getSelectedItem();
                    if (selected == null) return;
                    list.getItems().remove(selected);
                    set(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, new ArrayList<>(list.getItems()));
                }));
        return EditorUi.section(texts.getString("settings.excluded"),
                EditorUi.hint(texts.getString("settings.excluded.hint")), bar, list);
    }

    private void add(ListView<String> list, TextField input) {
        String name = input.getText().trim();
        input.clear();
        if (name.isEmpty() || list.getItems().contains(name)) return;
        list.getItems().add(name);
        set(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, new ArrayList<>(list.getItems()));
    }
}
