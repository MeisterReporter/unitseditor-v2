package org.rawedit.unitseditor.docs.ui;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.docs.DocLinks;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.ReferenceDocs;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.references.References;
import org.rawedit.unitseditor.settings.Language;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.w3c.dom.events.EventTarget;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.robot.Robot;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Deque;
import java.util.ResourceBundle;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.concurrent.Worker;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.Popup;
import javafx.util.Duration;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.List;

/**
 * Shows documentation next to the mouse. It closes a moment after the mouse has left it.
 * <p>
 * The web view is only created when it is needed for the first time, because that takes longer than opening the editor.
 */
public final class DocumentationPopup {

    private static final Logger log = Logger.getClientInstance();

    private static final String DOCUMENTATION_CSS = "/org/rawedit/unitseditor/assets/css/documentation.css";
    private static final String HIGHLIGHT_CSS = "/org/rawedit/unitseditor/assets/css/atom-one-dark.min.css";
    private static final String HIGHLIGHT_JS = "/org/rawedit/unitseditor/assets/js/highlight.min.js";
    private static final Duration CLOSE_DELAY = Duration.millis(800);
    private static final double WIDTH = 440;
    private static final double MAX_HEIGHT = 420;
    private static final int MAX_ENTRIES = 5;
    private static final String BACK = "ue:back";

    private static final Map<String, String> RESOURCES = new ConcurrentHashMap<>();

    private final Node owner;
    private final PauseTransition closeDelay = new PauseTransition(CLOSE_DELAY);
    private WebView webView;
    private Popup popup;
    private List<DocumentationEntry> shown = List.of();
    /** What was shown before a link was followed. */
    private final Deque<List<DocumentationEntry>> history = new ArrayDeque<>();
    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), getClass().getClassLoader());

    public DocumentationPopup(Node owner) {
        this.owner = owner;
        closeDelay.setOnFinished(e -> {
            // The popup changes its size with its content, which looks like the mouse leaving it
            if (isMouseInside()) closeDelay.playFromStart();
            else hide();
        });
    }

    public boolean isShowing() {
        return popup != null;
    }

    /**
     * Shows entries below each other. Must be called on the JavaFX thread.
     */
    public void show(List<DocumentationEntry> entries, double screenX, double screenY) {
        hide();
        if (entries.isEmpty()) return;
        if (webView == null) webView = createWebView();
        history.clear();
        shown = entries;
        load();

        VBox content = new VBox(webView);
        content.setOpacity(0);
        content.setOnMouseExited(e -> closeDelay.playFromStart());
        content.setOnMouseEntered(e -> closeDelay.stop());

        Popup opened = FXUtil.showPopup(owner, screenX - 5, screenY - 5, content);
        popup = opened;
        opened.setOnHidden(e -> {
            closeDelay.stop();
            // A web view can only be in one popup at a time
            content.getChildren().clear();
            if (popup == opened) popup = null;
        });
        FadeTransition fadeIn = new FadeTransition(Duration.millis(200), content);
        fadeIn.setFromValue(0);
        fadeIn.setToValue(1);
        fadeIn.play();
    }

    private boolean isMouseInside() {
        if (popup == null) return false;
        Point2D mouse = new Robot().getMousePosition();
        return new Rectangle2D(popup.getX(), popup.getY(), popup.getWidth(), popup.getHeight()).contains(mouse);
    }

    private void load() {
        StringBuilder html = new StringBuilder();
        if (!history.isEmpty()) {
            html.append("<a class=\"back\" href=\"").append(BACK).append("\">← ").append(bundle.getString("tooltip.back"))
                    .append("</a>");
        }
        for (DocumentationEntry entry : shown.subList(0, Math.min(MAX_ENTRIES, shown.size()))) {
            html.append("<h1 style=\"margin: 0; font-size: 18px\">").append(escape(entry.name())).append("</h1>");
            if (entry.sourceFile() != null) {
                html.append("<em>").append(escape(entry.sourceFile().getName())).append("</em>");
            }
            html.append(FXUtil.convertMarkdownToHTML(entry.doc()));
        }
        webView.setPrefSize(WIDTH, 120);
        webView.resize(WIDTH, 120);
        webView.getEngine().loadContent("""
                <!DOCTYPE html>
                <html>
                    <head>
                        <style>%s</style>
                        <style>%s</style>
                    </head>
                    <body>
                        <div id="content" style="padding-right: 14px">%s</div>
                        <script>%s</script>
                        <script>hljs.highlightAll();</script>
                    </body>
                </html>""".formatted(
                resource(HIGHLIGHT_CSS),
                resource(DOCUMENTATION_CSS),
                html,
                resource(HIGHLIGHT_JS)
        ));
    }

    /** Follows a link of the shown text. */
    private void open(String url) {
        if (url.equals(BACK)) {
            if (!history.isEmpty()) shown = history.pop();
            load();
            return;
        }
        switch (DocLinks.parse(url)) {
            case DocLinks.Target.Entry(String id) -> {
                int slash = id.indexOf('/');
                DocsService.getInstance().exact(id, null).ifPresent(entry -> {
                    history.push(shown);
                    shown = List.of(new DocumentationEntry(entry.qualifiedName(), "",
                            DocLinks.page(entry, slash < 0 ? null : id.substring(0, slash)), null, -1));
                    load();
                });
            }
            case DocLinks.Target.Handbook(String id) -> {
                hide();
                Instance.openHandbook(id);
            }
            case DocLinks.Target.Definition(RefKind kind, String name) -> {
                ReferenceSource source = References.current();
                IdentifierEntry target = source == null ? null : source.target(kind, name, ReferenceDocs.language());
                hide();
                if (target != null) Instance.openEditorByIdentifier(target);
            }
            case null -> {
            }
        }
    }

    public void hide() {
        if (popup != null) popup.hide();
        popup = null;
    }

    private WebView createWebView() {
        WebView view = new WebView();
        view.setContextMenuEnabled(false);
        view.getEngine().getLoadWorker().stateProperty().addListener((obs, oldState, state) -> {
            if (state != Worker.State.SUCCEEDED) return;
            NodeList links = view.getEngine().getDocument().getElementsByTagName("a");
            for (int i = 0; i < links.getLength(); i++) {
                String url = ((Element) links.item(i)).getAttribute("href");
                ((EventTarget) links.item(i)).addEventListener("click", e -> {
                    e.preventDefault();
                    // The page must not be replaced while it handles the click
                    Platform.runLater(() -> open(url));
                }, false);
            }
            // Only after a layout the text has the width of the popup, and the first page of a view takes longer
            Platform.runLater(() -> fitHeight(view));
            PauseTransition again = new PauseTransition(Duration.millis(120));
            again.setOnFinished(e -> fitHeight(view));
            again.play();
        });
        return view;
    }

    private static void fitHeight(WebView view) {
        try {
            Object height = view.getEngine().executeScript("document.getElementById('content').offsetHeight");
            view.setPrefHeight(Math.clamp(((Number) height).doubleValue() + 24, 60, MAX_HEIGHT));
        } catch (RuntimeException e) {
            log.error(e);
        }
    }

    /** The content of a text resource. The page has no address, so it may not load files itself. */
    private static String resource(String path) {
        return RESOURCES.computeIfAbsent(path, p -> {
            try (InputStream in = DocumentationPopup.class.getResourceAsStream(p)) {
                return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                log.error(e);
                return "";
            }
        });
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;");
    }
}
