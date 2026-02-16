package org.rawedit.unitseditor.components.dialog;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Pair;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.AutocompletionTextField;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.editors.AlamoObjectViewer;
import org.rawedit.unitseditor.hardpoints.Hardpoint;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Dialog for creating multiple hardpoints at once from a shared configuration template. Generates a sequence of
 * numbered hardpoints based on a name prefix and index range.
 */
public class MultiHardpointDialog {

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

    private List<HardpointTemplate> result = null;

    // Range
    private Spinner<Integer> spinnerRangeBegin;
    private Spinner<Integer> spinnerRangeEnd;

    // General
    private TextField fieldName;
    private Label labelNamePreview;
    private Label labelNameError;
    private ComboBox<String> comboType;
    private CheckBox checkTargetable;
    private CheckBox checkDestroyable;
    private Spinner<Double> spinnerHealth;
    private AutocompletionTextField fieldTooltip;

    // Bones
    private GridPane boneGrid;
    private TextField fieldAttachmentBone;
    private Label labelAttachmentBoneWarning;
    private TextField fieldCollisionBone;
    private Label labelCollisionBoneWarning;
    private TextField fieldDamageBone;
    private Label labelDamageBoneWarning;
    private TextField fieldParticleBone;
    private Label labelParticleBoneWarning;
    private TextField fieldFireBoneA;
    private TextField fieldFireBoneB;
    private Label labelFireBonesWarning;

    private VBox weaponSection;

    // Fire cone
    private Spinner<Double> spinnerConeWidth;
    private Spinner<Double> spinnerConeHeight;

    // Recharge
    private Spinner<Double> spinnerRechargeMin;
    private Spinner<Double> spinnerRechargeMax;

    // Firing
    private Spinner<Integer> spinnerPulseCount;
    private Spinner<Double> spinnerPulseDelay;
    private Spinner<Double> spinnerFireRange;

    // Projectile & SFX
    private AutocompletionTextField fieldProjectile;
    private AutocompletionTextField fieldFireSfx;

    private Button createButton;

    /**
     * @param availableBones Set of bone names that exist in the current model, used to validate entered bone names.
     */
    public MultiHardpointDialog(List<Bone> availableBones) {
        this.availableBones = availableBones;
        this.bundle = ResourceBundle.getBundle("org.rawedit.unitseditor.bundle.components", Locale.getDefault());
        initializeDialog();
    }

