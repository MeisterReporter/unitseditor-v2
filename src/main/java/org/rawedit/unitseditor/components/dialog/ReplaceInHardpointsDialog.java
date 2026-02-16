package org.rawedit.unitseditor.components.dialog;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Pair;
import javafx.util.StringConverter;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.data.SeparatedList;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointData;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.Inaccuracy;
import org.rawedit.unitseditor.hardpoints.Rotator;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.unit.UnitCategory;
import org.rawedit.unitseditor.util.FXUtil;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dialog for creating multiple hardpoints at once from a shared configuration template. Generates a sequence of
 * numbered hardpoints based on a name prefix and index range.
 */
public class ReplaceInHardpointsDialog {

    /**
     * Matches a valid pattern token such as (xx) or (xxx).
     */
    private static final Pattern PATTERN_TOKEN = Pattern.compile("\\(x+\\)");

    /**
     * Matches any parenthesized group to detect malformed patterns.
     */
    private static final Pattern PATTERN_MALFORMED = Pattern.compile("\\([^)]*\\)");

    /**
     * CSS pseudo-class applied to fields with invalid patterns.
     */
    private static final javafx.css.PseudoClass PSEUDO_ERROR =
            javafx.css.PseudoClass.getPseudoClass("error");

    private Stage dialog;
    private final ResourceBundle bundle;

    /**
     * Bone names available in the current model, used for existence validation.
     */
    private final List<Bone> availableBones;
    private final List<Hardpoint> selectedHardpoints;

    private List<HardpointChange> result = null;

    // TODO: Think if it should be converted to a local variable.
    private int type;
    private int[] range;
    private String tag;
    private Object value;

    private Button replaceButton;

    /**
     * @param availableBones Set of bone names that exist in the current model, used to validate entered bone names.
     */
    public ReplaceInHardpointsDialog(List<Bone> availableBones, List<Hardpoint> selectedHardpoints) {
        this.availableBones = availableBones;
        this.selectedHardpoints = selectedHardpoints;
        this.bundle = ResourceBundle.getBundle("org.rawedit.unitseditor.bundle.components", Locale.getDefault());
        initializeDialog();
    }

