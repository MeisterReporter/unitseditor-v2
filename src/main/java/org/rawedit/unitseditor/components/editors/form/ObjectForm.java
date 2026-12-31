package org.rawedit.unitseditor.components.editors.form;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.MultiChangeBuilder;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.components.dialog.AssetChooser;
import org.rawedit.unitseditor.components.editors.alamo.CommitField;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.form.ProjectNames.Option;
import org.rawedit.unitseditor.docs.TagTopics;
import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.docs.TagContext;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.docs.ValueKind;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.unit.UnitType;
import org.rawedit.unitseditor.unit.XmlEdits;
import org.rawedit.unitseditor.unit.XmlEdits.Edit;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A form for the objects of an XML file, made from the documentation of their tags.
 * <p>
 * It has no state of its own: the text of the code area is what is shown, and each edit is made there at once. So undo,
 * unsaved changes and saving are those of the text, and changes made there or by the copilot appear here.
 */
public final class ObjectForm extends VBox implements FormActions {

    private static final Duration DELAY = Duration.millis(250);
    private static final double NARROW = 480;

    /** An object of the text. The index tells apart objects with the same name and survives a new name. */
    public record Target(String name, int index) {

        /** Finds the object, also if others were added before it or it was renamed. */
        public Element find(List<Element> objects) {
            Element there = index >= 0 && index < objects.size() ? objects.get(index) : null;
            if (there != null && there.name().equals(name)) return there;
            return objects.stream().filter(o -> o.name().equals(name)).findFirst().orElse(there);
        }
    }

    /** A read text. */
    public record Reading(String text, XmlOutline outline) {
    }

    /** What the background thread has found out. */
    private record Result(Reading reading, List<Element> objects, FormModel model) {
    }

