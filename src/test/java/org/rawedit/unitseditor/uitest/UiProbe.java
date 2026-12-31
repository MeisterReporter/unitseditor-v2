package org.rawedit.unitseditor.uitest;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.stage.Window;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.Launcher;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Developer tool: starts the editor in this process and drives it over HTTP on localhost, so that the user interface can
 * be checked by scripts and agents, also on a private display without a screen. The port is the system property
 * {@code probe.port} (default 7799). See {@code tools/ui-probe.sh}.
 * <ul>
 *     <li>{@code /windows} lists the showing windows</li>
 *     <li>{@code /shot?file=&window=} saves a window as PNG (default: the last one)</li>
 *     <li>{@code /tree?window=&css=} prints the scene graph</li>
 *     <li>{@code /click?css=|text=&n=&count=&button=&mouse=} clicks a node, with {@code mouse=1} using the real pointer</li>
 *     <li>{@code /type?css=&text=}, {@code /key?code=&mod=} keyboard input</li>
 *     <li>{@code /menu?path=File>Open} fires a menu item</li>
 *     <li>{@code /open?file=} opens a file in its editor</li>
 * </ul>
 */
public final class UiProbe {

    private UiProbe() {
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.getInteger("probe.port", 7799);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", UiProbe::handle);
        server.start();
        Launcher.main(args);
        server.stop(0);
        System.exit(0);
    }

    private static void handle(HttpExchange exchange) throws IOException {
        String answer;
        int status = 200;
        try {
            Map<String, String> q = query(exchange.getRequestURI().getRawQuery());
            answer = onFx(() -> run(exchange.getRequestURI().getPath(), q));
        } catch (Exception e) {
            status = 500;
            answer = e + (e.getCause() != null ? " / " + e.getCause() : "");
        }
        byte[] bytes = (answer + "\n").getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @SuppressWarnings("unchecked")
    private static String run(String path, Map<String, String> q) throws Exception {
        switch (path) {
            case "/windows" -> {
                StringBuilder b = new StringBuilder();
                List<Window> windows = Window.getWindows();
                for (int i = 0; i < windows.size(); i++) {
                    Window w = windows.get(i);
                    b.append("%d %s '%s' %.0fx%.0f at %.0f,%.0f%n".formatted(i, w.getClass().getSimpleName(),
                            w instanceof javafx.stage.Stage s ? s.getTitle() : "", w.getWidth(), w.getHeight(),
                            w.getX(), w.getY()));
                }
                return b.toString();
            }
            case "/shot" -> {
                Scene scene = window(q).getScene();
                WritableImage image = scene.snapshot(null);
                File file = new File(q.get("file"));
                ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
                return "saved " + file + " " + (int) image.getWidth() + "x" + (int) image.getHeight();
            }
            case "/move" -> {
                Window w = window(q);
                Scene scene = w.getScene();
                javafx.scene.robot.Robot robot = new javafx.scene.robot.Robot();
                double x = w.getX() + scene.getX() + Double.parseDouble(q.get("x"));
                double y = w.getY() + scene.getY() + Double.parseDouble(q.get("y"));
                // A pointer that jumps gives no movement inside of the control
                robot.mouseMove(x - 2, y);
                Platform.runLater(() -> {
                    robot.mouseMove(x, y);
                    if (q.containsKey("click")) robot.mouseClick(MouseButton.PRIMARY);
                });
                return "moved";
            }
            case "/size" -> {
                Window w = window(q);
                w.setWidth(Double.parseDouble(q.get("w")));
                w.setHeight(Double.parseDouble(q.get("h")));
                return "ok";
            }
            case "/tree" -> {
                StringBuilder b = new StringBuilder();
                Parent root = window(q).getScene().getRoot();
                if (q.containsKey("css")) root.lookupAll(q.get("css")).forEach(n -> print(n, 0, b));
                else print(root, 0, b);
                return b.toString();
            }
            case "/click" -> {
                Node node = find(q);
                if (q.containsKey("mouse")) mouse(node, Integer.parseInt(q.getOrDefault("count", "1")));
                else click(node, Integer.parseInt(q.getOrDefault("count", "1")),
                        "right".equals(q.get("button")) ? MouseButton.SECONDARY : MouseButton.PRIMARY);
                return "clicked " + describe(node);
            }
            case "/expand" -> {
                TreeView<?> tree = (TreeView<?>) find(q);
                TreeItem<?> item = tree.getRoot();
                item.setExpanded(true);
                for (String part : q.get("path").split("/")) {
                    for (TreeItem<?> child : item.getChildren()) {
                        if (String.valueOf(child.getValue()).equalsIgnoreCase(part)) {
                            item = child;
                            item.setExpanded(true);
                            break;
                        }
                    }
                }
                int row = ((TreeView<Object>) tree).getRow((TreeItem<Object>) item);
                tree.getSelectionModel().select(row);
                tree.scrollTo(Math.max(0, row - 3));
                return "row " + row;
            }
            case "/type" -> {
                Node node = find(q);
                node.requestFocus();
                if (node instanceof TextInputControl input) {
                    if (!"true".equals(q.get("append"))) input.clear();
                    input.appendText(q.get("text"));
                } else {
                    for (char c : q.get("text").toCharArray()) {
                        Event.fireEvent(node, new KeyEvent(KeyEvent.KEY_TYPED, String.valueOf(c), "",
                                KeyCode.UNDEFINED, false, false, false, false));
                    }
                }
                return "typed";
            }
            case "/key" -> {
                Scene scene = window(q).getScene();
                EventTarget target = q.containsKey("css") ? find(q)
                        : scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
                String mod = q.getOrDefault("mod", "");
                KeyCode code = KeyCode.valueOf(q.get("code"));
                for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
                    Event.fireEvent(target, new KeyEvent(type, "", "", code, mod.contains("shift"),
                            mod.contains("ctrl"), mod.contains("alt"), false));
                }
                return "key " + code + " to " + target.getClass().getSimpleName();
            }
            case "/menu" -> {
                String[] parts = q.get("path").split(">");
                List<MenuItem> items = new ArrayList<>();
                for (Node bar : window(q).getScene().getRoot().lookupAll(".menu-bar")) {
                    items.addAll(((javafx.scene.control.MenuBar) bar).getMenus());
                }
                MenuItem hit = null;
                for (String part : parts) {
                    hit = items.stream().filter(m -> part.trim().equalsIgnoreCase(m.getText())).findFirst()
                            .orElseThrow(() -> new IllegalArgumentException("No menu item " + part));
                    items = hit instanceof javafx.scene.control.Menu menu ? new ArrayList<>(menu.getItems())
                            : new ArrayList<>();
                }
                MenuItem fire = hit;
                Platform.runLater(fire::fire);
                return "fired " + fire.getText();
            }
            case "/open" -> {
                Instance.openEditor(new File(q.get("file")), -1, -1);
                return "opened";
            }
            case "/close" -> {
                window(q).hide();
                return "closed";
            }
            default -> throw new IllegalArgumentException("Unknown command " + path);
        }
    }