    private void initializeDialog() {
        VBox root = new VBox();
        root.getStyleClass().add("islands-window");

        BorderPane pane = new BorderPane();
        pane.setCenter(buildContent());
        pane.setBottom(buildButtonBar());

        VBox.setVgrow(pane, Priority.ALWAYS);
        root.getChildren().add(pane);

        Pair<Scene, Stage> pair = WindowBuilder.empty(root, 580, 740);
        dialog = pair.getValue();
        dialog.setTitle(bundle.getString("dialog.multi_hardpoint.title"));
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initModality(Modality.APPLICATION_MODAL);

        Scene scene = pair.getKey();
        scene.setFill(Color.TRANSPARENT);

        IslandsTitleBar titleBar = new IslandsTitleBar.Builder(root, dialog)
                .setTitle(bundle.getString("dialog.multi_hardpoint.title"))
                .enableMaximize(false)
                .enableMinimize(false)
                .install();
        titleBar.updateCloseButtonCorner(8);

        ResizeHandler resizeHandler = new ResizeHandler(dialog, (Region) scene.getRoot(),
                580, 740, Double.MAX_VALUE, Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
    }

    private Node buildContent() {
        VBox content = new VBox(12);
        content.setPadding(new Insets(16));
        weaponSection = buildWeaponSection();
        content.getChildren().addAll(
                buildPatternHintSection(),
                buildRangeSection(),
                new Separator(),
                buildGeneralSection(),
                new Separator(),
                buildBoneSection(),
                new Separator(),
                weaponSection
        );

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("no-contrast");
        return scroll;
    }

    // ───────────
    // Sections ──
    // ───────────

    /**
     * Collapsible hint explaining the (x+) pattern syntax.
     */
    private Node buildPatternHintSection() {
        Accordion accordion = new Accordion();
        accordion.getStyleClass().add("no-contrast");
        TitledPane toggle = new TitledPane();
        toggle.setText(bundle.getString("multi_hardpoint.hint.pattern_title"));
        toggle.getStyleClass().add("last-titled-pane");
        accordion.getPanes().add(toggle);

        Label body = new Label(bundle.getString("multi_hardpoint.hint.pattern_body"));
        body.setWrapText(true);
        toggle.setContent(body);

        return accordion;
    }

    /**
     * Range section — begin and end index shown side-by-side.
     */
    private VBox buildRangeSection() {
        spinnerRangeBegin = createIntSpinner(0, Integer.MAX_VALUE, 0);
        spinnerRangeEnd = createIntSpinner(1, Integer.MAX_VALUE, 1);

        spinnerRangeBegin.valueProperty().addListener((obs, old, val) -> {
            if (val >= spinnerRangeEnd.getValue()) {
                spinnerRangeEnd.getValueFactory().setValue(val + 1);
            }
            refreshAllDependentState();
        });
        spinnerRangeEnd.valueProperty().addListener((obs, old, val) -> refreshAllDependentState());

        HBox row = buildInlineRow(
                bundle.getString("multi_hardpoint.label.range_begin"), spinnerRangeBegin,
                bundle.getString("multi_hardpoint.label.range_end"), spinnerRangeEnd
        );
        return buildSection(bundle.getString("multi_hardpoint.section.range"), row);
    }

    /**
     * General section — name prefix with live preview, type, health, flags, tooltip.
     */
    private VBox buildGeneralSection() {
        fieldName = new TextField();
        fieldName.setPromptText(bundle.getString("multi_hardpoint.prompt.name"));
        fieldName.setMaxWidth(Double.MAX_VALUE);

        labelNamePreview = buildPreviewLabel();
        labelNameError = buildErrorLabel();

        fieldName.textProperty().addListener((obs, old, val) -> {
            validatePatternField(fieldName, labelNameError);
            refreshNamePreview();
            refreshBoneValidation();
            shouldEnableCreateButton();
        });

        comboType = new ComboBox<>();
        comboType.getItems().addAll(HardpointTypes.getTypes());
        comboType.getSelectionModel().selectFirst();
        comboType.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                setWeaponOptionsVisible(!HardpointTypes.isNoWeapon(newVal));
            }
        });
        comboType.setMaxWidth(Double.MAX_VALUE);

        spinnerHealth = createDoubleSpinner(0, Double.MAX_VALUE, 1800.0, 100.0);

        checkTargetable = new CheckBox(bundle.getString("multi_hardpoint.label.is_targetable"));
        checkTargetable.setSelected(true);
        checkDestroyable = new CheckBox(bundle.getString("multi_hardpoint.label.is_destroyable"));
        checkDestroyable.setSelected(true);
        HBox checkRow = new HBox(16, checkTargetable, checkDestroyable);
        checkRow.setAlignment(Pos.CENTER_LEFT);

        fieldTooltip = new AutocompletionTextField();
        String[] languages = Instance.getLanguageCollection().getLanguages();
        if (languages.length > 0) {
            fieldTooltip.getEntries().addAll(List.of(Instance.getLanguageCollection().getKeyStrings(languages[0])));
        }
        fieldTooltip.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = buildGrid();
        int row = 0;
        addGridRow(grid, bundle.getString("multi_hardpoint.label.name_prefix"), fieldName, row++);
        grid.add(labelNameError, 1, row++);
        grid.add(labelNamePreview, 1, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.type"), comboType, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.health"), spinnerHealth, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.flags"), checkRow, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.tooltip"), fieldTooltip, row);

        return buildSection(bundle.getString("multi_hardpoint.section.general"), grid);
    }

    /**
     * Bone section — Fire Bone A/B side-by-side; each field has a bone-existence warning below it.
     */
    private VBox buildBoneSection() {
        fieldAttachmentBone = createBoneTextField("(required)");
        labelAttachmentBoneWarning = buildWarningLabel();

        fieldCollisionBone = createBoneTextField("(optional)");
        labelCollisionBoneWarning = buildWarningLabel();

        fieldDamageBone = createBoneTextField("(optional)");
        labelDamageBoneWarning = buildWarningLabel();

        fieldParticleBone = createBoneTextField("(optional)");
        labelParticleBoneWarning = buildWarningLabel();

        fieldFireBoneA = createBoneTextField("(optional)");
        fieldFireBoneB = createBoneTextField("(optional)");
        labelFireBonesWarning = buildWarningLabel();

        wireBoneField(fieldAttachmentBone, labelAttachmentBoneWarning);
        wireBoneField(fieldCollisionBone, labelCollisionBoneWarning);
        wireBoneField(fieldDamageBone, labelDamageBoneWarning);
        wireBoneField(fieldParticleBone, labelParticleBoneWarning);
        wireBoneField(fieldFireBoneA, labelFireBonesWarning);
        wireBoneField(fieldFireBoneB, labelFireBonesWarning);

        HBox attachmentLabel = new HBox();
        attachmentLabel.setSpacing(8);
        attachmentLabel.setAlignment(Pos.CENTER_LEFT);
        attachmentLabel.getChildren().add(new Label(bundle.getString("multi_hardpoint.label.attachment_bone")));
        Button boneView = new Button();
        boneView.setStyle("-fx-padding: 4");
        SvgImageView boneIcon = new SvgImageView();
        boneIcon.setFitWidth(20);
        boneIcon.setFitHeight(20);
        boneIcon.setPath("/org/rawedit/unitseditor/assets/icons/bone.svg");
        boneView.setGraphic(boneIcon);
        boneView.setOnAction(this::showBoneView);
        VBox spacer = new VBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        attachmentLabel.getChildren().add(spacer);
        attachmentLabel.getChildren().add(boneView);

        boneGrid = buildGrid();
        int row = 0;
        addGridRow(boneGrid, attachmentLabel, fieldAttachmentBone, row++);
        boneGrid.add(labelAttachmentBoneWarning, 1, row++);
        addGridRow(boneGrid, bundle.getString("multi_hardpoint.label.collision_bone"), fieldCollisionBone, row++);
        boneGrid.add(labelCollisionBoneWarning, 1, row++);
        addGridRow(boneGrid, bundle.getString("multi_hardpoint.label.damage_bone"), fieldDamageBone, row++);
        boneGrid.add(labelDamageBoneWarning, 1, row++);
        addGridRow(boneGrid, bundle.getString("multi_hardpoint.label.particle_bone"), fieldParticleBone, row++);
        boneGrid.add(labelParticleBoneWarning, 1, row++);
        addGridRow(boneGrid, bundle.getString("multi_hardpoint.label.fire_bones"),
                buildDualInput(fieldFireBoneA, fieldFireBoneB), row++);
        boneGrid.add(labelFireBonesWarning, 1, row);

        return buildSection(bundle.getString("multi_hardpoint.section.bones"), boneGrid);
    }

    /**
     * Weapon section — related spinners shown side-by-side.
     */
    private VBox buildWeaponSection() {
        Label projectileWarningLabel = new Label();
        projectileWarningLabel.setVisible(true);
        projectileWarningLabel.setManaged(true);
        projectileWarningLabel.setWrapText(true);
        projectileWarningLabel.setText("⚠ " + bundle.getString("multi_hardpoint.label.fire_projectile.empty"));
        fieldProjectile = new AutocompletionTextField();
        fieldProjectile.getEntries().addAll(Instance.getProjectileData().getAllProjectileNames());
        fieldProjectile.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null || newVal.isEmpty()) {
                projectileWarningLabel.setVisible(true);
                projectileWarningLabel.setManaged(true);
                projectileWarningLabel.setText("⚠ " + bundle.getString("multi_hardpoint.label.fire_projectile.empty"));
                return;
            }
            if (Instance.lookupProjectileIdentifier(newVal).isEmpty()) {
                projectileWarningLabel.setVisible(true);
                projectileWarningLabel.setManaged(true);
                projectileWarningLabel.setText("⚠ "
                        + bundle.getString("multi_hardpoint.label.fire_projectile.not_found"));
                return;
            }
            projectileWarningLabel.setVisible(false);
            projectileWarningLabel.setManaged(false);
        });
        fieldFireSfx = new AutocompletionTextField();
        spinnerConeWidth = createDoubleSpinner(0, 360, 5.0, 0.5);
        spinnerConeHeight = createDoubleSpinner(0, 360, 20.0, 0.5);
        spinnerRechargeMin = createDoubleSpinner(0, Double.MAX_VALUE, 1.0, 0.5);
        spinnerRechargeMax = createDoubleSpinner(0, Double.MAX_VALUE, 1.0, 0.5);
        spinnerPulseCount = createIntSpinner(0, Integer.MAX_VALUE, 1);
        spinnerPulseDelay = createDoubleSpinner(0, Double.MAX_VALUE, 0.1, 0.1);
        spinnerFireRange = createDoubleSpinner(0, Double.MAX_VALUE, 1200.0, 50.0);

        spinnerRechargeMin.valueProperty().addListener((obs, old, val) -> {
            if (val > spinnerRechargeMax.getValue()) {
                spinnerRechargeMax.getValueFactory().setValue(val);
            }
        });

        GridPane grid = buildGrid();
        int row = 0;
        addGridRow(grid, bundle.getString("multi_hardpoint.label.fire_projectile"), fieldProjectile, row++);
        grid.add(projectileWarningLabel, 1, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.fire_cone"), buildInlineRow(
                bundle.getString("multi_hardpoint.label.fire_cone_width"), spinnerConeWidth,
                bundle.getString("multi_hardpoint.label.fire_cone_height"), spinnerConeHeight), row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.recharge"), buildInlineRow(
                bundle.getString("multi_hardpoint.label.recharge_min"), spinnerRechargeMin,
                bundle.getString("multi_hardpoint.label.recharge_max"), spinnerRechargeMax), row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.pulse"), buildInlineRow(
                bundle.getString("multi_hardpoint.label.pulse_count"), spinnerPulseCount,
                bundle.getString("multi_hardpoint.label.pulse_delay"), spinnerPulseDelay), row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.fire_range"), spinnerFireRange, row++);
        addGridRow(grid, bundle.getString("multi_hardpoint.label.fire_sfx"), fieldFireSfx, row);

        return buildSection(bundle.getString("multi_hardpoint.section.weapon"), grid);
    }

    private HBox buildButtonBar() {
        createButton = new Button(bundle.getString("alert.button.create"));
        createButton.setDefaultButton(true);
        createButton.setDisable(true);
        createButton.setOnAction(e -> onCreateClicked());

        Button cancelButton = new Button(bundle.getString("alert.button.cancel"));
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> dialog.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bar = new HBox(8, spacer, createButton, cancelButton);
        bar.setPadding(new Insets(10, 16, 10, 16));
        bar.setAlignment(Pos.CENTER_RIGHT);
        return bar;
    }

    private void setWeaponOptionsVisible(boolean visible) {
        weaponSection.setVisible(visible);
        weaponSection.setManaged(visible);
        Label label = (Label) FXUtil.getChildFromGridPane(boneGrid, 0, 8);
        label.setVisible(visible);
        label.setManaged(visible);
        Node content = FXUtil.getChildFromGridPane(boneGrid, 1, 8);
        content.setVisible(visible);
        content.setManaged(visible);
    }

    private void shouldEnableCreateButton() {
        boolean valid = true;
        valid &= !fieldName.getText().isEmpty();
        valid &= !fieldAttachmentBone.getText().isEmpty();
        valid &= validatePatternField(fieldName, labelNameError);
        valid &= validatePatternField(fieldAttachmentBone, null);
        valid &= validatePatternField(fieldCollisionBone, null);
        valid &= validatePatternField(fieldDamageBone, null);
        valid &= validatePatternField(fieldParticleBone, null);
        valid &= validatePatternField(fieldFireBoneA, null);
        valid &= validatePatternField(fieldFireBoneB, null);
        createButton.setDisable(!valid);
    }

    private void showBoneView(ActionEvent event) {
        TreeView<String> boneTree = new TreeView<>();
        // Populate the TreeView
        Map<Integer, TreeItem<String>> createdItems = new HashMap<>();
        TreeItem<String> root = new TreeItem<>(AlamoObjectViewer.ROOT);
        boneTree.setRoot(root);
        createdItems.put(0, root);
        List<Bone> bonesVisited = new ArrayList<>();
        int parentIndex = 0;
        while (parentIndex < availableBones.size()) {
            root = createdItems.get(parentIndex);
            final int finalParentIndex = parentIndex;
            for (Bone b : availableBones.stream().filter(b -> b.getParentIndex() == finalParentIndex).toList()) {
                if (bonesVisited.contains(b)) continue;
                bonesVisited.add(b);
                TreeItem<String> bone = new TreeItem<>(b.getName());
                createdItems.put(availableBones.indexOf(b), bone);
                root.getChildren().add(bone);
            }
            parentIndex++;
        }
        boneTree.getRoot().setExpanded(true);
        boneTree.setMaxHeight(500);
        // Show the Dialog
        Alert alert = new DialogBuilder()
                .setTitle("Bone Inspector")
                .setContent(boneTree)
                .build();
        alert.getButtonTypes().addAll(ButtonType.APPLY, ButtonType.CANCEL);
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.APPLY) {
            TreeItem<String> selected = boneTree.getSelectionModel().getSelectedItem();
            if (selected != null) {
                fieldAttachmentBone.setText(selected.getValue());
            }
        }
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

    private void refreshNamePreview() {
        String text = fieldName.getText().trim();
        if (text.isEmpty() || getPatternError(text) != null) {
            setLabelHidden(labelNamePreview);
            return;
        }

        int begin = spinnerRangeBegin.getValue();
        int end = spinnerRangeEnd.getValue();
        int count = end - begin + 1;
        String preview = String.format("%s → %s  (%s)",
                resolvePattern(text, begin),
                resolvePattern(text, end),
                String.format(bundle.getString("multi_hardpoint.preview.count"), count));

        labelNamePreview.setText(preview);
        labelNamePreview.setVisible(true);
        labelNamePreview.setManaged(true);
    }

    /**
     * Re-runs name preview and bone validation when range spinners change.
     */
    private void refreshAllDependentState() {
        refreshNamePreview();
        refreshBoneValidation();
    }

    // Bone Validation

    /**
     * Attaches a change listener that runs pattern syntax and bone existence checks.
     */
    private void wireBoneField(TextField field, Label warningLabel) {
        field.textProperty().addListener((obs, old, val) -> {
            validatePatternField(field, null);
            validateBoneExistence(field, warningLabel);
            shouldEnableCreateButton();
        });
    }

    /**
     * Resolves all names generated by the field's pattern over the current range and reports those that do not exist in
     * {@code availableBones}.
     */
    private void validateBoneExistence(TextField field, Label warningLabel) {
        String text = field.getText().trim();

        if (text.isEmpty() || availableBones == null || availableBones.isEmpty()) {
            setLabelHidden(warningLabel);
            return;
        }

        int begin = spinnerRangeBegin.getValue();
        int end = spinnerRangeEnd.getValue();

        List<String> missing = IntStream.rangeClosed(begin, end)
                .mapToObj(i -> resolvePattern(text, i))
                .filter(name -> availableBones.stream().map(Bone::getName).noneMatch(n -> n.equals(name)))
                .toList();

        if (missing.isEmpty()) {
            setLabelHidden(warningLabel);
            return;
        }

        int overflow = missing.size() - 5;
        String names = missing.stream().limit(5).collect(Collectors.joining(", "));
        String suffix = overflow > 0
                ? String.format(bundle.getString("multi_hardpoint.warning.bones_and_more"), overflow)
                : bundle.getString("multi_hardpoint.warning.bones");

        warningLabel.setText("⚠ %s %s".formatted(names, suffix));
        warningLabel.setVisible(true);
        warningLabel.setManaged(true);
    }

    private void refreshBoneValidation() {
        validateBoneExistence(fieldAttachmentBone, labelAttachmentBoneWarning);
        validateBoneExistence(fieldCollisionBone, labelCollisionBoneWarning);
        validateBoneExistence(fieldDamageBone, labelDamageBoneWarning);
        validateBoneExistence(fieldParticleBone, labelParticleBoneWarning);
        validateBoneExistence(fieldFireBoneA, labelFireBonesWarning);
        validateBoneExistence(fieldFireBoneB, labelFireBonesWarning);
    }

    // Create Action

    private void onCreateClicked() {
        boolean valid = true;
        valid &= validatePatternField(fieldName, labelNameError);
        valid &= validatePatternField(fieldAttachmentBone, null);
        valid &= validatePatternField(fieldCollisionBone, null);
        valid &= validatePatternField(fieldDamageBone, null);
        valid &= validatePatternField(fieldParticleBone, null);
        valid &= validatePatternField(fieldFireBoneA, null);
        valid &= validatePatternField(fieldFireBoneB, null);
        if (!valid) return;

        if (fieldName.getText().trim().isEmpty()) {
            new DialogBuilder()
                    .setAlertType(javafx.scene.control.Alert.AlertType.WARNING)
                    .setTitle(bundle.getString("multi_hardpoint.alert.no_name.title"))
                    .setContentText(bundle.getString("multi_hardpoint.alert.no_name.content"))
                    .build()
                    .showAndWait();
            return;
        }

        if (fieldAttachmentBone.getText().trim().isEmpty()) {
            new DialogBuilder()
                    .setAlertType(javafx.scene.control.Alert.AlertType.WARNING)
                    .setTitle(bundle.getString("multi_hardpoint.alert.no_bone.title"))
                    .setContentText(bundle.getString("multi_hardpoint.alert.no_bone.content"))
                    .build()
                    .showAndWait();
            return;
        }

        int begin = spinnerRangeBegin.getValue();
        int end = spinnerRangeEnd.getValue();

        result = new ArrayList<>();
        for (int i = begin; i <= end; i++) {
            result.add(buildTemplate(i));
        }

        dialog.close();
    }

    private HardpointTemplate buildTemplate(int index) {
        HardpointTemplate t = new HardpointTemplate();
        t.name = resolvePattern(fieldName.getText().trim(), index);
        t.type = comboType.getValue();
        t.isTargetable = checkTargetable.isSelected();
        t.isDestroyable = checkDestroyable.isSelected();
        t.health = spinnerHealth.getValue();
        t.tooltipText = fieldTooltip.getText().trim();

        t.attachmentBone = resolvePattern(fieldAttachmentBone.getText().trim(), index);
        t.collisionBone = resolvePattern(fieldCollisionBone.getText().trim(), index);
        t.damageBone = resolvePattern(fieldDamageBone.getText().trim(), index);
        t.particleBone = resolvePattern(fieldParticleBone.getText().trim(), index);
        t.fireBoneA = resolvePattern(fieldFireBoneA.getText().trim(), index);
        t.fireBoneB = resolvePattern(fieldFireBoneB.getText().trim(), index);

        t.fireConeWidth = spinnerConeWidth.getValue();
        t.fireConeHeight = spinnerConeHeight.getValue();
        t.rechargeMin = spinnerRechargeMin.getValue();
        t.rechargeMax = spinnerRechargeMax.getValue();
        t.pulseCount = spinnerPulseCount.getValue();
        t.pulseDelay = spinnerPulseDelay.getValue();
        t.fireRange = spinnerFireRange.getValue();

        t.fireProjectile = fieldProjectile.getText().trim();
        t.fireSfxEvent = fieldFireSfx.getText().trim();
        return t;
    }

    // ── Layout Helpers ────────────────────────────────────────────────────────

    private VBox buildSection(String title, Node content) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("section-title");
        return new VBox(8, titleLabel, content);
    }

    private GridPane buildGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);

        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(160);
        labelCol.setPrefWidth(160);

        ColumnConstraints inputCol = new ColumnConstraints();
        inputCol.setHgrow(Priority.ALWAYS);
        inputCol.setFillWidth(true);

        grid.getColumnConstraints().addAll(labelCol, inputCol);
        return grid;
    }

    private void addGridRow(GridPane grid, String labelText, Region input, int row) {
        input.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(input, Priority.ALWAYS);
        GridPane.setFillWidth(input, true);
        grid.add(new Label(labelText), 0, row);
        grid.add(input, 1, row);
    }

    private void addGridRow(GridPane grid, Node label, Region input, int row) {
        input.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(input, Priority.ALWAYS);
        GridPane.setFillWidth(input, true);
        grid.add(label, 0, row);
        grid.add(input, 1, row);
    }

    private void addGridRow(GridPane grid, String labelText, Node input, int row) {
        GridPane.setHgrow(input, Priority.ALWAYS);
        grid.add(new Label(labelText), 0, row);
        grid.add(input, 1, row);
    }

    /**
     * Side-by-side label-input pairs for related fields like Min/Max or A/B.
     */
    private HBox buildInlineRow(String label1, Region input1, String label2, Region input2) {
        Label l1 = new Label(label1);
        Label l2 = new Label(label2);
        l1.setMinWidth(Region.USE_PREF_SIZE);
        l2.setMinWidth(Region.USE_PREF_SIZE);

        input1.setMaxWidth(Double.MAX_VALUE);
        input2.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(input1, Priority.ALWAYS);
        HBox.setHgrow(input2, Priority.ALWAYS);

        HBox row = new HBox(8, l1, input1, l2, input2);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    /**
     * Two inputs without labels, equal width — used for Fire Bone A/B.
     */
    private HBox buildDualInput(Region input1, Region input2) {
        input1.setMaxWidth(Double.MAX_VALUE);
        input2.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(input1, Priority.ALWAYS);
        HBox.setHgrow(input2, Priority.ALWAYS);
        HBox row = new HBox(8, input1, input2);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private TextField createBoneTextField(String promptText) {
        TextField field = new TextField();
        if (promptText != null) field.setPromptText(promptText);
        field.setMaxWidth(Double.MAX_VALUE);
        return field;
    }

    private Label buildPreviewLabel() {
        Label label = new Label();
        label.getStyleClass().add("preview-label");
        label.setWrapText(true);
        setLabelHidden(label);
        return label;
    }

    private Label buildErrorLabel() {
        Label label = new Label();
        label.getStyleClass().add("error-label");
        label.setWrapText(true);
        setLabelHidden(label);
        return label;
    }

    private Label buildWarningLabel() {
        Label label = new Label();
        label.getStyleClass().add("warning-label");
        label.setWrapText(true);
        setLabelHidden(label);
        return label;
    }

    private void setLabelHidden(Label label) {
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }

    private Spinner<Integer> createIntSpinner(int min, int max, int initial) {
        return FXUtil.createIntSpinner(min, max, initial);
    }

    private Spinner<Double> createDoubleSpinner(double min, double max, double initial, double step) {
        return FXUtil.createDoubleSpinner(min, max, initial, step);
    }

    // ─────────────
    // Public API ──
    // ─────────────

    /**
     * Shows the dialog and blocks until it is closed.
     *
     * @return List of generated hardpoint templates, or empty if cancelled.
     */
    public Optional<List<HardpointTemplate>> showAndWait() {
        dialog.showAndWait();
        return Optional.ofNullable(result);
    }

    // ─────────────
    // Data Model ──
    // ─────────────

    /**
     * Immutable data container for a single generated hardpoint configuration.
     */
    public static class HardpointTemplate {
        private static final Logger log = Logger.getClientInstance();

        private String name;
        private String type;
        private boolean isTargetable;
        private boolean isDestroyable;
        private double health;
        private String tooltipText;

        private String attachmentBone;
        private String collisionBone;
        private String damageBone;
        private String particleBone;
        private String fireBoneA;
        private String fireBoneB;

        private double fireConeWidth;
        private double fireConeHeight;
        private double rechargeMin;
        private double rechargeMax;
        private int pulseCount;
        private double pulseDelay;
        private double fireRange;

        private String fireProjectile;
        private String fireSfxEvent;

        public Hardpoint apply(Hardpoint hardpoint) {
            hardpoint.setName(name);
            hardpoint.setType(type);
            boolean isWeapon = !HardpointTypes.isNoWeapon(type);
            hardpoint.setTargetable(isTargetable);
            hardpoint.setDestroyable(isDestroyable);
            hardpoint.setHealth(health);
            hardpoint.setTooltipText(tooltipText);
            hardpoint.setAttachmentBone(attachmentBone);
            if (collisionBone != null && !collisionBone.isEmpty()) hardpoint.setCollisionBone(collisionBone);
            if (damageBone != null && !damageBone.isEmpty()) hardpoint.setDamageBone(damageBone);
            if (particleBone != null && !particleBone.isEmpty()) hardpoint.setParticlesBone(particleBone);
            if (isWeapon) {
                if (fireBoneA != null && !fireBoneA.isEmpty()) hardpoint.setFireBoneA(fireBoneA);
                if (fireBoneB != null && !fireBoneB.isEmpty()) hardpoint.setFireBoneB(fireBoneB);
                hardpoint.setConeWidth(fireConeWidth);
                hardpoint.setConeHeight(fireConeHeight);
                hardpoint.setMinRechargeSeconds(rechargeMin);
                hardpoint.setMaxRechargeSeconds(rechargeMax);
                hardpoint.setFireCount(pulseCount);
                hardpoint.setFireDelay(pulseDelay);
                hardpoint.setFireRange(fireRange);
                Projectile projectile = Instance.getProjectileData()
                        .loadProjectileByName(fireProjectile, hardpoint.getProblems());
                if (projectile != null) {
                    hardpoint.setFireProjectile(projectile);
                } else {
                    log.error("Projectile '%s' not found for Hardpoint '%s'".formatted(fireProjectile,
                            hardpoint.getName()));
                }
                hardpoint.setFireSound(fireSfxEvent);
            }
            hardpoint.validate(null);
            return hardpoint;
        }
    }
}