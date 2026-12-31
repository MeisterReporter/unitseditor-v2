package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.dialog.MultiHardpointDialog;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.form.Field;
import org.rawedit.unitseditor.components.editors.form.FormModel;
import org.rawedit.unitseditor.components.editors.form.FormThread;
import org.rawedit.unitseditor.components.editors.form.ObjectEditor;
import org.rawedit.unitseditor.components.editors.form.ObjectForm;
import org.rawedit.unitseditor.components.editors.form.ObjectForm.Reading;
import org.rawedit.unitseditor.components.editors.form.ObjectForm.Target;
import org.rawedit.unitseditor.components.editors.form.ObjectList;
import org.rawedit.unitseditor.components.editors.form.Place;
import org.rawedit.unitseditor.components.editors.unit.DamageSettings;
import org.rawedit.unitseditor.components.editors.unit.HardpointDialogs;
import org.rawedit.unitseditor.components.editors.unit.HardpointPanel;
import org.rawedit.unitseditor.components.editors.unit.HardpointStore;
import org.rawedit.unitseditor.components.editors.unit.Models;
import org.rawedit.unitseditor.components.editors.unit.ProblemList;
import org.rawedit.unitseditor.components.editors.unit.Projectiles;
import org.rawedit.unitseditor.components.editors.unit.SummaryCard;
import org.rawedit.unitseditor.components.editors.unit.UnitProblem;
import org.rawedit.unitseditor.components.editors.unit.UnitSummary;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.TagContext;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The editor for files with units. In addition to the form of the unit it has one for its hardpoints, which are in other
 * files, a summary of the combat values and a list of problems.
 */
public class UnitEditor extends ObjectEditor implements HardpointPanel.Actions {

