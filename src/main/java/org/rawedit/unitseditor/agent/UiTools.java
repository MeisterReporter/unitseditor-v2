package org.rawedit.unitseditor.agent;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Toggle;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.unitseditor.agent.AgentTool.Arguments;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.AgentTool.Output;
import org.rawedit.unitseditor.agent.AgentTool.Type;

import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Lets external agents see and operate the interface like the user, so that they reach everything there is no tool of
 * its own for. The Copilot does not get these tools: small models do better without them.
 */
public final class UiTools {

    private static final String REF = "ue-agent-ref";
    private static final int MAX_LINES = 350;
    /** Larger pictures are only made smaller by the models. */
    private static final double MAX_SIDE = 1568;
    /** Time for dialogs to open and lists to fill after an action. */
    private static final long SETTLE = 350;

    /** An element the agent was told about, and what it was then: lists use the same cells for other rows. */
    private record Known(WeakReference<Node> node, String label) {
    }

    private final Map<Integer, Known> known = new HashMap<>();
    private int next = 1;

    /** Opens a file in its editor. */
    public interface Opener {
        void open(String path) throws Exception;
    }

    private final Opener opener;

    public UiTools(Opener opener) {
        this.opener = opener;
    }

    public List<AgentTool> all() {
        return List.of(
                new AgentTool("screenshot", Effect.READ, "A picture of the editor as the user sees it, e.g. to look at a "
                        + "model, a texture, a particle effect or the result of a change.")
                        .optional("path", Type.STRING, "", "Open this file first and show only its editor")
                        .optional("ref", Type.INTEGER, 0, "Show only this element of list_ui")
                        .optional("window", Type.INTEGER, -1, "Number of the window as in list_ui, -1 for the front one")
                        .shows(this::screenshot),

                new AgentTool("list_ui", Effect.READ, "The windows and the elements of one of them: buttons, fields, "
                        + "lists with their values. The numbers in brackets are the refs for the other tools.")
                        .optional("window", Type.INTEGER, -1, "Number of the window, -1 for the front one")
                        .optional("ref", Type.INTEGER, 0, "Only what is inside of this element")
                        .optional("query", Type.STRING, "", "Only elements that contain this text")
                        .does(this::list),

                new AgentTool("click", Effect.COMMIT, "Click an element, or a place in the window as seen in a "
                        + "screenshot. Prefer the tools made for a purpose, such as set_tag or save_file.")
                        .optional("ref", Type.INTEGER, 0, "Element of list_ui")
                        .optional("x", Type.INTEGER, -1, "Instead of ref: position in the window")
                        .optional("y", Type.INTEGER, -1, "Instead of ref: position in the window")
                        .optional("button", Type.STRING, "left", "Mouse button; right opens the context menu", "left",
                                "right", "middle")
                        .optional("count", Type.INTEGER, 1, "2 for a double click")
                        .optional("window", Type.INTEGER, -1, "Number of the window for x and y")
                        .does(this::click),

                new AgentTool("set_value", Effect.COMMIT, "Set the value of a field, choice, checkbox or slider, or "
                        + "select a row of a list, table or tree.")
                        .required("ref", Type.INTEGER, "Element of list_ui")
                        .required("value", Type.STRING, "The text, number, true or false, or the entry to choose. For "
                                + "trees the path, e.g. Data/XML")
                        .does(this::setValue),

                new AgentTool("press_key", Effect.COMMIT, "Press a key or a shortcut in a window.")
                        .required("keys", Type.STRING, "e.g. ctrl+z, alt+6, enter, escape, delete")
                        .optional("ref", Type.INTEGER, 0, "Element that gets it. Without it the focused one.")
                        .optional("window", Type.INTEGER, -1, "Number of the window")
                        .does(this::pressKey),

                new AgentTool("drag", Effect.COMMIT, "Drag with the mouse, e.g. to turn a model, move a key of a curve "
                        + "or a slider. Positions are those of a screenshot of the window.")
                        .required("from_x", Type.INTEGER, "Start").required("from_y", Type.INTEGER, "Start")
                        .required("to_x", Type.INTEGER, "End").required("to_y", Type.INTEGER, "End")
                        .optional("button", Type.STRING, "left", "Mouse button", "left", "right", "middle")
                        .optional("window", Type.INTEGER, -1, "Number of the window")
                        .does(this::drag),

                new AgentTool("scroll", Effect.READ, "Turn the mouse wheel, to scroll a list or to zoom a view.")
                        .required("steps", Type.INTEGER, "Positive for down, negative for up")
                        .optional("ref", Type.INTEGER, 0, "Element of list_ui")
                        .optional("x", Type.INTEGER, -1, "Instead of ref: position in the window")
                        .optional("y", Type.INTEGER, -1, "Instead of ref: position in the window")
                        .optional("window", Type.INTEGER, -1, "Number of the window for x and y")
                        .does(this::scroll)
        );
    }

