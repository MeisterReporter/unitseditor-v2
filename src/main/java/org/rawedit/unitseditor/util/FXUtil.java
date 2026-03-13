package org.rawedit.unitseditor.util;

import com.vdurmont.emoji.EmojiParser;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.VLineTo;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.web.WebView;
import javafx.stage.Popup;
import javafx.stage.Window;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.markdown.CodeBlockAttributeProvider;

import java.util.List;

public final class FXUtil {

    private static final Logger log = Logger.getClientInstance();

    private static final String DOCUMENTATION_CSS = "/org/rawedit/unitseditor/assets/css/documentation.css";
    private static final String HIGHLIGHT_CSS = "/org/rawedit/unitseditor/assets/css/atom-one-dark.min.css";
    private static final String HIGHLIGHT_JS = "/org/rawedit/unitseditor/assets/js/highlight.min.js";

    private FXUtil() {
    }

    /**
     * Add rounded corners to an image view.
     * <p>
     * It uses clip to get it done. Overlaying four rectangles with the defined radii.
     * <p>
     * <b>Note:</b> If the image view changes size over time, the method must be called after the size change to update
     * the clip
     * node.
     *
     * @param imageView The image view to add the rounded corners to.
     * @param radii     The different corner radii.
     *
     * @return The Clip node.
     */
    public static Node cornerImageView(ImageView imageView, Insets radii) {
        double topLeft = radii.getTop() * 2;
        double topRight = radii.getRight() * 2;
        double bottomRight = radii.getBottom() * 2;
        double bottomLeft = radii.getLeft() * 2;

        double width = imageView.getFitWidth();
        double height = imageView.getFitHeight();

        double topEdgeHalf = (width - topLeft - topRight) / 2;
        double rightEdgeHalf = (height - topRight - bottomRight) / 2;
        double bottomEdgeHalf = (width - bottomLeft - bottomRight) / 2;
        double leftEdgeHalf = (height - topLeft - bottomLeft) / 2;

        double topLeftWidth = topEdgeHalf + 2 * topLeft;
        double topLeftHeight = leftEdgeHalf + 2 * topLeft;
        double topLeftX = 0;
        double topLeftY = 0;

        double topRightWidth = topEdgeHalf + 2 * topRight;
        double topRightHeight = rightEdgeHalf + 2 * topRight;
        double topRightX = width - topRightWidth;
        double topRightY = 0;

        double bottomRightWidth = bottomEdgeHalf + 2 * bottomRight;
        double bottomRightHeight = rightEdgeHalf + 2 * bottomRight;
        double bottomRightX = width - bottomRightWidth;
        double bottomRightY = height - bottomRightHeight;

        double bottomLeftWidth = bottomEdgeHalf + 2 * bottomLeft;
        double bottomLeftHeight = leftEdgeHalf + 2 * bottomLeft;
        double bottomLeftX = 0;
        double bottomLeftY = height - bottomLeftHeight;

        Rectangle topLeftRect = new Rectangle(topLeftX, topLeftY, topLeftWidth, topLeftHeight);
        Rectangle topRightRect = new Rectangle(topRightX, topRightY, topRightWidth, topRightHeight);
        Rectangle bottomRightRect = new Rectangle(bottomRightX, bottomRightY, bottomRightWidth, bottomRightHeight);
        Rectangle bottomLeftRect = new Rectangle(bottomLeftX, bottomLeftY, bottomLeftWidth, bottomLeftHeight);

        topLeftRect.setArcWidth(topLeft);
        topLeftRect.setArcHeight(topLeft);
        topRightRect.setArcWidth(topRight);
        topRightRect.setArcHeight(topRight);
        bottomRightRect.setArcWidth(bottomRight);
        bottomRightRect.setArcHeight(bottomRight);
        bottomLeftRect.setArcWidth(bottomLeft);
        bottomLeftRect.setArcHeight(bottomLeft);

        Group clipGroup = new Group(
                topLeftRect,
                topRightRect,
                bottomRightRect,
                bottomLeftRect
        );

        imageView.setClip(clipGroup);

        return clipGroup;
    }

