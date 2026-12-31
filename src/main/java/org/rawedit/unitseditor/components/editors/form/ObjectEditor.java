package org.rawedit.unitseditor.components.editors.form;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.components.editors.XMLEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.form.ObjectForm.Reading;
import org.rawedit.unitseditor.components.editors.form.ObjectForm.Target;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * An XML file as text or, if it has named objects, as a form. Both show the same text, so there is nothing to be saved
 * or lost when switching.
 */
public class ObjectEditor extends BorderPane implements Editor {

    private static final double LIST_WIDTH = 240, NARROW_LIST_WIDTH = 190;
    /** Below this width the list gives room to the form. */
    private static final double NARROW = 640;

    protected final ResourceBundle bundle = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/editors/object_form", Language.getLocale(),
            ObjectEditor.class.getClassLoader());

    protected final XMLEditor xml = new XMLEditor();
    protected final Translations translations = new Translations(this::translationChanged);
    protected final Icons icons = new Icons(this::updateDirty);
    protected final ObjectForm form = new ObjectForm(xml.codeArea(), translations, icons);
    protected final ObjectList objects = new ObjectList(bundle.getString("objects.search"), false);
    protected final HBox toolbar = new HBox();
    /** The list and the form next to each other. */
    protected final StackPane forms = new StackPane(form);
    protected final SplitPane formView = new SplitPane(forms);

    private final Button saveButton;
    private final Button undoButton;
    private final Button redoButton;
    private final ToggleButton formToggle;
    private final ToggleButton xmlToggle;
    private final PauseTransition checkDelay = new PauseTransition(Duration.seconds(1));
    private final List<Consumer<Boolean>> dirtyListeners = new ArrayList<>();
    private boolean dirty;
    /** Remembered, as a closed editor has no parent any more. */
    private EditorArea editorArea;

    public ObjectEditor() {
        getStyleClass().add("asset-editor");
        getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/editors.css"));
        ResourceBundle common = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/asset_editors",
                Language.getLocale(), getClass().getClassLoader());
        saveButton = EditorUi.iconButton("save", common.getString("common.save"), this::save);
        undoButton = EditorUi.iconButton("editor/undo", common.getString("common.undo"), () -> undo(false));
        redoButton = EditorUi.iconButton("editor/redo", common.getString("common.redo"), () -> undo(true));
        formToggle = EditorUi.textToggle(bundle.getString("view.form"), bundle.getString("view.form.tip"));
        xmlToggle = EditorUi.textToggle(bundle.getString("view.xml"), bundle.getString("view.xml.tip"));
        formToggle.setOnAction(event -> choose(true));
        xmlToggle.setOnAction(event -> choose(false));
        HBox views = new HBox(2, formToggle, xmlToggle);
        views.getStyleClass().add("view-switch");
        views.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("editor-toolbar");
        toolbar.getChildren().addAll(saveButton, undoButton, redoButton, EditorUi.separator(), views);
        setTop(toolbar);
        setCenter(new StackPane(xml, formView));
        EditorUi.setShown(toolbar, false);
        EditorUi.setShown(formView, false);
        xmlToggle.setSelected(true);

        // An open side panel takes a lot of the width
        formView.widthProperty().addListener((obs, old, width) -> {
            if (old.doubleValue() < NARROW != width.doubleValue() < NARROW) Platform.runLater(this::placeDivider);
        });
        objects.setMinWidth(140);
        SplitPane.setResizableWithParent(objects, false);
        objects.setOnSelected(selected -> {
            if (!selected.isEmpty()) {
                form.show(selected.stream().map(o -> new Target(o.name(), o.index())).toList());
            }
        });
        form.setOnRead(this::formRead);
        xml.setOnOpenProblem(offset -> {
            if (!isForm()) return false;
            goTo(offset);
            return true;
        });
        xml.addOnUnsavedChangesListener(changed -> updateDirty());
        xml.codeArea().plainTextChanges().subscribe(change -> checkDelay.playFromStart());
        checkDelay.setOnFinished(event -> checkObjects());
        form.setOnUndo(this::undo);
        // The state of undo is changed only after the text
        xml.codeArea().undoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        xml.codeArea().redoAvailableProperty().addListener((obs, old, value) -> updateButtons());
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.S) form.commit();
        });
        updateButtons();
    }

    // --------
    // Views --
    // --------

    protected boolean isForm() {
        return formView.isVisible();
    }

    /** Called when the user chooses a view. */
    protected void choose(boolean form) {
        showForm(form);
    }

    /** Only a file with named objects can be shown as a form. */
    private void checkObjects() {
        String text = xml.codeArea().getText();
        FormThread.run(() -> !XmlOutline.of(text).objects().isEmpty(),
                found -> EditorUi.setShown(toolbar, found || isForm()));
    }

    /** Changes the view and keeps the object at the cursor. */
    public void showForm(boolean shown) {
        formToggle.setSelected(shown);
        xmlToggle.setSelected(!shown);
        if (shown == isForm()) return;
        CodeArea area = xml.codeArea();
        List<Element> all = XmlOutline.of(area.getText()).objects();
        if (shown) {
            EditorUi.setShown(toolbar, true);
            select(all, area.getCaretPosition());
        } else {
            form.commit();
            Element object = form.targets().isEmpty() ? null : form.targets().getFirst().find(all);
            int caret = area.getCaretPosition();
            if (object != null && (caret < object.start() || caret > object.end())) area.moveTo(object.start());
        }
        EditorUi.setShown(xml, !shown);
        EditorUi.setShown(formView, shown);
        form.setActive(shown);
        if (!shown) {
            area.requestFocus();
            // The area has its size only after the layout
            Platform.runLater(() -> area.showParagraphAtCenter(area.getCurrentParagraph()));
        }
        updateButtons();
    }

    /** Shows the object at a place of the text, at first the first one. */
    private void select(List<Element> all, int offset) {
        for (int i = 0; i < all.size(); i++) {
            if (offset < all.get(i).start() || offset > all.get(i).end()) continue;
            form.show(List.of(new Target(all.get(i).name(), i)));
            return;
        }
        if (form.targets().isEmpty() && !all.isEmpty()) form.show(List.of(new Target(all.getFirst().name(), 0)));
    }

    /** Goes to a place of the text in the form. */
    protected void goTo(int offset) {
        select(XmlOutline.of(xml.codeArea().getText()).objects(), offset);
        form.goTo(offset);
    }

    /** Called with each text the form has read. */
    protected void formRead(Reading reading) {
        List<Element> all = reading.outline().objects();
        List<ObjectList.Item> items = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) items.add(item(reading.text(), all.get(i), i));
        objects.show(items);
        objects.select(form.targets().stream().map(Target::index).toList());
        showList(items.size() > 1);
    }

    static ObjectList.Item item(String text, Element object, int index) {
        List<Element> keys = object.childrenNamed("Text_ID");
        String shown = keys.isEmpty() ? null
                : Translations.get(org.rawedit.unitseditor.unit.XmlEdits.valueOf(text, keys.getFirst()));
        return new ObjectList.Item(object.name(), object.tag() + (shown == null || shown.isBlank() ? ""
                : " · " + shown.replaceAll("\\s+", " ")), index, false);
    }

    /** Shows the list on the left if there is something to choose from. */
    protected void showList(boolean shown) {
        if (shown == formView.getItems().contains(listPanel())) return;
        if (!shown) {
            formView.getItems().remove(listPanel());
            return;
        }
        formView.getItems().addFirst(listPanel());
        Platform.runLater(this::placeDivider);
    }

    private void placeDivider() {
        double width = formView.getWidth();
        if (width > 0) formView.setDividerPositions((width < NARROW ? NARROW_LIST_WIDTH : LIST_WIDTH) / width);
    }

    /** What is shown on the left. */
    protected Node listPanel() {
        return objects;
    }

    // --------------
    // Undo & Dirty --
    // --------------

    /** The text whose last change is undone or redone. */
    protected CodeArea editedArea(boolean redo) {
        return xml.codeArea();
    }

    protected void undo(boolean redo) {
        if (isForm()) form.commit();
        if (redo) editedArea(true).redo();
        else editedArea(false).undo();
    }

    @Override
    public boolean canUndo() {
        return editedArea(false).isUndoAvailable();
    }

    @Override
    public boolean canRedo() {
        return editedArea(true).isRedoAvailable();
    }

    @Override
    public void undo() {
        undo(false);
    }

    @Override
    public void redo() {
        undo(true);
    }

    protected void updateButtons() {
        undoButton.setDisable(!canUndo());
        redoButton.setDisable(!canRedo());
        saveButton.setDisable(!hasUnsavedChanges());
    }

    protected void updateDirty() {
        boolean now = hasUnsavedChanges();
        if (now != dirty) {
            dirty = now;
            dirtyListeners.forEach(l -> l.accept(now));
        }
        updateButtons();
    }

    private void translationChanged(String language, String key) {
        EditorArea area = editorArea();
        if (area != null) area.getOpenTabs().values().forEach(tab -> {
            if (tab.getEditor() != null && tab.getEditor() != this) tab.getEditor().textChanged(language, key);
        });
        updateDirty();
    }

    /** The tabs this editor belongs to, or null. */
    protected EditorArea editorArea() {
        for (Node node = this; node != null; node = node.getParent()) {
            if (node instanceof EditorArea area) editorArea = area;
        }
        return editorArea;
    }

    // ---------
    // Editor --
    // ---------

    @Override
    public void loadFile(File file) {
        xml.loadFile(file);
        checkObjects();
    }

    @Override
    public void save() {
        form.commit();
        boolean nothing = !hasUnsavedChanges();
        saveParts();
        // Without changes in the text, saving is only about what else was edited here, not about a copy of a game file
        if ((nothing || xml.hasUnsavedChanges()) && !GameFiles.save(this)) xml.save();
        updateDirty();
    }

    /** Saves what belongs to other files. */
    protected void saveParts() {
        translations.save();
        icons.save();
    }

    @Override
    public void saveAs(File file) {
        form.commit();
        xml.saveAs(file);
        updateDirty();
    }

    @Override
    public boolean hasUnsavedChanges() {
        return xml.hasUnsavedChanges() || translations.isChanged() || icons.isChanged();
    }

    @Override
    public File getCurrentFile() {
        return xml.getCurrentFile();
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        if (listener != null) dirtyListeners.add(listener);
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        xml.gotoDestination(destination);
        if (!isForm() || !destination.is(Integer[].class)) return;
        Integer[] place = (Integer[]) destination.get();
        CodeArea area = xml.codeArea();
        if (place.length > 0) {
            goTo(area.position(Math.clamp(place[0] - 1, 0, area.getParagraphs().size() - 1), 0).toOffset());
        }
    }

    @Override
    public void recheck() {
        xml.recheck();
        form.refresh();
    }

    @Override
    public void textChanged(String language, String key) {
        form.refresh();
    }

    @Override
    public CodeArea codeArea() {
        return xml.codeArea();
    }

    @Override
    public void find(boolean replace) {
        if (isForm() && !replace) {
            form.focusFilter();
            return;
        }
        showForm(false);
        xml.find(replace);
    }

    @Override
    public Node[] bottomBarItems() {
        return xml.bottomBarItems();
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public void dispose() {
        checkDelay.stop();
        form.dispose();
        translations.discard();
        icons.discard();
        xml.dispose();
    }
}