    private static Window window(Map<String, String> q) {
        List<Window> windows = Window.getWindows();
        return windows.get(q.containsKey("window") ? Integer.parseInt(q.get("window")) : windows.size() - 1);
    }

    private static Node find(Map<String, String> q) {
        List<Node> hits = new ArrayList<>();
        Parent root = window(q).getScene().getRoot();
        String text = q.get("text");
        if (q.containsKey("css")) {
            hits.addAll(root.lookupAll(q.get("css")));
        } else {
            collect(root, text, hits);
        }
        hits.removeIf(n -> !n.isVisible() || n.getScene() == null);
        if (hits.isEmpty()) throw new IllegalArgumentException("No node for " + q);
        return hits.get(Integer.parseInt(q.getOrDefault("n", "0")));
    }

    private static void collect(Node node, String text, List<Node> hits) {
        if (node instanceof Labeled l && text.equals(l.getText())) hits.add(node);
        else if (node instanceof javafx.scene.text.Text t && text.equals(t.getText())) hits.add(node);
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> collect(c, text, hits));
    }

    /** Clicks with the mouse of the display, for what events made up by hand do not reach. */
    private static void mouse(Node node, int count) {
        var robot = new javafx.scene.robot.Robot();
        Bounds local = node.getBoundsInLocal();
        robot.mouseMove(node.localToScreen(local.getCenterX(), local.getCenterY()));
        for (int i = 0; i < count; i++) robot.mouseClick(MouseButton.PRIMARY);
    }

    private static void click(Node node, int count, MouseButton button) {
        if (node instanceof ButtonBase b && button == MouseButton.PRIMARY) {
            Platform.runLater(b::fire);
            return;
        }
        Bounds local = node.getBoundsInLocal();
        double x = local.getCenterX(), y = local.getCenterY();
        var scene = node.localToScene(x, y);
        var screen = node.localToScreen(x, y);
        for (int i = 1; i <= count; i++) {
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                Event.fireEvent(node, new MouseEvent(type, scene.getX(), scene.getY(), screen.getX(), screen.getY(),
                        button, i, false, false, false, false, button == MouseButton.PRIMARY, false,
                        button == MouseButton.SECONDARY, true, false, true, new PickResult(node, x, y)));
            }
        }
    }

    private static void print(Node node, int depth, StringBuilder b) {
        if (!node.isVisible()) return;
        b.append("  ".repeat(depth)).append(describe(node)).append('\n');
        if (node instanceof Parent p) p.getChildrenUnmodifiable().forEach(c -> print(c, depth + 1, b));
    }

    private static String describe(Node node) {
        Bounds r = node.localToScene(node.getBoundsInLocal());
        String text = node instanceof Labeled l ? l.getText() : node instanceof TextInputControl t ? t.getText()
                : node instanceof javafx.scene.text.Text t ? t.getText() : "";
        if (text != null && text.length() > 60) text = text.substring(0, 60);
        return "%s%s %s '%s' [%.0f,%.0f %.0fx%.0f]".formatted(node.getClass().getSimpleName(),
                node.getId() != null ? "#" + node.getId() : "", node.getStyleClass(), text, r.getMinX(), r.getMinY(),
                r.getWidth(), r.getHeight());
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> result = new HashMap<>();
        if (raw == null) return result;
        for (String pair : raw.split("&")) {
            int i = pair.indexOf('=');
            result.put(pair.substring(0, i), URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
        }
        return result;
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                future.complete(work.call());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future.get(20, TimeUnit.SECONDS);
    }
}