    /**
     * Creates a WebView component to render Markdown and HTML. The WebView will resize automatically to the required
     * size.
     *
     * @param text           The Markdown text to render.
     * @param useEmojis      Whether to parse emojis in the text. If true, emojis will be rendered as images using
     *                       Twemoji.
     * @param customCssPaths Paths to custom CSS files to style the resulting HTML. Must be resource paths.
     *
     * @return The WebView which contains the parsed Markdown text.
     */
    public static WebView createMarkdownComponent(String text, boolean useEmojis, String... customCssPaths) {
        WebView webView = new WebView();
        webView.setMaxWidth(350);
        webView.getEngine().documentProperty().addListener((obs, oldDoc, newDoc) -> {
            new Thread(() -> {
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                if (newDoc != null) {
                    Platform.runLater(() -> {
                        try {
                            Object result = webView.getEngine().executeScript(
                                    "document.body.offsetHeight"
                            );

                            double height = ((Number) result).doubleValue();

                            webView.setPrefHeight(height);
                        } catch (Exception e) {
                            log.error(e);
                        }
                    });
                }
            }).start();
        });
        webView.getEngine().loadContent(renderHtmlFromMarkdown(text, useEmojis, customCssPaths), "text/html");
        return webView;
    }

    /**
     * Convert Markdown into renderable HTML.
     *
     * @param text           The Markdown to render
     * @param customCssPaths Paths to custom CSS files to style the resulting HTML. Must be resource paths.
     *
     * @return The HTML text
     */
    public static String renderHtmlFromMarkdown(String text, String... customCssPaths) {
        return renderHtmlFromMarkdown(text, false, customCssPaths);
    }

    /**
     * Convert Markdown into renderable HTML.
     *
     * @param text           The Markdown to render
     * @param useEmojis      Whether to parse emojis in the text. If true, emojis will be rendered as images using
     *                       Twemoji.
     * @param customCssPaths Paths to custom CSS files to style the resulting HTML. Must be resource paths.
     *
     * @return The HTML text
     */
    public static String renderHtmlFromMarkdown(String text, boolean useEmojis, String... customCssPaths) {
        String html = convertMarkdownToHTML(text);
        html = EmojiParser.parseToHtmlHexadecimal(html);

        // Construct custom CSS paths
        StringBuilder customCss = new StringBuilder();
        for (String path : customCssPaths) {
            customCss.append("<link rel=\"stylesheet\" href=\"%s\">".formatted(
                    FXMLUtils.loadCSS(path)
            ));
        }

        final String EMOJI_SUPPORT = """
                <script src="https://cdn.jsdelivr.net/npm/twemoji@latest/dist/twemoji.min.js"></script>
                <script>
                    twemoji.parse(document.body, {
                        folder: 'svg',
                        ext: '.svg',
                        className: 'emoji'
                    });
                </script>
                """;

        return """
                <!DOCTYPE html>
                <html>
                    <head>
                        <meta charset="UTF-8">
                        <meta http-equiv="Content-Type" content="text/html; charset=UTF-8">
                        <link rel="stylesheet" href="%s">
                        <link rel="stylesheet" href="%s">
                        %s
                    </head>
                    <body>
                        %s
                        <script src="%s"></script>
                        <script>
                            hljs.highlightAll();
                        </script>
                        %s
                    </body>
                </html>"""
                .formatted(
                        FXMLUtils.loadCSS(HIGHLIGHT_CSS),
                        FXMLUtils.loadCSS(DOCUMENTATION_CSS),
                        customCss.toString(),
                        html,
                        FXMLUtils.loadCSS(HIGHLIGHT_JS),
                        useEmojis ? EMOJI_SUPPORT : ""
                );
    }

