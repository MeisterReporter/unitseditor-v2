package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.copilot.MarkdownView;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.docs.DocLinks;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.Handbook;
import org.rawedit.unitseditor.docs.Handbook.Page;
import org.rawedit.unitseditor.references.ReferenceDocs;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.references.References;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.javafx.FXMLUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.ResourceBundle;

/**
 * The documentation to search and to browse. Pages are shown with links, and next to a tree of all chapters if there is
 * enough room.
 */
public final class HandbookView extends VBox {

    private static final int RESULTS = 60;
    private static final double WIDTH_WITH_TREE = 620;
    private static Handbook handbook;

    /** What can be shown again: a page and how far it was scrolled, or the results of a search. */
    private record Place(Page page, String query, double scroll) {
    }

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), HandbookView.class.getClassLoader());
    private final TextField query = new TextField();
    private final FlowPane path = new FlowPane(4, 0);
    private final MarkdownView text = new MarkdownView();
    private final ScrollPane scroll = new ScrollPane(text);
    private final TreeView<Page> tree = new TreeView<>();
    private final SplitPane split = new SplitPane();
    private final Deque<Place> back = new ArrayDeque<>();
    private final Deque<Place> forward = new ArrayDeque<>();
    private final BooleanProperty canGoBack = new SimpleBooleanProperty();
    private final BooleanProperty canGoForward = new SimpleBooleanProperty();
    private Place place;
    private boolean changing;

    /**
     * @param onWindow opens a page in a window of its own, null if this is in one
     */
    public HandbookView(java.util.function.Consumer<String> onWindow) {
        getStyleClass().addAll("docs-panel", "handbook");
        getStylesheets().add(FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/copilot.css"));
        setMinWidth(280);
        Label title = new Label(text("title"));
        title.getStyleClass().add("settings-label");
        title.setMaxWidth(Double.MAX_VALUE);
        // A window has it in its title bar
        if (onWindow == null) title.setText("");
        HBox.setHgrow(title, Priority.ALWAYS);
        Button previous = button("←", "back", () -> move(back, forward));
        previous.disableProperty().bind(canGoBack.not());
        Button next = button("→", "forward", () -> move(forward, back));
        next.disableProperty().bind(canGoForward.not());
        Button contents = button("☰", "contents", () -> open(handbook().start()));
        HBox head = new HBox(4, title, previous, next, contents);
        head.setAlignment(Pos.CENTER_LEFT);
        if (onWindow != null) {
            head.getChildren().add(button("⧉", "window", () -> onWindow.accept(place == null || place.page == null
                    ? handbook().start().id() : place.page.id())));
        }
        query.setPromptText(text("search"));
        query.setId("handbook-search");
        path.getStyleClass().add("handbook-path");
        text.setOnLink(this::follow);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("settings-content");
        VBox page = new VBox(6, path, scroll);
        page.setMinWidth(0);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        tree.setShowRoot(false);
        tree.setMinWidth(180);
        SplitPane.setResizableWithParent(tree, false);
        split.getItems().add(page);
        split.getStyleClass().add("no-padding");
        VBox.setVgrow(split, Priority.ALWAYS);
        getChildren().addAll(head, query, split);

        query.textProperty().addListener((obs, old, value) -> {
            if (changing) return;
            // The steps of typing a word are not places to come back to
            boolean typing = place != null && place.query != null;
            if (value.isBlank()) show(new Place(handbook().start(), null, 0), !typing);
            else show(new Place(null, value, 0), !typing);
        });
        query.setOnAction(e -> {
            List<Page> found = handbook().search(query.getText(), 1);
            if (!found.isEmpty()) open(found.getFirst());
        });
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> {
            if (!changing && item != null) open(item.getValue());
        });
        widthProperty().addListener((obs, old, width) -> showTree(width.doubleValue() >= WIDTH_WITH_TREE));
        addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() == MouseButton.BACK) move(back, forward);
            else if (e.getButton() == MouseButton.FORWARD) move(forward, back);
        });
        setOnKeyPressed(e -> {
            if (e.isAltDown() && e.getCode() == KeyCode.LEFT) move(back, forward);
            else if (e.isAltDown() && e.getCode() == KeyCode.RIGHT) move(forward, back);
        });
        show(new Place(handbook().start(), null, 0), false);
    }

    /** The one for all views, because it does not change. */
    public static synchronized Handbook handbook() {
        if (handbook == null) handbook = new Handbook(DocsService.getInstance(), Language.getLocale());
        return handbook;
    }

    private String text(String key) {
        return texts.getString("handbook." + key);
    }

    private Button button(String label, String key, Runnable action) {
        Button button = new Button(label);
        button.getStyleClass().addAll("icon-button", "handbook-button");
        button.setTooltip(new Tooltip(text(key)));
        button.setAccessibleText(text(key));
        button.setFocusTraversable(false);
        button.setOnAction(e -> action.run());
        return button;
    }

    // -------------
    // Navigation --
    // -------------

    /** Shows the page with an id, or looks for it. */
    public void open(String id) {
        Page page = handbook().find(id);
        if (page != null) open(page);
        else search(id);
    }

    private void open(Page page) {
        show(new Place(page, null, 0), true);
    }

    /** Looks up a word. A blank one only puts the cursor into the search. */
    public void search(String word) {
        if (word != null && !word.isBlank()) query.setText(word.strip());
        Platform.runLater(() -> {
            query.requestFocus();
            query.selectAll();
        });
    }

    private void follow(String url) {
        switch (DocLinks.parse(url)) {
            case DocLinks.Target.Entry(String id) -> open(id);
            case DocLinks.Target.Handbook(String id) -> open(id);
            case DocLinks.Target.Definition(var kind, String name) -> {
                ReferenceSource source = References.current();
                IdentifierEntry target = source == null ? null : source.target(kind, name, ReferenceDocs.language());
                if (target != null) Instance.openEditorByIdentifier(target);
            }
            case null -> {
            }
        }
    }

    private void move(Deque<Place> from, Deque<Place> to) {
        if (from.isEmpty()) return;
        to.push(current());
        show(from.pop(), null);
    }

    private Place current() {
        return new Place(place.page, place.query, scroll.getVvalue());
    }

    /**
     * @param remember whether the place before is one to come back to, null when moving through those
     */
    private void show(Place next, Boolean remember) {
        if (place != null && Boolean.TRUE.equals(remember) && !(next.page != null && next.page == place.page)) {
            back.push(current());
            forward.clear();
        }
        place = next;
        canGoBack.set(!back.isEmpty());
        canGoForward.set(!forward.isEmpty());
        changing = true;
        String typed = next.query == null ? "" : next.query;
        if (!query.getText().equals(typed)) query.setText(typed);
        path.getChildren().clear();
        if (next.page == null) {
            List<Page> found = handbook().search(next.query, RESULTS);
            path.getChildren().add(hint(text("results").formatted(found.size())));
            text.setMarkdown(found.isEmpty() ? text("no_results") : results(found));
        } else {
            List<Page> above = next.page.path();
            for (Page page : above.subList(0, above.size() - 1)) {
                Hyperlink link = new Hyperlink(page.title());
                link.setOnAction(e -> open(page));
                if (!path.getChildren().isEmpty()) path.getChildren().add(hint("›"));
                path.getChildren().add(link);
            }
            text.setMarkdown(next.page.markdown());
            if (split.getItems().contains(tree)) select(next.page);
        }
        changing = false;
        scroll.layout();
        scroll.setVvalue(next.scroll);
    }

    private static Label hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-hint");
        return label;
    }

    private String results(List<Page> found) {
        StringBuilder b = new StringBuilder();
        for (Page page : found) {
            List<Page> above = page.path();
            String where = String.join(" › ", above.subList(1, above.size() - 1).stream().map(Page::title).toList());
            b.append("- [").append(page.entry() == null ? page.title() : "`" + page.title() + "`").append("](")
                    .append(DocLinks.toHandbook(page.id())).append(')');
            if (!where.isEmpty()) b.append(" *").append(where).append('*');
            if (!page.summary().isEmpty()) b.append("  \n").append(page.summary());
            b.append('\n');
        }
        return b.toString();
    }

    // -------
    // Tree --
    // -------

    private void showTree(boolean shown) {
        if (shown == split.getItems().contains(tree)) return;
        if (!shown) {
            split.getItems().remove(tree);
            return;
        }
        if (tree.getRoot() == null) tree.setRoot(new Item(handbook().start()));
        split.getItems().addFirst(tree);
        Platform.runLater(() -> split.setDividerPosition(0, 260 / Math.max(split.getWidth(), 520)));
        changing = true;
        if (place != null && place.page != null) select(place.page);
        changing = false;
    }

    private void select(Page page) {
        TreeItem<Page> item = tree.getRoot();
        for (Page step : page.path().subList(1, page.path().size())) {
            item.setExpanded(true);
            TreeItem<Page> next = item.getChildren().stream().filter(i -> i.getValue() == step).findFirst().orElse(null);
            if (next == null) return;
            item = next;
        }
        if (item == tree.getRoot()) {
            tree.getSelectionModel().clearSelection();
            return;
        }
        if (tree.getSelectionModel().getSelectedItem() == item) return;
        tree.getSelectionModel().select(item);
        int row = tree.getRow(item);
        // A few rows of context above it
        Platform.runLater(() -> tree.scrollTo(Math.max(0, row - 5)));
    }

    /** Creates the items below it when they are needed. */
    private static final class Item extends TreeItem<Page> {
        private boolean filled;

        Item(Page page) {
            super(page);
        }

        @Override
        public boolean isLeaf() {
            return getValue().children().isEmpty();
        }

        @Override
        public javafx.collections.ObservableList<TreeItem<Page>> getChildren() {
            if (!filled) {
                filled = true;
                super.getChildren().setAll(getValue().children().stream().<TreeItem<Page>>map(Item::new).toList());
            }
            return super.getChildren();
        }
    }
}