    private static final Logger log = Logger.getClientInstance();
    private static final String HARDPOINTS = "HardPoints";
    private static final Place HARDPOINTS_PLACE = Place.OBJECT.child(HARDPOINTS, 0);
    private static final List<String> MODEL_TAGS = List.of("Space_Model_Name", "Land_Model_Name", "Ground_Model_Name");

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/unit_editor",
            Language.getLocale(), getClass().getClassLoader());
    private final ResourceBundle docsTexts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), getClass().getClassLoader());
    private final UnitEditorSettings settings = SettingsManager.getInstance().getProject(UnitEditorSettings.class);

    private final HardpointStore store = new HardpointStore();
    private final ObjectForm hardpointForm = new ObjectForm(store.area(), translations, icons);
    private final HardpointPanel hardpoints = new HardpointPanel(texts, this);
    private final SummaryCard summary = new SummaryCard(texts);
    private final Models models = new Models();
    /** What makes up the weapon of a unit itself. */
    private static final List<String> WEAPON_TAGS = List.of("Projectile_Types", "Projectile_Fire_Pulse_Count",
            "Projectile_Fire_Pulse_Delay_Seconds", "Projectile_Fire_Recharge_Seconds");
    /** What the shown unit fires without a hardpoint. */
    private List<String> ownProjectiles = List.of();
    private final Projectiles projectiles = new Projectiles();

    private final ToggleButton unitsToggle = EditorUi.textToggle(texts.getString("units"), texts.getString("units"));
    private final ToggleButton hardpointsToggle = EditorUi.textToggle("", "Hardpoints");
    private final VBox left;
    private final ProblemList problems = new ProblemList(texts.getString("problems.none"), this::open);
    private final Label problemCount = new Label();
    private final SidebarItem[] sidebarItems;
    private final PauseTransition checkDelay = new PauseTransition(Duration.millis(400));

    /** Names of the hardpoints of the shown unit, also if it inherits them. */
    private List<String> names = List.of();
    /** Hardpoints with a problem. */
    private Set<String> faulty = Set.of();
    private boolean hardpointsChanged;
    private boolean unitChangedLast;
    private boolean disposed;
    private int request;
    /** The model of the shown unit, read by background threads. */
    private volatile String model = "";
    /** The model of the shown hardpoint, or empty. */
    private volatile String hardpointModel = "";

    public UnitEditor() {
        HBox switcher = new HBox(2, unitsToggle, hardpointsToggle);
        switcher.getStyleClass().addAll("view-switch", "list-switch");
        StackPane lists = new StackPane(objects, hardpoints);
        VBox.setVgrow(lists, Priority.ALWAYS);
        left = new VBox(switcher, lists);
        left.getStyleClass().add("object-list");
        left.setMinWidth(160);
        SplitPane.setResizableWithParent(left, false);
        forms.getChildren().add(hardpointForm);
        form.setTop(summary);
        objects.setPrompt(texts.getString("units.search"));
        unitsToggle.setOnAction(event -> showHardpoints(false));
        hardpointsToggle.setOnAction(event -> showHardpoints(true));
        showHardpoints(false);
        updateHardpoints();

        hardpoints.list.setOnSelected(selected -> {
            hardpoints.updateButtons();
            List<Target> targets = selected.stream().filter(i -> i.index() >= 0)
                    .map(i -> new Target(i.name(), i.index())).toList();
            hardpointForm.setPlaceholder(texts.getString(isInUnitSelected() ? "hardpoints.in_unit.open"
                    : "hardpoints.none"));
            hardpointForm.show(targets);
        });
        hardpoints.list.view().addEventHandler(MouseEvent.MOUSE_CLICKED, event -> openInUnit());
        hardpoints.list.view().addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) openInUnit();
        });
        hardpointForm.setOnRead(reading -> {
            if (!isInUnitSelected()) {
                hardpoints.list.select(hardpointForm.targets().stream().map(Target::index).toList());
            }
            hardpointModel = hardpointForm.model() == null ? "" : hardpointForm.model().fields().stream()
                    .filter(f -> f.tag().equalsIgnoreCase(Tags.MODEL_TO_ATTACH)).map(Field::value).findFirst()
                    .orElse("");
        });
        hardpointForm.setPlaceholder(texts.getString("hardpoints.none"));
        hardpointForm.setOnRenamed(this::renameReferences);
        hardpointForm.setOptions(UnitProblem::isBone, this::bones);
        hardpointForm.setOnUndo(this::undo);
        xml.codeArea().plainTextChanges().subscribe(change -> unitChangedLast = true);
        store.area().plainTextChanges().subscribe(change -> {
            unitChangedLast = false;
            updateHardpointsChanged();
            checkDelay.playFromStart();
        });
        store.area().undoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        store.area().redoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        checkDelay.setOnFinished(event -> check());

        problemCount.getStyleClass().add("badge");
        problemCount.setVisible(false);
        ScrollPane settingsPane = new ScrollPane(new DamageSettings(settings, texts, this::check));
        settingsPane.setFitToWidth(true);
        settingsPane.getStyleClass().add("side-panel-scroll");
        sidebarItems = new SidebarItem[]{
                sidebarItem("alert.svg", "problems", problems, problemCount),
                sidebarItem("settings.svg", "settings", settingsPane, null)
        };
        Instance.addFilesChangedListener(filesChanged);
    }

    private SidebarItem sidebarItem(String icon, String title, Node content, Label badge) {
        SvgImageView image = new SvgImageView();
        image.setFitWidth(16);
        image.setFitHeight(16);
        image.setPath("/org/rawedit/unitseditor/assets/icons/" + icon);
        StackPane graphic = new StackPane(image);
        if (badge != null) {
            badge.setTranslateX(7);
            badge.setTranslateY(-7);
            badge.setAlignment(Pos.CENTER);
            graphic.getChildren().add(badge);
        }
        ToggleButton button = new ToggleButton();
        button.getStyleClass().add("icon-button");
        button.setStyle("-fx-padding: 4;");
        button.setGraphic(graphic);
        button.setTooltip(new Tooltip(texts.getString(title)));
        Label header = new Label(texts.getString(title));
        header.getStyleClass().add("page-header");
        VBox panel = new VBox(8, header, content);
        panel.getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/editors.css"));
        panel.getStyleClass().addAll("asset-editor", "unit-sidebar");
        VBox.setVgrow(content, Priority.ALWAYS);
        return new SidebarItem(button, panel, SidebarItem.RIGHT);
    }

    // --------
    // Views --
    // --------

    @Override
    public void loadFile(File file) {
        super.loadFile(file);
        if (settings.getBool(UnitEditorSettings.KEY_SHOW_FORM)) showForm(true);
    }

    @Override
    protected void choose(boolean form) {
        super.choose(form);
        settings.set(UnitEditorSettings.KEY_SHOW_FORM, form);
        settings.save();
    }

    @Override
    public void showForm(boolean shown) {
        super.showForm(shown);
        hardpointForm.setActive(shown);
        if (!shown) hardpointForm.commit();
    }

    private boolean isHardpoints() {
        return hardpointForm.isVisible();
    }

    /** Whether the weapon of the unit itself is selected in the list of the hardpoints. */
    private boolean isInUnitSelected() {
        List<ObjectList.Item> selected = hardpoints.list.selected();
        return selected.size() == 1 && selected.getFirst().index() == HardpointPanel.IN_UNIT;
    }

    /** The weapon of the unit itself consists of tags of the unit. */
    private void openInUnit() {
        if (!isInUnitSelected()) return;
        showHardpoints(false);
        form.goToTags(WEAPON_TAGS);
    }

    private void showHardpoints(boolean shown) {
        unitsToggle.setSelected(!shown);
        hardpointsToggle.setSelected(shown);
        EditorUi.setShown(objects, !shown);
        EditorUi.setShown(hardpoints, shown);
        EditorUi.setShown(form, !shown);
        EditorUi.setShown(hardpointForm, shown);
        if (shown && hardpointForm.targets().isEmpty()) hardpoints.list.view().getSelectionModel().selectFirst();
        updateButtons();
    }

    @Override
    protected Node listPanel() {
        return left;
    }

    @Override
    protected void showList(boolean shown) {
        super.showList(true);
    }

    @Override
    protected void goTo(int offset) {
        showHardpoints(false);
        super.goTo(offset);
    }

    private void open(UnitProblem problem) {
        showForm(true);
        if (!problem.hardpoint()) {
            goTo(problem.offset());
            return;
        }
        showHardpoints(true);
        List<Element> all = store.hardpoints();
        int index = HardpointStore.indexOf(all, problem.object());
        if (index < 0) return;
        hardpointForm.show(List.of(new Target(all.get(index).name(), index)));
        hardpointForm.goTo(problem.offset());
    }

    /** The hardpoints of a unit are a list in its own text, so there are changes of both. The newest one comes first. */
    @Override
    protected CodeArea editedArea(boolean redo) {
        CodeArea unit = super.editedArea(redo);
        // The constructor of the base class asks as well
        if (store == null || !isForm() || !isHardpoints()) return unit;
        CodeArea newest = unitChangedLast ? unit : store.area(), other = unitChangedLast ? store.area() : unit;
        return (redo ? newest.isRedoAvailable() : newest.isUndoAvailable()) ? newest : other;
    }

    @Override
    protected void undo(boolean redo) {
        hardpointForm.commit();
        super.undo(redo);
    }

    @Override
    public void find(boolean replace) {
        if (isForm() && isHardpoints() && !replace) hardpointForm.focusFilter();
        else super.find(replace);
    }

    @Override
    public void recheck() {
        super.recheck();
        hardpointForm.refresh();
        checkDelay.playFromStart();
    }

    @Override
    public void textChanged(String language, String key) {
        super.textChanged(language, key);
        hardpointForm.refresh();
    }

    // -------------
    // Hardpoints --
    // -------------

    @Override
    protected void formRead(Reading reading) {
        super.formRead(reading);
        FormModel unit = form.model();
        if (unit == null) return;
        String list = "";
        for (Field field : unit.fields()) {
            if (field.tag().equalsIgnoreCase(HARDPOINTS)) {
                list = field.value().isEmpty() && field.inherited() != null ? field.inherited().value() : field.value();
                break;
            }
        }
        names = XmlEdits.items(list);
        findHardpoints(names);
        updateHardpoints();
        checkDelay.playFromStart();
    }

    /** Reads hardpoints from their files. Those that are known already are only read again if that is wanted. */
    private void findHardpoints(List<String> wanted) {
        List<Element> known = store.hardpoints();
        load(wanted.stream().filter(name -> HardpointStore.indexOf(known, name) < 0).toList());
    }

    private void load(List<String> wanted) {
        if (wanted.isEmpty()) return;
        // Another editor may have changes that are not saved yet
        Map<File, String> open = new HashMap<>();
        EditorArea area = editorArea();
        if (area != null) area.getOpenTabs().forEach((file, tab) -> {
            if (tab.getEditor() != null && tab.getEditor().codeArea() != null && tab.getEditor().hasUnsavedChanges()) {
                open.put(file, tab.getEditor().codeArea().getText());
            }
        });
        FormThread.run(() -> HardpointStore.find(wanted, open), found -> {
            if (disposed || !store.add(found)) return;
            updateHardpoints();
            hardpointForm.refresh();
        });
    }

    private void updateHardpoints() {
        String text = store.area().getText();
        List<Element> all = XmlOutline.of(text).objects();
        List<ObjectList.Item> items = new ArrayList<>();
        for (String name : names) {
            int index = HardpointStore.indexOf(all, name);
            if (index < 0) {
                items.add(new ObjectList.Item(name, texts.getString("hardpoints.missing"), -1, true));
                continue;
            }
            UnitSummary.Values values = UnitSummary.Values.of(text, all.get(index), Map.of());
            String type = values.text(Tags.TYPE).replaceFirst("(?i)^HARD_POINT_", "").replace('_', ' ')
                    .toLowerCase(Locale.ROOT);
            String projectile = values.text(Tags.FIRE_PROJECTILE_TYPE);
            String detail = store.origin(index).file() == null ? texts.getString("hardpoints.new") + " · " + type : type;
            items.add(new ObjectList.Item(all.get(index).name(), projectile.isEmpty() ? detail
                    : detail + " · " + projectile, index, faulty.contains(name.toLowerCase(Locale.ROOT))));
        }
        if (!ownProjectiles.isEmpty()) {
            items.add(new ObjectList.Item(texts.getString("hardpoints.in_unit"), texts.getString("hardpoints.in_unit.detail")
                    .formatted(String.join(", ", ownProjectiles)), HardpointPanel.IN_UNIT, false));
        }
        hardpointsToggle.setText(texts.getString("hardpoints").formatted(items.size()));
        List<Target> units = form.targets();
        hardpoints.show(units.isEmpty() ? "" : units.getFirst().name(), items);
        // Those of another unit must not be edited by accident
        List<Integer> shown = items.stream().map(ObjectList.Item::index).toList();
        List<Target> targets = hardpointForm.targets().stream().filter(t -> shown.contains(t.index())).toList();
        if (targets.isEmpty() && isHardpoints()) {
            targets = items.stream().filter(i -> i.index() >= 0).limit(1)
                    .map(i -> new Target(i.name(), i.index())).toList();
        }
        hardpointForm.setPlaceholder(texts.getString(isInUnitSelected() ? "hardpoints.in_unit.open"
                : "hardpoints.none"));
        hardpointForm.show(targets);
        if (!isInUnitSelected() || !targets.isEmpty()) {
            hardpoints.list.select(targets.stream().map(Target::index).toList());
        }
    }

    private void setNames(List<String> changed) {
        String text = xml.codeArea().getText();
        List<Element> all = XmlOutline.of(text).objects();
        List<Element> units = form.targets().stream().map(t -> t.find(all))
                .filter(Objects::nonNull).toList();
        ObjectForm.write(xml.codeArea(), FormModel.setItems(text, units, HARDPOINTS_PLACE, HARDPOINTS, changed, ", "),
                false);
        names = List.copyOf(changed);
        updateHardpoints();
        form.refresh();
    }

    /** All units of the file refer to a hardpoint by its name. */
    private void renameReferences(String from, String to) {
        String text = xml.codeArea().getText();
        List<XmlEdits.Edit> edits = new ArrayList<>();
        for (Element unit : XmlOutline.of(text).objects()) {
            for (Element list : unit.childrenNamed(HARDPOINTS)) {
                List<String> old = XmlEdits.items(XmlEdits.valueOf(text, list));
                List<String> changed = old.stream().map(n -> n.equalsIgnoreCase(from) ? to : n).toList();
                if (!changed.equals(old)) edits.add(XmlEdits.setItems(text, list, changed, ", "));
            }
        }
        names = names.stream().map(n -> n.equalsIgnoreCase(from) ? to : n).toList();
        ObjectForm.write(xml.codeArea(), edits, false);
        updateHardpoints();
    }

    /** Suggestions for the tags that name a bone. */
    private List<String> bones() {
        Set<String> result = new TreeSet<>(models.names(model));
        result.addAll(models.names(hardpointModel));
        return List.copyOf(result);
    }

    private boolean exists(String name) {
        return HardpointStore.indexOf(store.hardpoints(), name) >= 0
                || !Instance.lookupHardpointIdentifier(name).isEmpty();
    }

    @Override
    public void create() {
        HardpointDialogs.askName(window(), texts, this::exists).ifPresent(name -> add(List.of(name), List.of(List.of(
                new XmlEdits.Tag("Type", "HARD_POINT_WEAPON_LASER"),
                new XmlEdits.Tag("Is_Targetable", "Yes"),
                new XmlEdits.Tag("Is_Destroyable", "Yes")))));
    }

    @Override
    public void createSeveral() {
        FormThread.runLong(() -> models.bones(model), bones ->
                new MultiHardpointDialog(bones).showAndWait().ifPresent(list -> {
                    // One that is there already would be written over
                    List<MultiHardpointDialog.HardpointTemplate> added = list.stream()
                            .filter(t -> !exists(t.name())).toList();
                    add(added.stream().map(MultiHardpointDialog.HardpointTemplate::name).toList(),
                            added.stream().map(MultiHardpointDialog.HardpointTemplate::tags).toList());
                }));
    }

    /** Adds new hardpoints behind the selected ones. */
    private void add(List<String> added, List<List<XmlEdits.Tag>> tags) {
        if (added.isEmpty() || form.targets().isEmpty()) return;
        for (int i = 0; i < added.size(); i++) store.create(added.get(i), tags.get(i));
        List<ObjectList.Item> selected = hardpoints.list.selected();
        int place = selected.isEmpty() ? names.size() : names.indexOf(selected.getLast().name()) + 1;
        List<String> all = new ArrayList<>(names);
        all.addAll(place <= 0 ? names.size() : place, added);
        int first = HardpointStore.indexOf(store.hardpoints(), added.getFirst());
        setNames(all);
        hardpointForm.show(List.of(new Target(added.getFirst(), first)));
        hardpoints.list.select(List.of(first));
        updateHardpointsChanged();
    }

    @Override
    public void copyTag() {
        String text = store.area().getText();
        List<Element> all = XmlOutline.of(text).objects();
        List<Element> selected = hardpointForm.targets().stream().map(t -> t.find(all))
                .filter(Objects::nonNull).toList();
        if (selected.isEmpty()) return;
        TreeSet<String> tags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        TagContext context = DocsService.getInstance().contextOf(List.of(HARDPOINTS, "HardPoint"));
        if (context != null) {
            DocsService.getInstance().tagsIn(context.id()).stream().filter(d -> !d.isIgnored()).map(DocEntry::name)
                    .forEach(tags::add);
        }
        selected.forEach(h -> h.children().forEach(tag -> tags.add(tag.tag())));
        HardpointDialogs.askCopy(window(), texts, selected.size(), List.copyOf(tags)).ifPresent(copy -> {
            List<XmlEdits.Edit> edits = new ArrayList<>();
            for (Element hardpoint : selected) {
                List<Element> from = hardpoint.childrenNamed(copy.from());
                // Without a value there is nothing to copy
                if (from.isEmpty()) continue;
                edits.addAll(FormModel.set(text, List.of(hardpoint), Place.OBJECT.child(copy.to(), 0), copy.to(),
                        XmlEdits.valueOf(text, from.getLast())));
            }
            ObjectForm.write(store.area(), edits, false);
            hardpointForm.refresh();
        });
    }

    @Override
    public void remove() {
        Set<String> selected = hardpoints.list.selected().stream().map(i -> i.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        setNames(names.stream().filter(n -> !selected.contains(n.toLowerCase(Locale.ROOT))).toList());
    }

    private Window window() {
        return getScene() == null ? null : getScene().getWindow();
    }

    // ---------
    // Checks --
    // ---------

    private record Checked(UnitSummary summary, List<UnitProblem> problems) {
    }

    /** Calculates the summary and looks for problems of the shown unit. */
    private void check() {
        if (disposed || !isForm()) return;
        if (form.targets().size() != 1) {
            ownProjectiles = List.of();
            return;
        }
        int current = ++request;
        String unitText = xml.codeArea().getText(), hardpointText = store.area().getText();
        Target target = form.targets().getFirst();
        List<String> wanted = names;
        FormModel shown = form.model();
        Map<String, String> tags = new HashMap<>();
        shown.inherited().values().forEach(v -> tags.put(v.tag().toLowerCase(Locale.ROOT), v.value()));
        for (Field field : shown.fields()) {
            if (!field.value().isEmpty()) tags.put(field.tag().toLowerCase(Locale.ROOT), field.value());
        }
        UnitSummary.Values unitValues = new UnitSummary.Values(tags);
        ownProjectiles = UnitSummary.ownProjectiles(unitValues);
        model = MODEL_TAGS.stream().map(unitValues::text).filter(v -> !v.isEmpty()).findFirst().orElse("");
        FormThread.runLong(() -> {
            // Something newer is waiting already
            if (current != request) return null;
            XmlOutline outline = XmlOutline.of(unitText);
            Element unit = target.find(outline.objects());
            if (unit == null) return null;
            List<Element> all = XmlOutline.of(hardpointText).objects();
            List<UnitProblem> found = new ArrayList<>(UnitProblem.ofTags(unitText, unit, outline.root().tag(), false,
                    docsTexts));
            List<UnitSummary.Values> values = new ArrayList<>();
            for (String name : wanted) {
                int index = HardpointStore.indexOf(all, name);
                if (index < 0) {
                    List<Element> list = unit.childrenNamed(HARDPOINTS);
                    found.add(new UnitProblem(name, texts.getString("problem.hardpoint"), false,
                            list.isEmpty() ? unit.start() : list.getFirst().start()));
                    continue;
                }
                Element hardpoint = all.get(index);
                values.add(UnitSummary.Values.of(hardpointText, hardpoint, Map.of()));
                found.addAll(UnitProblem.ofTags(hardpointText, hardpoint, HARDPOINTS, true, docsTexts));
                found.addAll(UnitProblem.ofHardpoint(hardpointText, hardpoint, model, models, texts));
            }
            return new Checked(UnitSummary.of(unitValues, values, UnitSummary.abilityDamage(unitText, unit),
                    projectiles::find, settings),
                    found.stream().distinct().toList());
        }, checked -> {
            if (checked == null || current != request || disposed) return;
            summary.show(checked.summary, settings.getString(UnitEditorSettings.KEY_CALC_ARMOR),
                    settings.getString(UnitEditorSettings.KEY_CALC_SHIELD));
            problems.show(checked.problems);
            problemCount.setText(checked.problems.size() > 9 ? "9+" : String.valueOf(checked.problems.size()));
            problemCount.setVisible(!checked.problems.isEmpty());
            faulty = checked.problems.stream().filter(UnitProblem::hardpoint)
                    .map(p -> p.object().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
            updateHardpoints();
        });
    }

    // ---------
    // Saving --
    // ---------

    private void updateHardpointsChanged() {
        hardpointsChanged = !store.changed(usedNames()).isEmpty();
        updateDirty();
    }

    /** The hardpoints of all units in the file. Only new ones depend on that. */
    private List<String> usedNames() {
        if (!store.hasNew()) return List.of();
        String text = xml.codeArea().getText();
        return XmlOutline.of(text).objects().stream().flatMap(unit -> unit.childrenNamed(HARDPOINTS).stream())
                .flatMap(list -> XmlEdits.items(XmlEdits.valueOf(text, list)).stream()).toList();
    }

    @Override
    protected void updateDirty() {
        if (store != null && store.hasNew()) hardpointsChanged = !store.changed(usedNames()).isEmpty();
        super.updateDirty();
    }

    @Override
    public boolean hasUnsavedChanges() {
        return hardpointsChanged || super.hasUnsavedChanges();
    }

    @Override
    public void save() {
        hardpointForm.commit();
        super.save();
    }

    @Override
    protected void saveParts() {
        super.saveParts();
        List<Integer> changed = store.changed(usedNames());
        if (changed.isEmpty()) return;
        try {
            File home = home();
            if (home == null && changed.stream().anyMatch(i -> store.origin(i).file() == null)) {
                throw new IOException(texts.getString("save.no_file"));
            }
            store.save(changed, home, editorArea(), this);
        } catch (IOException e) {
            log.error(e);
            HardpointDialogs.showError(window(), texts, String.valueOf(e.getMessage()));
        }
        updateHardpointsChanged();
        updateHardpoints();
    }

    /** New hardpoints go into the file of the others, or else into the one with the most hardpoints of the mod. */
    private File home() {
        List<Element> all = store.hardpoints();
        for (String name : names) {
            int index = HardpointStore.indexOf(all, name);
            if (index >= 0 && store.origin(index).file() != null) return store.origin(index).file();
        }
        if (Instance.getIdentifiers() == null) return null;
        return Instance.getIdentifiers().all(IdentifierIndex.Kind.HARDPOINT).values().stream()
                .filter(files -> !files.isEmpty()).map(List::getFirst)
                .collect(Collectors.groupingBy(file -> file, Collectors.counting())).entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    // ---------
    // Editor --
    // ---------

    /** Hardpoints that were changed elsewhere are read again unless they are being edited here. */
    private final Consumer<List<File>> filesChanged = files -> Platform.runLater(() -> {
        if (disposed) return;
        models.clear();
        projectiles.clear();
        load(names);
        checkDelay.playFromStart();
    });

    @Override
    public void shown() {
        load(names);
        checkDelay.playFromStart();
    }

    @Override
    public SidebarItem[] sidebarItems() {
        return sidebarItems;
    }

    @Override
    public void dispose() {
        disposed = true;
        checkDelay.stop();
        Instance.removeFilesChangedListener(filesChanged);
        hardpointForm.dispose();
        store.area().dispose();
        super.dispose();
    }
}
