package org.rawedit.unitseditor.components;

import javafx.animation.PauseTransition;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.docs.TagValidator.Severity;
import org.rawedit.unitseditor.problems.ModProblem;
import org.rawedit.unitseditor.problems.ProblemService;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.IconManager;

import java.io.File;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;

/**
 * The problems of the whole mod, by file.
 */
public final class ProblemsPanel extends VBox {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    /** With few files everything is open at once. */
    private static final int OPEN_FILES = 15;

    /** A file with its problems, or one of them. */
    private record Row(File file, int count, ModProblem problem) {
        @Override
        public String toString() {
            return problem == null ? file.getName() : problem.toString();
        }
    }

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), ProblemsPanel.class.getClassLoader());
    private final ProblemService service;
    private final Map<Severity, ToggleButton> filters = new EnumMap<>(Severity.class);
    private final TextField query = new TextField();
    private final Label state = new Label();
    private final Label unknown = new Label();
    private final TreeView<Row> tree = new TreeView<>(new TreeItem<>());
    /** Files the user has closed or opened, so that a new check does not change them. */
    private final Map<File, Boolean> expanded = new LinkedHashMap<>();
    private final ChangeListener<Object> onChange = (obs, old, value) -> showState();
    private final ChangeListener<ProblemService.Result> onResult = (obs, old, value) -> show();

    public ProblemsPanel(ProblemService service) {
        this.service = service;
        getStyleClass().addAll("docs-panel", "problems-panel");
        setPrefHeight(260);
        setMinHeight(120);
        Label title = new Label(texts.getString("problems.title"));
        title.getStyleClass().add("settings-label");
        title.setMinWidth(Region.USE_PREF_SIZE);
        HBox head = new HBox(8, title);
        head.setAlignment(Pos.CENTER_LEFT);
        for (Severity severity : Severity.values()) {
            ToggleButton filter = new ToggleButton();
            filter.getStyleClass().addAll("problem-filter", styleOf(severity));
            filter.setSelected(true);
            filter.setMinWidth(Region.USE_PREF_SIZE);
            filter.setFocusTraversable(false);
            filter.setOnAction(e -> show());
            filters.put(severity, filter);
            head.getChildren().add(filter);
        }
        query.setPromptText(texts.getString("problems.filter"));
        query.setMaxWidth(260);
        HBox.setHgrow(query, Priority.ALWAYS);
        PauseTransition delay = new PauseTransition(Duration.millis(150));
        delay.setOnFinished(e -> show());
        query.textProperty().addListener((obs, old, value) -> delay.playFromStart());
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        state.getStyleClass().add("settings-hint");
        Button check = new Button(texts.getString("problems.check"));
        check.setMinWidth(Region.USE_PREF_SIZE);
        check.setOnAction(e -> service.check());
        check.disableProperty().bind(service.runningProperty());
        head.getChildren().addAll(query, space, state, check);

        tree.setShowRoot(false);
        tree.setCellFactory(view -> new Cell());
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) open();
        });
        MenuItem open = item("open", this::open), reveal = item("reveal", () -> {
            Row row = selected();
            if (row != null) ProjectExplorer.revealInExplorer(row.file);
        }), copy = item("copy", this::copy);
        ContextMenu menu = new ContextMenu(open, reveal, copy);
        tree.setContextMenu(menu);
        VBox.setVgrow(tree, Priority.ALWAYS);
        unknown.setText(texts.getString("problems.unused_unknown"));
        unknown.setWrapText(true);
        unknown.setMinHeight(Region.USE_PREF_SIZE);
        unknown.getStyleClass().add("settings-hint");
        unknown.managedProperty().bind(unknown.visibleProperty());
        getChildren().addAll(head, unknown, tree);

        service.resultProperty().addListener(onResult);
        service.runningProperty().addListener(onChange);
        service.progressProperty().addListener(onChange);
        show();
    }

    private MenuItem item(String key, Runnable action) {
        MenuItem item = new MenuItem(texts.getString("problems." + key));
        item.setOnAction(e -> action.run());
        return item;
    }

    static String styleOf(Severity severity) {
        return switch (severity) {
            case ERROR -> "status-error";
            case WARNING -> "status-warning";
            case INFO -> "status-hint";
        };
    }

    private void showState() {
        if (service.runningProperty().get()) {
            state.setText(texts.getString("problems.checking").formatted((int) (service.progressProperty().get() * 100)));
        } else if (service.resultProperty().get().time() != null) {
            state.setText(texts.getString("problems.checked")
                    .formatted(service.resultProperty().get().time().format(TIME)));
        } else {
            boolean background = SettingsManager.getInstance().getProject(ProjectSettings.class)
                    .getBool(ProjectSettings.KEY_CHECK_IN_BACKGROUND);
            state.setText(texts.getString(background ? "problems.waiting" : "problems.manual"));
        }
    }

    private void show() {
        showState();
        unknown.setVisible(service.resultProperty().get().unusedUnknown());
        List<ModProblem> all = service.resultProperty().get().problems();
        if (all == null) all = List.of();
        String wanted = query.getText().strip().toLowerCase(Locale.ROOT);
        Map<Severity, Integer> counts = new EnumMap<>(Severity.class);
        Map<File, TreeItem<Row>> files = new LinkedHashMap<>();
        for (ModProblem problem : all) {
            counts.merge(problem.severity(), 1, Integer::sum);
            if (!filters.get(problem.severity()).isSelected()) continue;
            if (!wanted.isEmpty() && !problem.file().getPath().toLowerCase(Locale.ROOT).contains(wanted)
                    && !problem.message(texts).toLowerCase(Locale.ROOT).contains(wanted)) continue;
            files.computeIfAbsent(problem.file(), f -> new TreeItem<>()).getChildren()
                    .add(new TreeItem<>(new Row(problem.file(), 0, problem)));
        }
        filters.forEach((severity, filter) -> filter.setText(texts.getString("problems." + switch (severity) {
            case ERROR -> "errors";
            case WARNING -> "warnings";
            case INFO -> "hints";
        }).formatted(counts.getOrDefault(severity, 0))));

        Row before = selected();
        expanded.keySet().retainAll(new HashSet<>(files.keySet()));
        files.forEach((file, item) -> {
            // A file that is a problem as a whole needs no line below it
            if (item.getChildren().size() == 1 && item.getChildren().getFirst().getValue().problem.line() == 0) {
                item.setValue(new Row(file, 1, item.getChildren().getFirst().getValue().problem));
                item.getChildren().clear();
                return;
            }
            item.setValue(new Row(file, item.getChildren().size(), null));
            item.setExpanded(expanded.getOrDefault(file, files.size() <= OPEN_FILES));
            item.expandedProperty().addListener((obs, old, open) -> expanded.put(file, open));
        });
        tree.getRoot().getChildren().setAll(files.values());
        tree.getRoot().setExpanded(true);
        if (files.isEmpty() && service.resultProperty().get().problems() != null) {
            tree.getRoot().getChildren().add(new TreeItem<>(new Row(null,
                    all.isEmpty() ? 0 : 1, null)));
        }
        if (before != null) select(before);
    }

    private void select(Row row) {
        for (TreeItem<Row> file : tree.getRoot().getChildren()) {
            if (row.equals(file.getValue())) tree.getSelectionModel().select(file);
            else if (file.isExpanded()) {
                for (TreeItem<Row> problem : file.getChildren()) {
                    if (row.equals(problem.getValue())) tree.getSelectionModel().select(problem);
                }
            }
        }
    }

    private Row selected() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        return item == null || item.getValue() == null || item.getValue().file == null ? null : item.getValue();
    }

    private void open() {
        Row row = selected();
        if (row == null) return;
        if (row.problem == null || row.problem.line() == 0) Instance.openEditor(row.file, -1, -1);
        else Instance.openEditor(row.file, row.problem.line(), row.problem.column());
    }

    private void copy() {
        TreeItem<Row> item = tree.getSelectionModel().getSelectedItem();
        if (selected() == null) return;
        Set<ModProblem> problems = new java.util.LinkedHashSet<>();
        if (item.getValue().problem != null) problems.add(item.getValue().problem);
        item.getChildren().forEach(child -> problems.add(child.getValue().problem));
        StringBuilder b = new StringBuilder();
        for (ModProblem problem : problems) {
            b.append(pathOf(problem.file()));
            if (problem.line() > 0) b.append(':').append(problem.line());
            b.append(": ").append(problem.message(texts)).append('\n');
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(b.toString());
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static String pathOf(File file) {
        String root = Instance.project.data().getPath(), path = file.getPath();
        return path.startsWith(root + File.separator) ? path.substring(root.length() + 1) : path;
    }

    public void dispose() {
        service.resultProperty().removeListener(onResult);
        service.runningProperty().removeListener(onChange);
        service.progressProperty().removeListener(onChange);
    }

    private final class Cell extends TreeCell<Row> {

        Cell() {
            setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !isEmpty() && getTreeItem().isLeaf()) open();
            });
        }

        @Override
        protected void updateItem(Row row, boolean empty) {
            super.updateItem(row, empty);
            setText(null);
            if (empty || row == null) {
                setGraphic(null);
                return;
            }
            if (row.file == null) {
                setGraphic(new Label(texts.getString(row.count == 0 ? "problems.good" : "problems.filtered")));
                return;
            }
            HBox line = new HBox(8);
            line.setAlignment(Pos.CENTER_LEFT);
            if (row.problem != null) {
                Label dot = new Label("●");
                dot.getStyleClass().add(styleOf(row.problem.severity()));
                line.getChildren().add(dot);
            }
            if (getTreeItem().getParent() == getTreeView().getRoot()) {
                String path = pathOf(row.file);
                int name = path.lastIndexOf(File.separatorChar) + 1;
                Label folder = hint(name == 0 ? "" : path.substring(0, name - 1));
                line.getChildren().addAll(IconManager.createIconView(IconManager.getIconForFile(row.file.getName())),
                        new Label(path.substring(name)), folder);
                line.getChildren().add(row.problem == null ? hint("(" + row.count + ")")
                        : new Label(row.problem.message(texts)));
            } else {
                line.getChildren().addAll(hint(row.problem.line() == 0 ? texts.getString("problems.whole_file")
                        : String.valueOf(row.problem.line())), new Label(row.problem.message(texts)));
            }
            setGraphic(line);
        }

        private Label hint(String text) {
            Label label = new Label(text);
            label.getStyleClass().add("settings-hint");
            label.setMinWidth(Region.USE_PREF_SIZE);
            return label;
        }
    }
}