    private final CodeArea area;
    private final Translations translations;
    private final Icons icons;
    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/object_form",
            Language.getLocale(), getClass().getClassLoader());
    private final ResourceBundle problemTexts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), getClass().getClassLoader());

    private final TextField filter = new TextField();
    private final ToggleButton inheritedToggle;
    private final ComboBox<String> language = new ComboBox<>();
    private final Button addButton;
    private final VBox top = new VBox();
    private final VBox sections = new VBox();
    private final ScrollPane scroll = new ScrollPane();
    private final Label placeholder = new Label();
    private final Label helpName = new Label();
    private final Label helpText = new Label();
    private final VBox help = new VBox(helpName, helpText);

    private final CommitField name = new CommitField("", this::rename);
    private final CommitField type = new CommitField("", this::changeType);
    private final VBox identity;

    private final PauseTransition delay = new PauseTransition(DELAY);
    private final Map<Place, FieldRow> rows = new HashMap<>();
    private final Map<String, VBox> sectionBoxes = new HashMap<>();
    /** Tags the user has chosen to fill in. Nothing is written before there is a value. */
    private final Map<Place, String> added = new LinkedHashMap<>();
    /** Objects of other files that were read for inherited values. Used by the background thread. */
    private final Map<String, Inheritance.Source> sources = new ConcurrentHashMap<>();
    private final Consumer<List<File>> filesChanged = files -> Platform.runLater(() -> {
        sources.clear();
        refreshLater();
    });

    private final ChangeListener<Node> focusListener = (obs, old, focused) -> showHelp(focusedField());

    private List<Target> targets = List.of();
    private FormModel model;
    private boolean active;
    private boolean disposed;
    private int request;
    /** Where the last edit was made by typing; the next letter there belongs to the same step of undo. */
    private Place typing;
    /** The row to go to after the next refresh. */
    private Place wanted;

    private Consumer<Reading> onRead = reading -> {
    };
    private BiConsumer<String, String> onRenamed = (from, to) -> {
    };
    private Consumer<Boolean> onUndo = redo -> {
    };
    private Predicate<String> ownTags = tag -> false;
    private Supplier<List<String>> ownOptions = List::of;

    public ObjectForm(CodeArea area, Translations translations, Icons icons) {
        this.area = area;
        this.translations = translations;
        this.icons = icons;
        getStyleClass().add("object-form");
        setMinWidth(0);

        filter.setPromptText(texts.getString("filter"));
        filter.getStyleClass().add("search-field");
        filter.setMinWidth(90);
        HBox.setHgrow(filter, Priority.ALWAYS);
        filter.textProperty().addListener((obs, old, text) -> {
            filter();
            scroll.setVvalue(0);
        });
        inheritedToggle = EditorUi.iconToggle("visibility", texts.getString("show_inherited"));
        inheritedToggle.setOnAction(event -> refresh());
        language.setTooltip(new Tooltip(texts.getString("language")));
        language.setOnAction(event -> {
            if (language.getValue() == null || language.getValue().equalsIgnoreCase(Translations.language())) return;
            Translations.setLanguage(language.getValue().toLowerCase(Locale.ROOT));
            refresh();
        });
        addButton = EditorUi.actionButton("add", texts.getString("action.add_tag"), () -> {
        });
        addButton.setMinWidth(USE_PREF_SIZE);
        addButton.setOnAction(event -> addTag(addButton, Place.OBJECT));
        HBox bar = new HBox(6, filter, inheritedToggle, language, addButton);
        bar.getStyleClass().add("form-bar");
        bar.setAlignment(Pos.CENTER_LEFT);

        identity = new VBox(line("Name", name), line(texts.getString("type"), type));
        new Suggestions(type, this::types, tag -> {
            type.setText(tag);
            type.commit();
        });
        VBox content = new VBox(top, sections);
        content.getStyleClass().add("form-content");
        scroll.setContent(content);
        scroll.getStyleClass().add("form-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        placeholder.getStyleClass().add("form-placeholder");
        placeholder.setWrapText(true);
        placeholder.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        placeholder.setText(texts.getString("no_object"));
        VBox.setVgrow(placeholder, Priority.ALWAYS);
        help.getStyleClass().add("form-help");
        helpName.getStyleClass().add("form-key");
        helpText.setWrapText(true);
        getChildren().addAll(bar, placeholder, scroll, help);
        showContent(false);
        showHelp(null);

        // Next to an open side panel there is less room
        widthProperty().addListener((obs, old, width) -> {
            boolean narrow = width.doubleValue() < NARROW;
            if (narrow == getStyleClass().contains("narrow")) return;
            if (narrow) getStyleClass().add("narrow");
            else getStyleClass().remove("narrow");
            addButton.setText(narrow ? null : texts.getString("action.add_tag"));
        });
        addButton.setTooltip(new Tooltip(texts.getString("action.add_tag")));

        delay.setOnFinished(event -> refresh());
        area.plainTextChanges().subscribe(change -> refreshLater());
        // The undo of a single text field would only know its own changes
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        sceneProperty().addListener((obs, old, scene) -> {
            if (old != null) old.focusOwnerProperty().removeListener(focusListener);
            if (scene != null) scene.focusOwnerProperty().addListener(focusListener);
        });
        Instance.addFilesChangedListener(filesChanged);
    }

    private static HBox line(String label, Node control) {
        Label name = new Label(label);
        name.getStyleClass().add("form-name");
        HBox.setHgrow(control, Priority.ALWAYS);
        // As wide as the button to remove a tag
        VBox space = new VBox();
        space.getStyleClass().add("form-remove-space");
        HBox line = new HBox(8, name, control, space);
        line.getStyleClass().add("form-row");
        return line;
    }

    // -------------
    // Connection --
    // -------------

    /** Called with each text the form has read, on the interface thread. */
    public void setOnRead(Consumer<Reading> onRead) {
        this.onRead = onRead;
    }

    /** Called with the old and the new name after an object was renamed here. */
    public void setOnRenamed(BiConsumer<String, String> onRenamed) {
        this.onRenamed = onRenamed;
    }

    /**
     * Sets suggestions the form cannot know, e.g. the bones of a model.
     *
     * @param tags    whether the suggestions are for a tag
     * @param options finds them, called in the background
     */
    public void setOptions(Predicate<String> tags, Supplier<List<String>> options) {
        ownTags = tags;
        ownOptions = options;
    }

    /** Undoes, or redoes if the argument is true, on the shortcuts. */
    public void setOnUndo(Consumer<Boolean> onUndo) {
        this.onUndo = onUndo;
    }

    /** What is shown without an object. */
    public void setPlaceholder(String text) {
        placeholder.setText(text);
    }

    /** Content above the tags. */
    public void setTop(Node... nodes) {
        top.getChildren().setAll(nodes);
    }

    /** A form that is not shown does not read the text. */
    public void setActive(boolean active) {
        this.active = active;
        if (active) refresh();
    }

    /** Shows objects of the text; with several, an edit changes all of them. */
    public void show(List<Target> targets) {
        if (targets.equals(this.targets)) return;
        commit();
        this.targets = List.copyOf(targets);
        added.clear();
        typing = null;
        // Another object starts at its top
        scroll.setVvalue(0);
        refresh();
    }

    public List<Target> targets() {
        return targets;
    }

    public FormModel model() {
        return model;
    }

    /** Hands over what is typed in a field that waits for Enter. */
    public void commit() {
        name.commit();
        type.commit();
    }

    public void focusFilter() {
        filter.requestFocus();
        filter.selectAll();
    }

    /** Goes to the row at a place in the text. */
    public void goTo(int offset) {
        String text = area.getText();
        Element object = targets.isEmpty() ? null : targets.getFirst().find(XmlOutline.of(text).objects());
        if (object == null) return;
        for (Element tag : object.children()) {
            if (offset < tag.start() || offset >= tag.end()) continue;
            wanted = Place.OBJECT.child(tag.tag(), object.childrenNamed(tag.tag()).indexOf(tag));
            refresh();
        }
    }

    /** Shows the rows of these tags, also if only a parent of the object has them, and goes to the first one. */
    public void goToTags(List<String> tags) {
        filter.clear();
        for (String tag : tags) added.put(Place.OBJECT.child(tag, 0), tag);
        wanted = Place.OBJECT.child(tags.getFirst(), 0);
        refresh();
    }

    public void dispose() {
        disposed = true;
        delay.stop();
        Instance.removeFilesChangedListener(filesChanged);
    }

    // ----------
    // Reading --
    // ----------

    private void refreshLater() {
        if (active && !disposed) delay.playFromStart();
    }

    /** Reads the text now. */
    public void refresh() {
        delay.stop();
        if (!active || disposed) return;
        int current = ++request;
        String text = area.getText();
        List<Target> wantedObjects = targets;
        Map<Place, String> places = new LinkedHashMap<>(added);
        boolean showAll = inheritedToggle.isSelected();
        FormThread.run(() -> read(text, wantedObjects, places, showAll), result -> {
            if (current == request && !disposed) apply(result);
        });
    }

    private Result read(String text, List<Target> targets, Map<Place, String> places, boolean showAll) {
        XmlOutline outline = XmlOutline.of(text);
        List<Element> all = outline.objects();
        List<Element> objects = targets.stream().map(t -> t.find(all)).filter(o -> o != null).distinct().toList();
        Reading reading = new Reading(text, outline);
        if (objects.isEmpty()) return new Result(reading, objects, null);
        String root = outline.root().tag();
        Map<String, Inheritance.Value> inherited = Inheritance.of(text, objects.getFirst(), base -> {
            Element own = outline.object(base);
            return own != null ? new Inheritance.Source(text, own) : sources.computeIfAbsent(
                    base.toLowerCase(Locale.ROOT), key -> ProjectNames.object(base));
        });
        return new Result(reading, objects, FormModel.of(DocsService.getInstance(), new FormModel.Input(text, root,
                objects, inherited, showAll, places, findings(text, root, objects, outline))));
    }

    /** Checks only the shown objects, with their places in the whole text. */
    private static List<TagValidator.Finding> findings(String text, String root, List<Element> objects,
                                                        XmlOutline outline) {
        List<TagValidator.Finding> result = new ArrayList<>();
        String start = "<" + root + ">";
        for (Element object : objects) {
            int shift = object.start() - start.length();
            for (TagValidator.Finding f : ProjectValidator.validate(start + text.substring(object.start(), object.end())
                    + "</" + root + ">")) {
                // An object that was added to the same file is known before it is saved
                if (f.problem() == TagValidator.Problem.MISSING_REFERENCE && outline.object(f.value()) != null) continue;
                result.add(f.movedBy(shift));
            }
        }
        return result;
    }

    private void apply(Result result) {
        // The object may have got a new name or place in the text
        List<Element> all = result.reading.outline.objects();
        targets = result.objects.stream().map(o -> new Target(o.name(), all.indexOf(o))).toList();
        model = result.model;
        onRead.accept(result.reading);
        showContent(model != null);
        if (model == null) return;

        Node focused = getScene() == null ? null : getScene().getFocusOwner();
        int[] selection = focused instanceof TextInputControl input
                ? new int[]{input.getAnchor(), input.getCaretPosition()} : null;

        boolean single = targets.size() == 1;
        if (!name.isFocused() || !name.isEdited()) {
            name.showText(single ? targets.getFirst().name() : texts.getString("several").formatted(targets.size()));
        }
        name.setDisable(!single);
        if (!type.isFocused() || !type.isEdited()) type.showText(model.type());
        List<String> languages = Translations.languages().stream().map(l -> StringUtil.toTitleCase(l, " ")).toList();
        if (!language.getItems().equals(languages)) language.getItems().setAll(languages);
        if (!languages.isEmpty()) language.setValue(StringUtil.toTitleCase(Translations.language(), " "));
        EditorUi.setShown(language, languages.size() > 1);
        EditorUi.setShown(inheritedToggle, model.base() != null);

        Set<Place> places = new HashSet<>();
        List<Node> boxes = new ArrayList<>();
        Map<String, List<Field>> fields = new LinkedHashMap<>();
        // Name and type are always there
        fields.put(TagTopics.GENERAL, List.of());
        fields.putAll(model.sections());
        fields.forEach((section, own) -> {
            VBox box = sectionBoxes.computeIfAbsent(section, this::createSection);
            VBox list = (VBox) box.getChildren().getLast();
            showRows(list, own, places);
            boxes.add(box);
        });
        rows.keySet().retainAll(places);
        setChildren(sections, boxes);
        filter();

        if (focused != null && focused != getScene().getFocusOwner() && focused.getScene() == getScene()) {
            focused.requestFocus();
        }
        if (selection != null && focused.isFocused()) {
            TextInputControl input = (TextInputControl) focused;
            if (input.getAnchor() != selection[0] || input.getCaretPosition() != selection[1]) {
                input.selectRange(Math.min(selection[0], input.getLength()), Math.min(selection[1], input.getLength()));
            }
        }
        if (wanted != null && rows.containsKey(wanted)) {
            FieldRow row = rows.get(wanted);
            wanted = null;
            Platform.runLater(() -> {
                scrollTo(row);
                row.focusControl();
            });
        }
    }

    private VBox createSection(String section) {
        Label title = new Label(texts.getString("section." + section));
        title.getStyleClass().add("form-section-title");
        VBox list = new VBox();
        list.getStyleClass().add("form-rows");
        VBox box = new VBox(title, list);
        if (section.equals(TagTopics.GENERAL)) box.getChildren().add(1, identity);
        box.getStyleClass().add("form-section");
        return box;
    }

    /** Shows fields as rows and keeps the rows that are there, so that the user can go on typing. */
    private void showRows(Pane list, List<Field> fields, Set<Place> places) {
        List<Node> result = new ArrayList<>();
        for (Field field : fields) {
            places.add(field.place());
            FieldRow row = rows.get(field.place());
            if (row == null || row.field().kind() != field.kind()) {
                row = new FieldRow(this, field, problemTexts, button -> addTag(button, field.place()));
                FieldRow created = row;
                row.setOnMouseEntered(event -> showHelp(created.field()));
                row.setOnMouseExited(event -> showHelp(focusedField()));
                rows.put(field.place(), row);
            } else {
                row.show(field, problemTexts);
            }
            if (row.children() != null) showRows(row.children(), field.children(), places);
            result.add(row);
        }
        setChildren(list, result);
    }

    private static void setChildren(Pane parent, List<Node> children) {
        if (!parent.getChildren().equals(children)) parent.getChildren().setAll(children);
    }

    private void showContent(boolean shown) {
        EditorUi.setShown(scroll, shown);
        EditorUi.setShown(placeholder, !shown);
        addButton.setDisable(!shown);
        if (shown) return;
        EditorUi.setShown(inheritedToggle, false);
        EditorUi.setShown(language, false);
    }

    private void scrollTo(Node node) {
        applyCss();
        layout();
        double height = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        double y = scroll.getContent().sceneToLocal(node.localToScene(0, 0)).getY();
        if (height > 0) scroll.setVvalue(Math.clamp((y - 60) / height, 0, 1));
    }

    // ---------
    // Filter --
    // ---------

    private void filter() {
        String wanted = filter.getText().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "");
        for (VBox box : sectionBoxes.values()) {
            VBox list = (VBox) box.getChildren().getLast();
            boolean any = false;
            for (Node row : list.getChildren()) {
                boolean shown = wanted.isEmpty() || matches(((FieldRow) row).field(), wanted);
                EditorUi.setShown(row, shown);
                any |= shown;
            }
            boolean general = box.getChildren().contains(identity);
            if (general) EditorUi.setShown(identity, wanted.isEmpty());
            EditorUi.setShown(box, any || general && wanted.isEmpty());
        }
        EditorUi.setShown(top, wanted.isEmpty() && !top.getChildren().isEmpty());
    }

    private static boolean matches(Field field, String wanted) {
        return field.tag().toLowerCase(Locale.ROOT).replace("_", "").contains(wanted)
                || field.value().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "").contains(wanted)
                || field.children().stream().anyMatch(child -> matches(child, wanted));
    }

    // -------
    // Help --
    // -------

    private Field focusedField() {
        Node node = getScene() == null ? null : getScene().getFocusOwner();
        while (node != null && !(node instanceof FieldRow)) node = node.getParent();
        return node instanceof FieldRow row && rows.containsValue(row) ? row.field() : null;
    }

    private void showHelp(Field field) {
        DocEntry doc = field == null ? null : field.doc();
        helpName.setText(field == null ? "" : field.tag());
        helpText.setText(field == null ? texts.getString("help") : doc == null ? texts.getString("help.unknown")
                : doc.text().replaceAll("[*`]", "").replaceAll("\\s+", " "));
    }

    // --------
    // Edits --
    // --------

    private interface Change {
        List<Edit> of(String text, List<Element> objects);
    }

    /**
     * Makes an edit in the text.
     *
     * @param typed the place where the user is typing, or null for an edit that is a step of undo of its own
     */
    private void edit(Place typed, Change change) {
        if (!area.isEditable()) return;
        String text = area.getText();
        List<Element> all = XmlOutline.of(text).objects();
        List<Element> objects = targets.stream().map(t -> t.find(all)).filter(o -> o != null).toList();
        write(area, change.of(text, objects), typed != null && typed.equals(typing));
        typing = typed;
        if (typed == null) refresh();
    }

    /** Makes edits in a text as one step of undo. */
    public static void write(CodeArea area, List<Edit> edits, boolean sameStep) {
        String text = area.getText();
        List<Edit> real = edits.stream().map(e -> shorten(text, e)).filter(e -> e.end() > e.start()
                || !e.text().isEmpty()).toList();
        if (real.isEmpty()) return;
        if (!sameStep) area.getUndoManager().preventMerge();
        if (real.size() == 1) {
            area.replaceText(real.getFirst().start(), real.getFirst().end(), real.getFirst().text());
            return;
        }
        MultiChangeBuilder<?, ?, ?> changes = area.createMultiChange(real.size());
        // The positions are those in the text as the edits before have left it
        for (Edit edit : XmlEdits.fromBehind(real)) changes.replaceTextAbsolutely(edit.start(), edit.end(), edit.text());
        changes.commit();
        area.getUndoManager().preventMerge();
    }

    /** Leaves out what stays the same, so that typed letters follow each other in the text too. */
    private static Edit shorten(String text, Edit edit) {
        int start = edit.start(), end = edit.end(), from = 0, to = edit.text().length();
        while (start < end && from < to && text.charAt(start) == edit.text().charAt(from)) {
            start++;
            from++;
        }
        while (end > start && to > from && text.charAt(end - 1) == edit.text().charAt(to - 1)) {
            end--;
            to--;
        }
        return new Edit(start, end, edit.text().substring(from, to));
    }

    @Override
    public void set(Field field, String value) {
        edit(field.place(), (text, objects) -> FormModel.set(text, objects, field.place(), field.tag(), value));
    }

    @Override
    public void setItems(Field field, List<String> items) {
        String separator = field.doc() != null && field.doc().valueKind() == ValueKind.MASK ? " | " : ", ";
        edit(null, (text, objects) -> FormModel.setItems(text, objects, field.place(), field.tag(), items, separator));
    }

    @Override
    public void remove(Field field) {
        // An important tag stays as an empty row, any other one disappears
        added.remove(field.place());
        edit(null, (text, objects) -> FormModel.remove(text, objects, field.place()));
    }

    private void rename(String newName) {
        if (targets.size() != 1 || newName.isBlank() || newName.equals(targets.getFirst().name())) return;
        Target old = targets.getFirst();
        String trimmed = newName.trim();
        edit(null, (text, objects) -> objects.isEmpty() ? List.of()
                : List.of(XmlEdits.rename(text, objects.getFirst(), trimmed)));
        targets = List.of(new Target(trimmed, old.index()));
        refresh();
        onRenamed.accept(old.name(), trimmed);
    }

    private void changeType(String newType) {
        String tag = newType.trim();
        if (!tag.matches("[A-Za-z_][\\w.-]*")) return;
        edit(null, (text, objects) -> objects.stream().filter(o -> !o.tag().equals(tag))
                .flatMap(o -> XmlEdits.changeTag(text, o, tag).stream()).toList());
    }

    /** The tags the objects of this file and units have. */
    private List<Option> types() {
        Set<String> tags = new LinkedHashSet<>();
        XmlOutline.of(area.getText()).objects().forEach(o -> tags.add(o.tag()));
        if (model != null && "GameObject".equals(model.context())) tags.addAll(Arrays.asList(UnitType.unitTypes));
        return tags.stream().map(tag -> new Option(tag, "")).toList();
    }

    private void addTag(Button owner, Place parent) {
        if (model == null) return;
        List<String> path = new ArrayList<>(List.of(rootTag(), model.type()));
        FieldRow block = rows.get(parent);
        if (block != null && !block.field().set()) {
            addBlock(parent.parent(), block.field().tag());
            return;
        }
        parent.steps().forEach(step -> path.add(step.tag()));
        if (path.getLast().equalsIgnoreCase("Unit_Abilities_Data")) {
            addBlock(parent, "Unit_Ability");
            return;
        }
        TagContext context = DocsService.getInstance().contextOf(path);
        List<DocEntry> tags = context == null ? List.of() : DocsService.getInstance().tagsIn(context.id()).stream()
                .filter(doc -> !doc.isIgnored()).toList();
        new AddTagPopup(tags, texts, tag -> addTag(parent, tag, tags)).show(owner);
    }

    private String rootTag() {
        Element root = XmlOutline.of(area.getText()).root();
        return root == null ? "" : root.tag();
    }

    private void addTag(Place parent, String tag, List<DocEntry> tags) {
        filter.clear();
        if (tags.stream().anyMatch(d -> d.name().equals(tag) && d.valueKind() == ValueKind.BLOCK)) {
            addBlock(parent, tag);
            return;
        }
        // Another one if the tag is there already
        int index = 0;
        while (rows.containsKey(parent.child(tag, index)) && rows.get(parent.child(tag, index)).field().set()) index++;
        wanted = parent.child(tag, index);
        added.put(wanted, tag);
        refresh();
    }

    private void addBlock(Place parent, String tag) {
        edit(null, (text, objects) -> FormModel.addBlock(text, objects, parent, tag));
    }

    // ----------
    // Actions --
    // ----------

    @Override
    public ResourceBundle texts() {
        return texts;
    }

    @Override
    public Translations translations() {
        return translations;
    }

    @Override
    public List<Option> options(Field field) {
        return hasOwnOptions(field) ? ownOptions.get().stream().map(name -> new Option(name, "")).toList()
                : ProjectNames.options(field);
    }

    @Override
    public boolean hasOwnOptions(Field field) {
        return ownTags.test(field.tag());
    }

    @Override
    public void open(Field field, String name) {
        FormThread.run(() -> Optional.ofNullable(ProjectNames.definition(field, name)), entry -> {
            if (entry.isPresent()) Instance.openEditorByIdentifier(entry.get());
            else helpText.setText(texts.getString("open.missing").formatted(name));
        });
    }

    @Override
    public void chooseModel(Field field) {
        AssetChooser chooser = new AssetChooser(FileUtil.findSubFile(Instance.project.data(), "Art", "Models"), ".alo",
                file -> IconManager.getIcon("alo.svg", 50));
        chooser.setInitialAsset(field.value());
        chooser.showAndWait().ifPresent(file -> choose(field, file.getName()));
    }

    @Override
    public void importIcon(Field field) {
        if (!Icons.canImport()) {
            helpText.setText(texts.getString("icon.no_atlas"));
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(texts.getString("action.import_icon"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(texts.getString("icon.files"),
                "*.tga", "*.TGA", "*.png", "*.PNG"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null) return;
        String name = icons.add(file);
        if (name != null) choose(field, name);
        else helpText.setText(texts.getString("icon.failed").formatted(file.getName()));
    }

    /** Sets a value that was chosen in a dialog. */
    private void choose(Field field, String value) {
        edit(null, (text, objects) -> FormModel.set(text, objects, field.place(), field.tag(), value));
    }

    private void handleKey(KeyEvent event) {
        if (!event.isShortcutDown()) return;
        boolean redo = event.getCode() == KeyCode.Y || event.getCode() == KeyCode.Z && event.isShiftDown();
        if (redo || event.getCode() == KeyCode.Z) onUndo.accept(redo);
        else return;
        typing = null;
        event.consume();
        refresh();
    }
}