    private void initializeDialog() {
        VBox root = new VBox();
        root.getStyleClass().add("islands-window");

        BorderPane pane = new BorderPane();
        Node buttonBar = buildButtonBar();
        pane.setCenter(buildContent());
        pane.setBottom(buttonBar);

        VBox.setVgrow(pane, Priority.ALWAYS);
        root.getChildren().add(pane);

        Pair<Scene, Stage> pair = WindowBuilder.empty(root, 350, 400);
        dialog = pair.getValue();
        dialog.setTitle(bundle.getString("dialog.replace_hardpoint.title"));
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initModality(Modality.APPLICATION_MODAL);

        Scene scene = pair.getKey();
        scene.setFill(Color.TRANSPARENT);

        IslandsTitleBar titleBar = new IslandsTitleBar.Builder(root, dialog)
                .setTitle(bundle.getString("dialog.replace_hardpoint.title"))
                .enableMaximize(false)
                .enableMinimize(false)
                .install();
        titleBar.updateCloseButtonCorner(8);

        ResizeHandler resizeHandler = new ResizeHandler(dialog, (Region) scene.getRoot(),
                350, 480, Double.MAX_VALUE, Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
    }

    private Node buildContent() {
        VBox root = new VBox();
        root.setSpacing(8);
        root.setPadding(new Insets(16));

        VBox content = new VBox();
        content.setSpacing(8);

        Label advice = new Label();
        advice.setWrapText(true);
        advice.setText(bundle.getString("replace_hardpoint.advice"));

        ComboBox<String> tagSelection = new ComboBox<>();
        tagSelection.getItems().addAll(HardpointData.REPLACEABLE_HARDPOINTS);
        tagSelection.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                buildTagBasedInput(newVal, content);
            }
        });
        tagSelection.getSelectionModel().selectFirst();

        root.getChildren().addAll(advice, tagSelection, content);

        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("no-contrast");
        return scroll;
    }

    @SuppressWarnings("unchecked")
    private void buildTagBasedInput(String tag, VBox parent) {
        this.type = HardpointData.getTypeOfAttribute(tag);
        this.tag = tag;
        this.replaceButton.setDisable(false);

        Hardpoint firstHardpoint = selectedHardpoints.getFirst();

        parent.getChildren().clear();

        Label description = new Label();
        description.setWrapText(true);
        description.setText(bundle.getString("replace_hardpoint.instruction").formatted(tag));
        parent.getChildren().add(description);

        switch (type) {
            case HardpointData.TYPE_LIST -> {
                ComboBox<String> selection = new ComboBox<>();
                selection.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
                    value = newVal;
                });
                if (tag.equalsIgnoreCase(Tags.TYPE)) {
                    selection.getItems().addAll(HardpointTypes.getTypes());
                    selection.getSelectionModel().select(firstHardpoint.getType());
                } else if (tag.equalsIgnoreCase(Tags.FIRE_PROJECTILE_TYPE)) {
                    selection.getItems().addAll(Instance.getProjectileData().getAllProjectileNames());
                    selection.getSelectionModel().select(firstHardpoint.getProjectile());
                }
                parent.getChildren().add(selection);
            }
            case HardpointData.TYPE_BOOL -> {
                CheckBox checkbox = new CheckBox(tag);
                checkbox.selectedProperty().addListener((obs, oldValue, newValue) -> {
                    value = newValue;
                });
                EaWBoolean bool = firstHardpoint.getTag(tag, EaWBoolean.class);
                checkbox.setSelected(bool != null && bool.get());
                parent.getChildren().add(checkbox);
            }
            case HardpointData.TYPE_STRING -> {
                // Requires Auto Completion
                boolean bone = List.of(Tags.ATTACHMENT_BONE, Tags.COLLISION_MESH, Tags.DAMAGE_DECAL, Tags.FIRE_BONE_B,
                        Tags.FIRE_BONE_B, Tags.BARREL_BONE_NAME, Tags.TURRET_BONE_NAME).contains(tag.toUpperCase());
                boolean text = Tags.TOOLTIP_TEXT.equalsIgnoreCase(tag);
                boolean name = tag.equalsIgnoreCase("Name");
                if (bone || text) {
                    AutocompletionTextField textField = new AutocompletionTextField();
                    if (bone) {
                        textField.getEntries().addAll(availableBones.stream().map(Bone::getName).toList());
                    } else {
                        String[] languages = Instance.getLanguageCollection().getLanguages();
                        if (languages.length > 0) {
                            textField.getEntries().addAll(
                                    List.of(Instance.getLanguageCollection().getKeyStrings(languages[0]))
                            );
                        }
                    }
                    textField.textProperty().addListener((obs, oldVal, newVal) -> {
                        value = newVal;
                    });
                    textField.setTextNoUpdate(firstHardpoint.getTag(tag, String.class));
                    parent.getChildren().add(textField);
                } else {
                    TextField textField = new TextField();
                    textField.textProperty().addListener((obs, oldVal, newVal) -> {
                        value = newVal;
                    });
                    if (name) {
                        this.range = new int[2];
                        Accordion accordion = new Accordion();
                        accordion.getStyleClass().add("no-contrast");
                        TitledPane toggle = new TitledPane();
                        toggle.setText(bundle.getString("multi_hardpoint.hint.pattern_title"));
                        toggle.getStyleClass().add("last-titled-pane");
                        accordion.getPanes().add(toggle);
                        Label body = new Label(bundle.getString("multi_hardpoint.hint.pattern_body"));
                        body.setWrapText(true);
                        toggle.setContent(body);
                        parent.getChildren().add(accordion);

                        HBox indexContainer = new HBox();
                        indexContainer.setAlignment(Pos.CENTER_LEFT);
                        indexContainer.setSpacing(8);
                        Spinner<Integer> indexStart = FXUtil.createIntSpinner(0, Integer.MAX_VALUE - 1, 1);
                        indexStart.setPrefWidth(75);
                        Spinner<Integer> indexEnd = FXUtil.createIntSpinner(0, Integer.MAX_VALUE, 2);
                        indexEnd.setPrefWidth(75);
                        indexEnd.setDisable(true);
                        indexStart.valueProperty().addListener((obs, old, val) -> {
                            range[0] = val;
                            System.out.println(selectedHardpoints.size());
                            indexEnd.getValueFactory().setValue(val + (selectedHardpoints.size() - 1));
                        });
                        indexEnd.valueProperty().addListener((obs, old, val) -> {
                            range[1] = val;
                        });
                        indexStart.getValueFactory().setValue(1);
                        indexEnd.getValueFactory().setValue(selectedHardpoints.size());
                        indexContainer.getChildren().addAll(
                                new Label(bundle.getString("replace_hardpoint.index_start")), indexStart,
                                new Label(bundle.getString("replace_hardpoint.index_end")), indexEnd
                        );
                        parent.getChildren().add(indexContainer);

                        textField.setText(firstHardpoint.getName());
                    } else {
                        textField.setText(firstHardpoint.getTag(tag, String.class));
                    }
                    parent.getChildren().add(textField);
                    if (name) {
                        Label errorLabel = new Label();
                        errorLabel.getStyleClass().add("error-label");
                        errorLabel.setWrapText(true);
                        errorLabel.setVisible(false);
                        errorLabel.setManaged(false);
                        textField.textProperty().addListener((obs) -> {
                            boolean valid = validatePatternField(textField, errorLabel);
                            replaceButton.setDisable(!valid);
                        });
                        parent.getChildren().add(errorLabel);
                    }
                }
            }
            case HardpointData.TYPE_FILE -> {
                HBox box = new HBox();
                box.setAlignment(Pos.CENTER_LEFT);
                box.setSpacing(8);
                Label label = new Label();
                label.setText(bundle.getString("replace_hardpoint.select_asset"));
                Button button = new Button();
                button.setText(bundle.getString("replace_hardpoint.asset_chooser"));
                button.setOnAction(evt -> {
                    if (tag.equalsIgnoreCase(Tags.MODEL_TO_ATTACH)) {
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
                        chooser.showAndWait().ifPresent(file -> {
                            value = file;
                            button.setText(file.getName());
                        });
                    }
                });
                box.getChildren().addAll(label, button);
                parent.getChildren().addAll(box);
            }
            case HardpointData.TYPE_VECTOR -> {
                value = new double[3];
                HBox box = new HBox();
                box.setAlignment(Pos.CENTER_LEFT);
                box.setSpacing(8);
                Spinner<Double> x = new Spinner<>();
                x.setEditable(true);
                x.valueProperty().addListener((obs, oldVal, newVal) -> {
                    ((double[]) value)[0] = newVal;
                });
                Spinner<Double> y = new Spinner<>();
                y.setEditable(true);
                y.valueProperty().addListener((obs, oldVal, newVal) -> {
                    ((double[]) value)[1] = newVal;
                });
                Spinner<Double> z = new Spinner<>();
                z.valueProperty().addListener((obs, oldVal, newVal) -> {
                    ((double[]) value)[2] = newVal;
                });
                z.setEditable(true);
                if (firstHardpoint.getTag(tag) instanceof Rotator r) {
                    x.getValueFactory().setValue(r.getRotationX());
                    y.getValueFactory().setValue(r.getRotationY());
                    z.getValueFactory().setValue(r.getRotationZ());
                }
                box.getChildren().addAll(
                        new Label("X"), x,
                        new Label("Y"), y,
                        new Label("Z"), z
                );
                parent.getChildren().add(box);
            }
            case HardpointData.TYPE_FLOAT -> {
                Spinner<Double> spinner = FXUtil.createDoubleSpinner(0, Double.MAX_VALUE, 0, 1);
                spinner.setEditable(true);
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    value = newVal;
                });
                spinner.getValueFactory().setValue(firstHardpoint.getTag(tag, Number.class).doubleValue());
                parent.getChildren().add(spinner);
            }
            case HardpointData.TYPE_INT -> {
                Spinner<Integer> spinner = FXUtil.createIntSpinner(0, Integer.MAX_VALUE, 0);
                spinner.setEditable(true);
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    value = newVal;
                });
                spinner.getValueFactory().setValue(firstHardpoint.getTag(tag, Number.class).intValue());
                parent.getChildren().add(spinner);
            }
            case HardpointData.TYPE_ARRAY -> {
                if (tag.equalsIgnoreCase(Tags.FIRE_CATEGORY_RESTRICTIONS)) {
                    value = new SeparatedList<UnitCategory>(",");
                    Label advice = new Label();
                    advice.setWrapText(true);
                    advice.setText(bundle.getString("replace_hardpoint.restriction_advice"));
                    List<UnitCategory> restrictions = firstHardpoint.getCategoryRestrictions();
                    ListView<UnitCategory> restrictionView = new ListView<>();
                    restrictionView.getStyleClass().add("no-contrast");
                    VBox.setVgrow(restrictionView, Priority.ALWAYS);
                    restrictionView.getItems().addAll(UnitCategory.categories.stream().map(UnitCategory::new).toList());
                    restrictionView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
                    restrictionView.getSelectionModel().selectedItemProperty().addListener((obs) -> {
                        @SuppressWarnings("unchecked")
                        SeparatedList<UnitCategory> list = (SeparatedList<UnitCategory>) value;
                        list.clear();
                        list.addAll(restrictionView.getSelectionModel().getSelectedItems());
                    });
                    for (UnitCategory category : restrictions) {
                        int index = restrictionView.getItems().indexOf(category);
                        restrictionView.getSelectionModel().selectIndices(index);
                    }
                    parent.getChildren().addAll(advice, restrictionView);
                } else if (tag.equalsIgnoreCase(Tags.FIRE_INACCURACY_DISTANCE)) {
                    value = new ArrayList<Inaccuracy>();
                    TableView<Inaccuracy> inaccuracyView = new TableView<>();
                    inaccuracyView.setEditable(true);
                    VBox.setVgrow(inaccuracyView, Priority.ALWAYS);
                    TableColumn<Inaccuracy, String> unitCategory =
                            new TableColumn<>(bundle.getString("replace_hardpoint.inaccuracy_category"));
                    unitCategory.setMinWidth(110);
                    unitCategory.setCellValueFactory(param -> {
                        Inaccuracy deAccuracy = param.getValue();
                        return new ReadOnlyStringWrapper(deAccuracy.getCategory().toString());
                    });
                    TableColumn<Inaccuracy, Double> inaccuracy =
                            new TableColumn<>(bundle.getString("replace_hardpoint.inaccuracy_column"));
                    inaccuracy.setMinWidth(150);
                    inaccuracy.setCellFactory(TextFieldTableCell.forTableColumn(new StringConverter<>() {
                        @Override
                        public String toString(Double object) {
                            return String.valueOf(object);
                        }

                        @Override
                        public Double fromString(String string) {
                            return Double.parseDouble(string);
                        }
                    }));
                    inaccuracy.setCellValueFactory(param -> {
                        Inaccuracy deAccuracy = param.getValue();
                        return new ReadOnlyObjectWrapper<>(deAccuracy.getInaccuracy());
                    });
                    inaccuracy.setOnEditCommit(event -> {
                        event.getRowValue().setInaccuracy(event.getNewValue());
                    });
                    inaccuracyView.getColumns().add(unitCategory);
                    inaccuracyView.getColumns().add(inaccuracy);
                    List<Inaccuracy> inaccuracies = firstHardpoint.getFireInaccuracies();
                    for (String categoryName : UnitCategory.categories) {
                        UnitCategory category = new UnitCategory(categoryName);
                        Inaccuracy found = inaccuracies.stream()
                                .filter(i -> i.getCategory().equals(category))
                                .findFirst()
                                .orElse(null);
                        Inaccuracy item = Objects.requireNonNullElseGet(found, () -> new Inaccuracy(categoryName, 0.0));
                        inaccuracyView.getItems().add(item);
                        ((List<Inaccuracy>) value).add(item);
                    }
                    parent.getChildren().add(inaccuracyView);
                }
            }
        }

        // Was input build correctly?
        if (parent.getChildren().size() <= 1) {
            Label unknownType = new Label();
            unknownType.setWrapText(true);
            unknownType.setText(bundle.getString("replace_hardpoint.unsupported"));
            parent.getChildren().add(unknownType);
        }
    }

    private HBox buildButtonBar() {
        replaceButton = new Button(bundle.getString("alert.button.replace"));
        replaceButton.setDefaultButton(true);
        replaceButton.setOnAction(e -> onReplaceClicked());

        Button cancelButton = new Button(bundle.getString("alert.button.cancel"));
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> dialog.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(8, spacer, replaceButton, cancelButton);
        bar.setPadding(new Insets(10, 16, 10, 16));
        bar.setAlignment(Pos.CENTER_RIGHT);
        return bar;
    }

    private void onReplaceClicked() {
        result = new ArrayList<>(selectedHardpoints.size());
        for (int i = 0; i < selectedHardpoints.size(); i++) {
            HardpointChange change = new HardpointChange();
            change.hardpoint = selectedHardpoints.get(i);
            change.tag = tag;
            if (tag.equalsIgnoreCase("Name")) {
                int idx = range[0] + i;
                // Ignore end range because this may cause errors on user input
                int max = range[1];
                change.newValue = resolvePattern(String.valueOf(value), idx);
            } else {
                change.newValue = value;
            }
            result.add(change);
        }
        dialog.close();
    }

    // ─────────────────
    // Pattern System ──
    // ─────────────────

    /**
     * Resolves a pattern string for a given index. "Laser_(xx)" at index 3 → "Laser_03". Fields without a pattern token
     * get the index appended directly.
     */
    private String resolvePattern(String input, int index) {
        if (input == null || input.isBlank()) return input;
        Matcher matcher = PATTERN_TOKEN.matcher(input);
        if (!matcher.find()) return input + index;

        int width = matcher.group().length() - 2; // strip '(' and ')'
        String formatted = String.format("%0" + width + "d", index);
        return input.substring(0, matcher.start()) + formatted + input.substring(matcher.end());
    }

    /**
     * Validates a text field for pattern correctness. Applies the :error pseudo-class and shows the error label when
     * invalid.
     *
     * @return true if the field is valid
     */
    private boolean validatePatternField(TextField field, Label errorLabel) {
        String error = getPatternError(field.getText());
        boolean hasError = error != null;

        field.pseudoClassStateChanged(PSEUDO_ERROR, hasError);
        if (errorLabel != null) {
            errorLabel.setText(hasError ? error : "");
            errorLabel.setVisible(hasError);
            errorLabel.setManaged(hasError);
        }
        return !hasError;
    }

    /**
     * Returns a human-readable error description for an invalid pattern, or null if valid.
     */
    private String getPatternError(String text) {
        if (text == null || text.isBlank()) return null;

        Matcher m = PATTERN_MALFORMED.matcher(text);
        if (!m.find()) return null;

        String inner = m.group().substring(1, m.group().length() - 1);

        if (inner.isEmpty()) {
            return bundle.getString("multi_hardpoint.error.pattern_empty");
        }
        if (!inner.chars().allMatch(c -> c == 'x')) {
            return String.format(bundle.getString("multi_hardpoint.error.pattern_invalid_chars"), m.group());
        }
        long count = PATTERN_TOKEN.matcher(text).results().count();
        if (count > 1) {
            return bundle.getString("multi_hardpoint.error.pattern_multiple");
        }
        return null;
    }

    // ─────────────
    // Public API ──
    // ─────────────

    /**
     * Shows the dialog and blocks until it is closed.
     *
     * @return List of generated hardpoint templates, or empty if cancelled.
     */
    public Optional<List<HardpointChange>> showAndWait() {
        dialog.showAndWait();
        return Optional.ofNullable(result);
    }

    // ─────────────
    // Data Model ──
    // ─────────────

    public static class HardpointChange {
        private Hardpoint hardpoint;
        private String tag;
        private Object newValue;

        public Hardpoint getHardpoint() {
            return hardpoint;
        }

        public String getTag() {
            return tag;
        }

        public Object getNewValue() {
            return newValue;
        }

        @Override
        public String toString() {
            return "%s => %s".formatted(tag, newValue.toString());
        }
    }
}