    public static String convertMarkdownToHTML(String text) {
        Parser parser = Parser.builder().build();
        org.commonmark.node.Node document = parser.parse(text);
        HtmlRenderer renderer = HtmlRenderer.builder()
                .escapeHtml(false)
                .softbreak("<br/>")
                .attributeProviderFactory(c -> new CodeBlockAttributeProvider())
                .build();
        return renderer.render(document);
    }

    public static Popup showPopup(Node owner, double screenX, double screenY, Node content) {
        content.setStyle("""
                -fx-background-color: -color-base-dark;
                -fx-padding: 8px;
                -fx-border-color: -color-border-dark;
                -fx-background-radius: 8px;
                -fx-border-radius: 8px;
                """ + content.getStyle());

        Popup popup = new Popup();
        popup.getContent().add(content);
        popup.setAutoHide(true);
        if (owner.getScene() != null && owner.getScene().getWindow() != null) {
            popup.show(owner.getScene().getWindow(), screenX, screenY);
        } else {
            popup.show((Window) null, screenX, screenY);
        }
        return popup;
    }

    public static Popup showSelectionPopup(Node owner, double screenX, double screenY,
                                           List<Node> items, double maxHeight, double itemHeight) {
        VBox container = new VBox();
        container.setSpacing(4);
        container.setAlignment(Pos.CENTER_LEFT);
        container.getChildren().addAll(items);
        container.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPrefWidth(Region.USE_COMPUTED_SIZE);
        if (maxHeight > 0) {
            scroll.setMaxHeight(maxHeight);
            scroll.setPrefViewportHeight(
                    Math.min(maxHeight, items.size() * itemHeight + (Math.min(0, items.size() - 2) * 4) + 2));
        }

        return showPopup(owner, screenX, screenY, scroll);
    }

    /**
     * Build TextFlow with selected text. Return "case" dependent.
     * <p>
     * <a href="https://stackoverflow.com/a/40369435">Source</a></br> Posted by Ruslan  Gabbazov, modified by
     * community. See post 'Timeline' for change history</br> Retrieved 2026-01-30, License - CC BY-SA 3.0
     *
     * @param text   - string with text
     * @param filter - string to select in text
     *
     * @return - TextFlow
     *
     */
    public static TextFlow buildTextFlow(String text, String filter) {
        int filterIndex = text.toLowerCase().indexOf(filter.toLowerCase());
        Text textBefore = new Text(text.substring(0, filterIndex));
        textBefore.getStyleClass().addAll("autocomplete-entry", "text-before");
        Text textAfter = new Text(text.substring(filterIndex + filter.length()));
        textAfter.getStyleClass().addAll("autocomplete-entry", "text-after");
        Text textFilter = new Text(text.substring(filterIndex,
                filterIndex + filter.length())); //instead of "filter" to keep all "case-sensitive"
        textFilter.getStyleClass().addAll("autocomplete-entry", "text-filter");
        TextFlow flow = new TextFlow(textBefore, textFilter, textAfter);
        flow.setStyle("-fx-cursor: hand");
        return flow;
    }

    public static Node getChildFromGridPane(GridPane gridPane, int col, int row) {
        Node result = null;
        ObservableList<Node> children = gridPane.getChildren();

        for (Node node : children) {
            if (GridPane.getRowIndex(node) == row && GridPane.getColumnIndex(node) == col) {
                result = node;
                break;
            }
        }

        return result;
    }

    public static Spinner<Integer> createIntSpinner(int min, int max, int initial) {
        Spinner<Integer> s = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, initial));
        s.setEditable(true);
        s.setMaxWidth(Double.MAX_VALUE);
        s.setMinWidth(0);
        return s;
    }

    public static Spinner<Double> createDoubleSpinner(double min, double max, double initial, double step) {
        Spinner<Double> s = new Spinner<>(new SpinnerValueFactory.DoubleSpinnerValueFactory(min, max, initial, step));
        s.setEditable(true);
        s.setMaxWidth(Double.MAX_VALUE);
        s.setMinWidth(0);
        return s;
    }
}
