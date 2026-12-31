package org.rawedit.unitseditor.docs.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.concurrent.Worker;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.Popup;
import javafx.util.Duration;
import org.rawedit.javafx.FXMLUtils;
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

    private final Node owner;
    private final PauseTransition closeDelay = new PauseTransition(CLOSE_DELAY);
    private WebView webView;
    private Popup popup;

    public DocumentationPopup(Node owner) {
        this.owner = owner;
        closeDelay.setOnFinished(e -> hide());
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

        StringBuilder html = new StringBuilder();
        for (DocumentationEntry entry : entries.subList(0, Math.min(MAX_ENTRIES, entries.size()))) {
            html.append("<h1 style=\"margin: 0; font-size: 18px\">").append(escape(entry.name())).append("</h1>");
            if (entry.sourceFile() != null) {
                html.append("<em>").append(escape(entry.sourceFile().getName())).append("</em>");
            }
            html.append(FXUtil.convertMarkdownToHTML(entry.doc()));
        }
        webView.setPrefSize(WIDTH, 120);
        webView.getEngine().loadContent("""
                <!DOCTYPE html>
                <html>
                    <head>
                        <link rel="stylesheet" href="%s">
                        <link rel="stylesheet" href="%s">
                    </head>
                    <body>
                        <div id="content" style="padding-right: 14px">%s</div>
                        <script src="%s"></script>
                        <script>hljs.highlightAll();</script>
                    </body>
                </html>""".formatted(
                FXMLUtils.loadCSS(HIGHLIGHT_CSS),
                FXMLUtils.loadCSS(DOCUMENTATION_CSS),
                html,
                FXMLUtils.loadCSS(HIGHLIGHT_JS)
        ));

        VBox content = new VBox(webView);
        content.setOpacity(0);
        content.setOnMouseExited(e -> closeDelay.playFromStart());
        content.setOnMouseEntered(e -> closeDelay.stop());

        Popup shown = FXUtil.showPopup(owner, screenX - 5, screenY - 5, content);
        popup = shown;
        shown.setOnHidden(e -> {
            closeDelay.stop();
            // A web view can only be in one popup at a time
            content.getChildren().clear();
            if (popup == shown) popup = null;
        });
        FadeTransition fadeIn = new FadeTransition(Duration.millis(200), content);
        fadeIn.setFromValue(0);
        fadeIn.setToValue(1);
        fadeIn.play();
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
            try {
                Object height = view.getEngine().executeScript("document.getElementById('content').offsetHeight");
                view.setPrefHeight(Math.clamp(((Number) height).doubleValue() + 24, 60, MAX_HEIGHT));
            } catch (RuntimeException e) {
                log.error(e);
            }
        });
        return view;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;");
    }
}