    // ----------
    // Picture --
    // ----------

    private Output screenshot(Arguments a) throws Exception {
        String path = a.line("path");
        if (!path.isEmpty()) {
            opener.open(path);
            // Models and textures load in the background
            Thread.sleep(1500);
        }
        return onFx(() -> {
            Node node;
            double scale = 1;
            String what;
            if (a.number("ref") > 0) {
                node = element(a.number("ref"));
                what = known.get(a.number("ref")).label;
            } else if (!path.isEmpty()) {
                node = mainWindow().getScene().getRoot().lookup(".tab-pane");
                what = path;
                if (node == null) throw new ToolException("The editor area is not visible.");
            } else {
                Window window = window(a.number("window"));
                node = window.getScene().getRoot();
                what = title(window);
            }
            if (AgentLock.isLocked(node)) throw locked();
            Bounds bounds = node.getLayoutBounds();
            double side = Math.max(bounds.getWidth(), bounds.getHeight());
            if (side < 1) throw new ToolException("The element is not visible.");
            if (side > MAX_SIDE) scale = MAX_SIDE / side;
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setFill(Color.web("#1e1f22"));
            parameters.setTransform(Transform.scale(scale, scale));
            Map<Node, Double> hidden = new HashMap<>();
            hideLocked(node, hidden);
            WritableImage image;
            try {
                image = node.snapshot(parameters, null);
            } finally {
                hidden.forEach(Node::setOpacity);
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", png);
            String text = "%s, %d x %d pixels.".formatted(what, (int) image.getWidth(), (int) image.getHeight());
            if (scale < 1) text += " Made smaller: multiply positions by %.3f.".formatted(1 / scale);
            if (!hidden.isEmpty()) text += " Areas that agents may not see are left out.";
            return new Output(text + "\n" + windows(), png.toByteArray());
        });
    }

    private static void hideLocked(Node node, Map<Node, Double> hidden) {
        if (AgentLock.isLock(node)) {
            if (node.opacityProperty().isBound()) return;
            hidden.put(node, node.getOpacity());
            node.setOpacity(0);
        } else if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) hideLocked(child, hidden);
        }
    }

    // -------
    // List --
    // -------

    private String list(Arguments a) throws Exception {
        return onFx(() -> {
            known.values().removeIf(k -> k.node.get() == null);
            Node root = a.number("ref") > 0 ? element(a.number("ref")) : window(a.number("window")).getScene().getRoot();
            List<String> lines = new ArrayList<>();
            collect(root, 0, true, lines);
            String query = a.line("query").toLowerCase(Locale.ROOT);
            if (!query.isEmpty()) {
                lines = lines.stream().filter(l -> l.toLowerCase(Locale.ROOT).contains(query)).map(String::strip).toList();
            }
            StringBuilder b = new StringBuilder(windows()).append("\n\n");
            lines.stream().limit(MAX_LINES).forEach(l -> b.append(l).append('\n'));
            if (lines.isEmpty()) b.append(query.isEmpty() ? "No elements." : "No element contains '" + query + "'.");
            if (lines.size() > MAX_LINES) b.append("... ").append(lines.size() - MAX_LINES)
                    .append(" more. Use query, or ref to look inside of one element.");
            return b.toString().strip();
        });
    }

    /** @param texts whether texts between the elements are listed, too */
    private void collect(Node node, int depth, boolean texts, List<String> lines) {
        if (!node.isVisible() || node instanceof ScrollBar) return;
        String indent = "  ".repeat(Math.min(depth, 12));
        if (AgentLock.isLock(node)) {
            lines.add(indent + (node instanceof Control control && !name(control).isEmpty() ? name(control) + ": " : "")
                    + "(not available to agents)");
            return;
        }
        String kind = kindOf(node);
        int inside = depth;
        boolean named = false;
        if (kind != null) {
            String label = kind + describe(node);
            lines.add(indent + "[" + refOf(node, label) + "] " + label + (node.isDisabled() ? " (disabled)" : ""));
            inside++;
            // Its own line has them already
            named = node instanceof IndexedCell<?> || kind.equals("Tab") || kind.equals("Menu item");
            // Their inner parts are no elements of their own
            if (node instanceof ButtonBase || node instanceof TextInputControl || node instanceof ComboBoxBase
                    || node instanceof ChoiceBox || node instanceof Slider || node instanceof Spinner
                    || node instanceof CodeArea) return;
        } else {
            String text = node instanceof Labeled l ? l.getText() : node instanceof Text t ? t.getText() : null;
            if (text != null && !text.isBlank()) {
                if (texts) lines.add(indent + quote(text));
                return;
            }
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) collect(child, inside, texts && !named, lines);
        }
    }

    private static String kindOf(Node node) {
        return switch (node) {
            case MenuBar ignored -> null;
            case CheckBox ignored -> "Checkbox";
            case MenuButton ignored -> "Menu";
            case ButtonBase ignored -> "Button";
            case TextInputControl ignored -> "Field";
            case ColorPicker ignored -> "Color";
            case ComboBoxBase<?> ignored -> "Choice";
            case ChoiceBox<?> ignored -> "Choice";
            case Slider ignored -> "Slider";
            case Spinner<?> ignored -> "Number";
            case CodeArea ignored -> "Text editor";
            case ListView<?> ignored -> "List";
            case TreeView<?> ignored -> "Tree";
            case TableView<?> ignored -> "Table";
            case IndexedCell<?> cell -> cell.isEmpty() ? null : "Row";
            default -> node.getStyleClass().contains("tab") ? "Tab"
                    : node.getStyleClass().contains("menu-item") || node.getStyleClass().contains("menu") ? "Menu item"
                    : node.getOnMouseClicked() != null || node.getOnMousePressed() != null ? "Area" : null;
        };
    }

    private static String describe(Node node) {
        StringBuilder b = new StringBuilder();
        String name = node instanceof Control control ? name(control) : "";
        if (name.isEmpty() && !(node instanceof Control) && !(node instanceof CodeArea)) {
            String text = textIn(node);
            // A large area is not called like all that is in it
            if (text.length() <= 60) name = text;
        }
        if (name.isEmpty() && node.getId() != null) name = "#" + node.getId();
        if (!name.isEmpty()) b.append(' ').append(quote(name));
        switch (node) {
            case CheckBox box -> b.append(box.isSelected() ? " = true" : " = false");
            case TextInputControl field -> b.append(" = ").append(quote(field.getText()));
            case ColorPicker color -> b.append(" = ").append(color.getValue());
            case ComboBox<?> box -> b.append(" = ").append(quote(shown(box))).append(", ").append(box.getItems().size())
                    .append(" entries").append(entries(box));
            case ChoiceBox<?> box -> b.append(" = ").append(quote(String.valueOf(box.getValue())))
                    .append(" of ").append(shorten(box.getItems().toString()));
            case Slider s -> b.append(" = %s of %s to %s".formatted(s.getValue(), s.getMin(), s.getMax()));
            case Spinner<?> s -> b.append(" = ").append(s.getValue());
            case CodeArea code -> b.append(", ").append(code.getParagraphs().size()).append(" lines, cursor in line ")
                    .append(code.getCurrentParagraph() + 1);
            case ListView<?> list -> b.append(", ").append(list.getItems().size()).append(" rows");
            case TableView<?> table -> b.append(", ").append(table.getItems().size()).append(" rows");
            case TreeView<?> tree -> b.append(", ").append(tree.getExpandedItemCount()).append(" rows");
            case Toggle toggle -> b.append(toggle.isSelected() ? " (on)" : " (off)");
            case IndexedCell<?> cell -> b.append(cell.isSelected() ? " (selected)" : "");
            default -> {
            }
        }
        return b.toString();
    }

    /** What the user would call it: its text, its hint or its tooltip. */
    private static String name(Control control) {
        if (control instanceof Labeled labeled) {
            String text = labeled.getText() == null || labeled.getText().isBlank() ? textIn(labeled) : labeled.getText();
            if (!text.isBlank()) return text;
        }
        if (control.getTooltip() != null && control.getTooltip().getText() != null) return control.getTooltip().getText();
        if (control.getAccessibleText() != null) return control.getAccessibleText();
        String prompt = control instanceof TextInputControl field ? field.getPromptText()
                : control instanceof ComboBoxBase<?> box ? box.getPromptText() : null;
        if (prompt != null && !prompt.isBlank()) return prompt;
        return control.getId() == null ? "" : "#" + control.getId();
    }

    private static <T> void texts(Node node, List<String> found) {
        if (!node.isVisible() || AgentLock.isLock(node)) return;
        String text = node instanceof Labeled l ? l.getText() : node instanceof Text t ? t.getText() : null;
        if (text != null && !text.isBlank()) {
            found.add(text.strip());
            return;
        }
        if (node instanceof Labeled l && l.getGraphic() != null) texts(l.getGraphic(), found);
        else if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(child -> texts(child, found));
    }

    private static String textIn(Node node) {
        List<String> found = new ArrayList<>();
        if (node instanceof Labeled l) {
            if (l.getGraphic() != null) texts(l.getGraphic(), found);
        } else texts(node, found);
        return String.join(" ", found);
    }

    private static <T> String shown(ComboBox<T> box) {
        if (box.isEditable()) return box.getEditor().getText();
        return text(box, box.getValue());
    }

    private static <T> String text(ComboBox<T> box, T value) {
        if (value == null) return "";
        return box.getConverter() == null ? value.toString() : box.getConverter().toString(value);
    }

    private static <T> String entries(ComboBox<T> box) {
        if (box.getItems().size() > 12) return "";
        return " " + box.getItems().stream().map(i -> text(box, i)).toList();
    }

    private static String quote(String text) {
        return "\"" + shorten(text == null ? "" : text) + "\"";
    }

    private static String shorten(String text) {
        String line = text.replace('\n', ' ').strip();
        return line.length() > 160 ? line.substring(0, 160) + "..." : line;
    }

    private int refOf(Node node, String label) {
        Object given = node.getProperties().get(REF);
        int ref = given instanceof Integer i ? i : next++;
        node.getProperties().put(REF, ref);
        known.put(ref, new Known(new WeakReference<>(node), label));
        return ref;
    }

    // ----------
    // Actions --
    // ----------

    private String click(Arguments a) throws Exception {
        List<Window> before = onFx(() -> List.copyOf(Window.getWindows()));
        MouseButton button = MouseButton.valueOf(a.line("button").toUpperCase(Locale.ROOT)
                .replace("LEFT", "PRIMARY").replace("RIGHT", "SECONDARY"));
        int count = Math.clamp(a.number("count"), 1, 3);
        String done = onFx(() -> {
            Node node = target(a);
            if (node.isDisabled()) throw new ToolException("The element is disabled.");
            Point2D at = a.number("ref") > 0 ? center(node)
                    : node.sceneToLocal(a.number("x"), a.number("y"));
            // Later, because a dialog does not return before it is closed
            Platform.runLater(() -> {
                if (button == MouseButton.PRIMARY && count == 1 && a.number("ref") > 0) {
                    if (node instanceof MenuButton menu) {
                        menu.show();
                        return;
                    }
                    if (node instanceof ButtonBase b) {
                        b.fire();
                        return;
                    }
                    if (node instanceof ComboBoxBase<?> box) {
                        box.show();
                        return;
                    }
                }
                for (int i = 1; i <= count; i++) {
                    mouse(node, MouseEvent.MOUSE_PRESSED, at, button, i);
                    mouse(node, MouseEvent.MOUSE_RELEASED, at, button, i);
                    mouse(node, MouseEvent.MOUSE_CLICKED, at, button, i);
                }
                if (button == MouseButton.SECONDARY) {
                    Point2D scene = node.localToScene(at), screen = node.localToScreen(at);
                    Event.fireEvent(node, new javafx.scene.input.ContextMenuEvent(
                            javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, at.getX(), at.getY(),
                            screen.getX(), screen.getY(), false, new PickResult(node, scene.getX(), scene.getY())));
                }
            });
            return "Clicked " + labelOf(node) + ".";
        });
        return done + changes(before);
    }

    /** Tells what windows an action has opened or closed. */
    private String changes(List<Window> before) throws Exception {
        Thread.sleep(SETTLE);
        return onFx(() -> {
            List<Window> now = Window.getWindows();
            if (now.equals(before)) return "";
            return "\n" + windows();
        });
    }

    private static void mouse(Node node, javafx.event.EventType<MouseEvent> type, Point2D at, MouseButton button,
                              int count) {
        Point2D scene = node.localToScene(at), screen = node.localToScreen(at);
        if (scene == null || screen == null) return;
        boolean down = type != MouseEvent.MOUSE_RELEASED && type != MouseEvent.MOUSE_CLICKED;
        Event.fireEvent(node, new MouseEvent(type, scene.getX(), scene.getY(), screen.getX(), screen.getY(), button,
                count, false, false, false, false, down && button == MouseButton.PRIMARY,
                down && button == MouseButton.MIDDLE, down && button == MouseButton.SECONDARY, false,
                type == MouseEvent.MOUSE_CLICKED && button == MouseButton.SECONDARY,
                type != MouseEvent.MOUSE_DRAGGED, new PickResult(node, scene.getX(), scene.getY())));
    }

    private String setValue(Arguments a) throws Exception {
        String value = a.text("value");
        List<Window> before = onFx(() -> List.copyOf(Window.getWindows()));
        String done = onFx(() -> {
            Node node = element(a.number("ref"));
            if (AgentLock.isLocked(node)) throw locked();
            if (node.isDisabled()) throw new ToolException("The element is disabled.");
            try {
                set(node, value);
            } catch (IllegalArgumentException e) {
                throw new ToolException("'%s' is not a value for this element.".formatted(value));
            }
            return "Now: " + kindOf(node) + describe(node) + ".";
        });
        return done + changes(before);
    }

    private static void set(Node node, String value) throws ToolException {
        switch (node) {
            case CodeArea ignored -> throw new ToolException("Change texts with edit_file or set_tag.");
            case TextInputControl field -> {
                if (!field.isEditable()) throw new ToolException("The field is read-only.");
                field.requestFocus();
                field.setText(value);
                if (field instanceof javafx.scene.control.TextField) {
                    Event.fireEvent(field, new javafx.event.ActionEvent(field, field));
                }
            }
            case CheckBox box -> {
                if (box.isSelected() != yes(value)) box.fire();
            }
            case Toggle toggle -> {
                if (toggle.isSelected() != yes(value)) ((ButtonBase) node).fire();
            }
            case ColorPicker color -> {
                color.setValue(Color.web(value));
                Event.fireEvent(color, new javafx.event.ActionEvent(color, color));
            }
            case ComboBox<?> box -> choose(box, value);
            case ChoiceBox<?> box -> choose(box, value);
            case Slider slider -> slider.setValue(Double.parseDouble(value.trim()));
            case Spinner<?> spinner -> {
                spinner.getEditor().setText(value.trim());
                spinner.commitValue();
            }
            case ListView<?> list -> {
                int row = rowOf(list.getItems(), value);
                list.scrollTo(row);
                list.getSelectionModel().clearAndSelect(row);
            }
            case TableView<?> table -> {
                int row = rowOf(table.getItems(), value);
                table.scrollTo(row);
                table.getSelectionModel().clearAndSelect(row);
            }
            case TreeView<?> tree -> choose(tree, value);
            default -> throw new ToolException("This element has no value. Use click.");
        }
    }

    private static boolean yes(String value) {
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "true", "yes", "on", "1" -> true;
            case "false", "no", "off", "0" -> false;
            default -> throw new IllegalArgumentException();
        };
    }

    private static <T> void choose(ComboBox<T> box, String value) throws ToolException {
        for (T item : box.getItems()) {
            if (text(box, item).equalsIgnoreCase(value.trim())) {
                box.setValue(item);
                return;
            }
        }
        if (!box.isEditable()) {
            throw new ToolException("There is no entry '%s'. Entries: %s".formatted(value,
                    shorten(box.getItems().stream().map(i -> text(box, i)).toList().toString())));
        }
        box.getEditor().setText(value);
        Event.fireEvent(box.getEditor(), new javafx.event.ActionEvent(box.getEditor(), box.getEditor()));
    }

    private static <T> void choose(ChoiceBox<T> box, String value) throws ToolException {
        for (T item : box.getItems()) {
            String text = box.getConverter() == null ? String.valueOf(item) : box.getConverter().toString(item);
            if (text.equalsIgnoreCase(value.trim())) {
                box.setValue(item);
                return;
            }
        }
        throw new ToolException("There is no entry '%s'. Entries: %s".formatted(value, shorten(box.getItems().toString())));
    }

    private static int rowOf(List<?> items, String value) throws ToolException {
        String wanted = value.trim();
        for (int i = 0; i < items.size(); i++) if (String.valueOf(items.get(i)).equalsIgnoreCase(wanted)) return i;
        if (wanted.matches("\\d{1,9}") && Integer.parseInt(wanted) < items.size()) return Integer.parseInt(wanted);
        for (int i = 0; i < items.size(); i++) {
            if (String.valueOf(items.get(i)).toLowerCase(Locale.ROOT).contains(wanted.toLowerCase(Locale.ROOT))) return i;
        }
        throw new ToolException("There is no row '%s'. Give its text or its number from 0 to %d."
                .formatted(value, items.size() - 1));
    }

    private static <T> void choose(TreeView<T> tree, String path) throws ToolException {
        TreeItem<T> item = tree.getRoot();
        if (item == null) throw new ToolException("The tree is empty.");
        for (String part : path.replace('\\', '/').split("/")) {
            if (part.isBlank()) continue;
            if (item == tree.getRoot() && part.equalsIgnoreCase(String.valueOf(item.getValue()))) continue;
            item.setExpanded(true);
            TreeItem<T> hit = null;
            for (TreeItem<T> child : item.getChildren()) {
                if (part.equalsIgnoreCase(String.valueOf(child.getValue()))) hit = child;
            }
            if (hit == null) {
                throw new ToolException("There is no '%s'. There: %s".formatted(part, shorten(item.getChildren().stream()
                        .map(c -> String.valueOf(c.getValue())).toList().toString())));
            }
            item = hit;
        }
        int row = tree.getRow(item);
        tree.scrollTo(row);
        tree.getSelectionModel().clearAndSelect(row);
    }

    private String pressKey(Arguments a) throws Exception {
        List<Window> before = onFx(() -> List.copyOf(Window.getWindows()));
        String[] parts = a.line("keys").split("(?<=[^+])\\+");
        List<String> modifiers = new ArrayList<>();
        for (int i = 0; i < parts.length - 1; i++) modifiers.add(parts[i].trim().toLowerCase(Locale.ROOT));
        KeyCode code = keyOf(parts[parts.length - 1].trim());
        String done = onFx(() -> {
            Node node = a.number("ref") > 0 ? element(a.number("ref")) : null;
            Scene scene = node == null ? window(a.number("window")).getScene() : node.getScene();
            Node target = node != null ? node : scene.getFocusOwner() != null ? scene.getFocusOwner() : scene.getRoot();
            if (AgentLock.isLocked(target)) throw locked();
            boolean shift = modifiers.contains("shift"), alt = modifiers.contains("alt");
            boolean ctrl = modifiers.contains("ctrl") || modifiers.contains("control") || modifiers.contains("cmd");
            KeyEvent press = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, false);
            Runnable shortcut = scene.getAccelerators().entrySet().stream().filter(e -> e.getKey().match(press))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
            Platform.runLater(() -> {
                if (shortcut != null) {
                    shortcut.run();
                    return;
                }
                Event.fireEvent(target, press);
                Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, shift, ctrl, alt, false));
            });
            return "Pressed " + a.line("keys") + (shortcut == null ? " in " + labelOf(target) : "") + ".";
        });
        return done + changes(before);
    }

    private static KeyCode keyOf(String name) throws ToolException {
        String wanted = name.toUpperCase(Locale.ROOT).replace(' ', '_');
        if (wanted.equals("ESC")) return KeyCode.ESCAPE;
        if (wanted.equals("DEL")) return KeyCode.DELETE;
        if (wanted.length() == 1 && Character.isDigit(wanted.charAt(0))) wanted = "DIGIT" + wanted;
        try {
            return KeyCode.valueOf(wanted);
        } catch (IllegalArgumentException e) {
            throw new ToolException("There is no key '%s'. Examples: A, 1, F5, ENTER, ESCAPE, DELETE, UP.".formatted(name));
        }
    }

    private String drag(Arguments a) throws Exception {
        MouseButton button = MouseButton.valueOf(a.line("button").toUpperCase(Locale.ROOT)
                .replace("LEFT", "PRIMARY").replace("RIGHT", "SECONDARY"));
        Point2D from = new Point2D(a.number("from_x"), a.number("from_y"));
        Point2D to = new Point2D(a.number("to_x"), a.number("to_y"));
        Node node = onFx(() -> pick(window(a.number("window")), from.getX(), from.getY()));
        onFx(() -> {
            mouse(node, MouseEvent.MOUSE_PRESSED, node.sceneToLocal(from), button, 1);
            return null;
        });
        int steps = 10;
        for (int i = 1; i <= steps; i++) {
            Point2D at = from.interpolate(to, (double) i / steps);
            onFx(() -> {
                mouse(node, MouseEvent.MOUSE_DRAGGED, node.sceneToLocal(at), button, 1);
                return null;
            });
            Thread.sleep(20);
        }
        return onFx(() -> {
            mouse(node, MouseEvent.MOUSE_RELEASED, node.sceneToLocal(to), button, 1);
            return "Dragged in " + labelOf(node) + ". Look at the result with screenshot.";
        });
    }

    private String scroll(Arguments a) throws Exception {
        return onFx(() -> {
            Node node = target(a);
            Point2D at = a.number("ref") > 0 ? center(node) : node.sceneToLocal(a.number("x"), a.number("y"));
            // The wheel turns in what is below the mouse, not in the list as a whole
            Point2D scene = node.localToScene(at), screen = node.localToScreen(at);
            Node inner = a.number("ref") > 0 ? pickIn(node, scene.getX(), scene.getY()) : node;
            Node receiver = inner == null ? node : inner;
            double delta = -40.0 * Math.clamp(a.number("steps"), -100, 100);
            Event.fireEvent(receiver, new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), screen.getX(),
                    screen.getY(), false, false, false, false, false, false, 0, delta, 0, delta,
                    ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0,
                    new PickResult(receiver, scene.getX(), scene.getY())));
            return "Scrolled.";
        });
    }

    // -------------------
    // Windows and nodes --
    // -------------------

    private static List<Window> shownWindows() {
        // Tooltips and the like say nothing about what can be done
        return Window.getWindows().stream().filter(w -> w.isShowing() && w.getScene() != null
                && !(w instanceof javafx.scene.control.Tooltip)).toList();
    }

    private static String title(Window window) {
        if (window instanceof Stage stage) return "Window \"" + stage.getTitle() + "\"";
        return window instanceof javafx.scene.control.ContextMenu ? "Menu" : "Popup";
    }

    private static String windows() {
        List<Window> windows = shownWindows();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < windows.size(); i++) {
            Window w = windows.get(i);
            lines.add("%d: %s, %.0f x %.0f".formatted(i, title(w), w.getWidth(), w.getHeight()));
        }
        return "Open windows, the front one last:\n" + String.join("\n", lines);
    }

    private static Window mainWindow() throws ToolException {
        List<Window> windows = shownWindows();
        if (windows.isEmpty()) throw new ToolException("No window is open.");
        return windows.getFirst();
    }

    private static Window window(int number) throws ToolException {
        List<Window> windows = shownWindows();
        if (windows.isEmpty()) throw new ToolException("No window is open.");
        if (number < 0) return windows.getLast();
        if (number >= windows.size()) throw new ToolException("There is no window %d.\n%s".formatted(number, windows()));
        return windows.get(number);
    }

    private Node element(int ref) throws ToolException {
        Known entry = known.get(ref);
        Node node = entry == null ? null : entry.node.get();
        if (node == null || node.getScene() == null || node.getScene().getWindow() == null
                || !node.getScene().getWindow().isShowing()) {
            throw new ToolException("The element %d is gone. Call list_ui again.".formatted(ref));
        }
        if (node instanceof IndexedCell<?> && !withoutState(entry.label).equals(withoutState(kindOf(node) + describe(node)))) {
            throw new ToolException("The list has moved and the element %d is another row now. Call list_ui again."
                    .formatted(ref));
        }
        return node;
    }

    private static String withoutState(String label) {
        return label.replace(" (selected)", "");
    }

    private Node target(Arguments a) throws ToolException {
        Node node;
        if (a.number("ref") > 0) node = element(a.number("ref"));
        else if (a.number("x") >= 0 && a.number("y") >= 0) {
            node = pick(window(a.number("window")), a.number("x"), a.number("y"));
        } else throw new ToolException("Give the ref of an element from list_ui, or x and y.");
        if (AgentLock.isLocked(node)) throw locked();
        return node;
    }

    private static Node pick(Window window, double x, double y) throws ToolException {
        Node node = pickIn(window.getScene().getRoot(), x, y);
        if (node == null) throw new ToolException("There is nothing at %.0f, %.0f.".formatted(x, y));
        if (AgentLock.isLocked(node)) throw locked();
        return node;
    }

    /** The front node at a position of the scene. */
    private static Node pickIn(Node node, double x, double y) {
        if (!node.isVisible() || node.isMouseTransparent()) return null;
        Point2D local = node.sceneToLocal(x, y);
        if (local == null || node.getClip() != null && !node.getClip().contains(node.getClip().parentToLocal(local))) {
            return null;
        }
        if (node instanceof Parent parent) {
            List<Node> children = parent.getChildrenUnmodifiable();
            for (int i = children.size() - 1; i >= 0; i--) {
                Node hit = pickIn(children.get(i), x, y);
                if (hit != null) return hit;
            }
        }
        return node.contains(local) ? node : null;
    }

    private static Point2D center(Node node) {
        Bounds bounds = node.getBoundsInLocal();
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

    private String labelOf(Node node) {
        String kind = kindOf(node);
        return kind == null ? node.getClass().getSimpleName() : kind + describe(node);
    }

    private static ToolException locked() {
        return new ToolException("Agents may not use this part: it holds secrets, runs commands or decides what "
                + "assistants may do. Ask the user to do it.");
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        try {
            return result.get(20, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        } catch (TimeoutException e) {
            throw new IOException("The editor is busy, maybe with a file dialog of the system that waits for the user.");
        }
    }
}
