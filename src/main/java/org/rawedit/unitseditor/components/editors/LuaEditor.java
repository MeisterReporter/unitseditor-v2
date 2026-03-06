package org.rawedit.unitseditor.components.editors;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Orientation;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.Popup;
import org.apache.commons.io.FileUtils;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.animation.SizeTransition;
import org.rawedit.unitseditor.data.DefinitionLocation;
import org.rawedit.unitseditor.docs.LuaDocumentation;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.docs.core.DocumentationLookup;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.editor.LuaResolver;
import org.rawedit.unitseditor.parser.ParsingException;
import org.rawedit.unitseditor.util.EditorUtil;
import org.rawedit.unitseditor.util.FXUtil;
import org.rawedit.unitseditor.util.StringUtil;
import org.reactfx.Subscription;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LuaEditor - a simple text editor for Lua files with syntax highlighting and caret-based highlighting of the
 * identifier under the caret.
 * <p>
 * Most behavior is inherited from the XML editor design (scrollbars, async styling). Styling tokens: comment, string,
 * number, keyword, function, identifier.
 * <p>
 * Caret highlighting: when caret touches an identifier (or an argument inside a function call), and the identifier is
 * not a Lua keyword, all occurrences of that identifier are marked with the "highlighted" style (strings are allowed).
 * Additionally, parentheses and braces are highlighted/bold when the caret touches them; for parentheses the matching
 * pair is highlighted when the caret is between them.
 */
public class LuaEditor extends AnchorPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private static final Pattern REQUIRE_BEFORE_PATTERN = Pattern.compile("require\\s*\\(?\\s*$");
    private static final Pattern STRING_PATTERN = Pattern.compile(
            "\\[\\[.*?]]|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'",
            Pattern.DOTALL | Pattern.MULTILINE
    );

    private static final String LUA_CSS = "/org/rawedit/unitseditor/assets/css/lua-editor.css";
    private static final String DOCUMENTATION_CSS = "/org/rawedit/unitseditor/assets/css/documentation.css";
    private static final String HIGHLIGHT_CSS = "/org/rawedit/unitseditor/assets/css/atom-one-dark.min.css";
    private static final String HIGHLIGHT_JS = "/org/rawedit/unitseditor/assets/js/highlight.min.js";
    private static final Duration DOCUMENTATION_DELAY = Duration.ofMillis(800);
    private static final boolean ASYNC = true;

    private final CodeArea codeArea;
    private final ScrollBar vBar;
    private final ScrollBar hBar;
    private final ExecutorService executor;
    private final Subscription highlightingSubscription;
    private final List<Consumer<Boolean>> unsavedChangesListeners;

    private final ScheduledExecutorService docScheduler = Executors.newScheduledThreadPool(1, r -> {
        Thread t = new Thread(r, "doc-lookup-scheduler");
        t.setDaemon(true);
        return t;
    });

    private File file;
    private String content;

    private ScheduledFuture<?> docLookupTask = null;
    private ScheduledFuture<?> docCloseTask = null;
    private Thread parseTask = null;
    private WebView webView;
    private Popup docPopup = null;
    private Popup errorPopup = null;
    private int lastDocPos = -1;

    private volatile StyleSpans<Collection<String>> currentHighlighting;

    private boolean skipVBarListener = false;
    private boolean skipHBarListener = false;
    private int hoverStart = -1;
    private int hoverEnd = -1;
    private int[][] lastCaretRanges = null;
    private double mouseX;
    private double mouseY;

    private List<ParsingException> currentErrors = new ArrayList<>();
    private int[][] errorRanges = new int[0][];


    private int initialLine = 0;
    private int initialColumn = 0;

    private boolean dirty = false;
    private boolean loadError = false;

    public LuaEditor() {
        executor = Executors.newSingleThreadExecutor();
        unsavedChangesListeners = new ArrayList<>();
        createWebView();
        codeArea = new CodeArea();
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));
        codeArea.getStylesheets().add(FXMLUtils.loadCSS(LUA_CSS));
        AnchorPane.setTopAnchor(codeArea, 0.0);
        AnchorPane.setLeftAnchor(codeArea, 0.0);
        AnchorPane.setRightAnchor(codeArea, 0.0);
        AnchorPane.setBottomAnchor(codeArea, 0.0);
        this.getChildren().add(codeArea);
        codeArea.plainTextChanges().subscribe(change -> {
            setDirty(true);
            scheduleParsingTask();
        });
        codeArea.caretPositionProperty().addListener((obs, oldValue, newValue) -> applyCaretHighlight(newValue));
        if (ASYNC) {
            codeArea.setOnMouseClicked(this::handleMouseClick);
            codeArea.setOnMouseMoved(this::handleMouseMove);
            codeArea.setOnKeyPressed(this::handleKeyPress);
            codeArea.setOnKeyReleased(this::handleKeyRelease);
            highlightingSubscription = codeArea.multiPlainChanges()
                    .successionEnds(Duration.ofMillis(300))
                    .retainLatestUntilLater(executor)
                    .supplyTask(this::computeHighlightingAsync)
                    .awaitLatest(codeArea.multiPlainChanges())
                    .filterMap(t -> {
                        if (t.isSuccess()) {
                            return Optional.of(t.get());
                        } else {
                            log.error(new Exception(t.getFailure()));
                            return Optional.empty();
                        }
                    })
                    .subscribe(this::applyHighlighting);
        } else {
            highlightingSubscription = null;
            codeArea.textProperty().addListener((obs, oldText, newText) -> {
                StyleSpans<Collection<String>> highlighting = new Styler(newText, errorRanges).style();
                applyHighlighting(highlighting);
            });
        }

        // Scrollbars (same approach as XML editor)
        vBar = new ScrollBar();
        vBar.setOrientation(Orientation.VERTICAL);
        vBar.setMin(0);
        codeArea.totalHeightEstimateProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            vBar.setMax(newVal);
            vBar.setVisibleAmount(getHeight());
            vBar.setVisible(newVal > getHeight());
        });
        codeArea.estimatedScrollYProperty().addListener((obs, oldVal, newVal) -> {
            if (skipVBarListener) {
                skipVBarListener = false;
                return;
            }
            closeDocumentation();
            cancelDocumentationTask();
            double fac = newVal / codeArea.getTotalHeightEstimate();
            skipVBarListener = true;
            vBar.setValue(newVal + (getHeight() * fac));
        });
        vBar.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (skipVBarListener) {
                skipVBarListener = false;
                return;
            }
            closeDocumentation();
            cancelDocumentationTask();
            double fac = newVal.doubleValue() / vBar.getMax();
            skipVBarListener = true;
            codeArea.scrollYToPixel(newVal.doubleValue() - (getHeight() * fac));
        });
        AnchorPane.setRightAnchor(vBar, 0.0);
        AnchorPane.setTopAnchor(vBar, 0.0);
        AnchorPane.setBottomAnchor(vBar, 0.0);

        hBar = new ScrollBar();
        hBar.setOrientation(Orientation.HORIZONTAL);
        hBar.setMin(0);
        codeArea.totalWidthEstimateProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            hBar.setMax(newVal);
            hBar.setVisibleAmount(getWidth());
            hBar.setVisible(newVal > getWidth());
        });
        codeArea.estimatedScrollXProperty().addListener((obs, oldVal, newVal) -> {
            if (skipHBarListener) {
                skipHBarListener = false;
                return;
            }
            closeDocumentation();
            cancelDocumentationTask();
            skipHBarListener = true;
            hBar.setValue(newVal);
        });
        hBar.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (skipHBarListener) {
                skipHBarListener = false;
                return;
            }
            closeDocumentation();
            cancelDocumentationTask();
            skipHBarListener = true;
            codeArea.scrollXToPixel(newVal.doubleValue());
        });
        AnchorPane.setBottomAnchor(hBar, 0.0);
        AnchorPane.setLeftAnchor(hBar, 0.0);
        AnchorPane.setRightAnchor(hBar, 0.0);

        this.getChildren().addAll(vBar, hBar);
    }

    private void handleMouseClick(MouseEvent event) {
        int caretPosition = codeArea.getCaretPosition();
        if (event.isControlDown() && event.getButton() == MouseButton.PRIMARY) {
            File projectRoot = null;
            if (Instance.project != null) {
                projectRoot = new File(Instance.project.data(), "Scripts");
            }
            String word = EditorUtil.getLuaWordAtPosition(codeArea, caretPosition);
            int[] requireBounds = findRequireStringBoundsAtPosition(caretPosition, codeArea.getText());

            if (requireBounds != null) {
                Optional<File> module = LuaResolver.findModule(word, projectRoot);
                module.ifPresentOrElse(file -> Instance.openEditor(file, -1, -1), () -> {
                    // Otherwise show popup "No definition found"
                    Label item = new Label("No definition found for '%s'".formatted(word));
                    FXUtil.showPopup(this, event.getScreenX(), event.getScreenY(), item);
                });
            } else {
                Collection<String> stylesAtPos = styleAtPosition(caretPosition);
                if (word.isEmpty() || Styler.isKeyword(word) || StringUtil.isNumber(word)
                        || Styler.isInsideDoubleQuotedString(codeArea.getText(), caretPosition)
                        || (stylesAtPos != null && stylesAtPos.contains("comment"))) {
                    return;
                }

                List<DefinitionLocation> definitions = LuaResolver.resolveSymbol(word, getCurrentFile(), projectRoot);
                if (definitions.size() == 1) {
                    // Directly goto definition
                    DefinitionLocation def = definitions.getFirst();
                    Instance.openEditor(def.file(), def.line(), def.column());
                } else if (!definitions.isEmpty()) {
                    // Show popup to select definition if multiple found
                    final AtomicReference<Popup> popup = new AtomicReference<>();
                    List<Node> items = new ArrayList<>();
                    for (int i = 0; i < definitions.size(); i++) {
                        DefinitionLocation entry = definitions.get(i);
                        String format = "%d. %s (Line %d)";
                        Button item = new Button(format
                                .formatted(i + 1, entry.file().getName(), entry.line())
                        );
                        item.setMnemonicParsing(false);
                        item.setDefaultButton(false);
                        item.getStyleClass().add("icon-button");
                        item.setOnAction(e -> {
                            int index = items.indexOf((Node) e.getSource());
                            DefinitionLocation selected = definitions.get(index);
                            Instance.openEditor(selected.file(), selected.line(), selected.column());
                            if (popup.get() != null) {
                                popup.get().hide();
                            }
                        });
                        items.add(item);
                    }
                    // show popup at mouse location
                    popup.set(FXUtil.showSelectionPopup(this, event.getScreenX(), event.getScreenY(), items, 300, 26));
                } else {
                    // Otherwise show popup "No definition found"
                    Label item = new Label("No definition found for '%s'".formatted(word));
                    FXUtil.showPopup(this, event.getScreenX(), event.getScreenY(), item);
                }
            }
        }
    }

    private void handleMouseMove(MouseEvent event) {
        mouseX = event.getX();
        mouseY = event.getY();

        // Cancel existing doc lookup task
        cancelDocumentationTask();

        if (event.isControlDown()) {
            highlightWordUnderMouse(mouseX, mouseY);
        } else {
            clearHover();
            if (!currentErrors.isEmpty()) {
                handleParsingError(currentErrors.getFirst());
                int index = codeArea.hit(event.getX(), event.getY()).getInsertionIndex();
                ParsingException error = getErrorAtPosition(index);
                if (error != null && errorPopup == null) {
                    Label label = new Label(error.getMessage());
                    label.setMaxWidth(450);
                    label.setWrapText(true);
                    errorPopup = FXUtil.showPopup(this, event.getScreenX(), event.getScreenY(), label);
                    errorPopup.setOnHidden(evt -> errorPopup = null);
                    return;
                }
            }
            if (errorPopup == null) {
                // Schedule documentation lookup after delay
                scheduleDocumentationTask(event);
            }
        }
    }

    private void handleKeyPress(KeyEvent keyEvent) {
        if (keyEvent.getCode() == KeyCode.CONTROL) {
            cancelDocumentationTask();
            highlightWordUnderMouse(mouseX, mouseY);
        }
    }

    private void handleKeyRelease(KeyEvent keyEvent) {
        if (keyEvent.getCode() == KeyCode.CONTROL) {
            clearHover();
            applyCaretHighlight(codeArea.getCaretPosition());
            if (!currentErrors.isEmpty()) {
                handleParsingError(currentErrors.getFirst());
            }
        }
    }

    // --------------------
    // Parsing & Errors  --
    // --------------------

    private boolean isParsing() {
        return parseTask != null && parseTask.isAlive();
    }

    private void scheduleParsingTask() {
        if (isParsing()) {
            parseTask.interrupt();
        }
        parseTask = new Thread(() -> {
            try {
                errorRanges = null;
                Instance.getLuaParser().parse(codeArea.getText());
                currentErrors.clear();
            } catch (ParsingException e) {
                handleParsingError(e);
            }
            parseTask = null;
        });
        parseTask.setDaemon(true);
        parseTask.start();
    }

    private void handleParsingError(ParsingException e) {
        // Handle errors better in the future (e.g., show markers in the editor)
        currentErrors.clear();
        currentErrors.add(e);

        int errorLine = e.getLine() - 1;
        int errorCol = e.getCharPositionInLine();
        String text = codeArea.getText();

        // Find line start
        int lineStart = 0;
        for (int i = 0; i < errorLine; i++) {
            lineStart = text.indexOf('\n', lineStart) + 1;
            if (lineStart == 0) {
                lineStart = text.length();
                break;
            }
        }

        // Find error position in text
        int errorPos = lineStart + errorCol;
        if (errorPos > text.length()) errorPos = text.length();
        // Account for tabs symbols
        errorPos -= 5;

        errorRanges = new int[][]{{errorPos, e.getEnd()}};
    }

    private ParsingException getErrorAtPosition(int pos) {
        for (ParsingException e : currentErrors) {
            for (int[] range : errorRanges) {
                if (pos >= range[0] && pos < range[1]) {
                    return e;
                }
            }
        }
        return null;
    }

    // ----------------
    // Documentation --
    // ----------------

    private void showDocumentation(MouseEvent e) {
        try {
            int index = codeArea.hit(e.getX(), e.getY()).getInsertionIndex();
            if (index < 0 || index == lastDocPos || docPopup != null) return;

            String text = codeArea.getText();
            LuaDocumentation provider = (LuaDocumentation) Instance.getDocsForLanguage("lua");
            DocumentationLookup lookup = provider.getLookup(text, index, true);

            if (lookup == null) {
                closeDocumentation();
                return;
            }

            String lookupText = Instance.getLuaParser().generalizeExpression(lookup.name());
            // Remove empty parentheses for finding documentation entries
            lookupText = lookupText.replaceAll("\\(\\)", "");
            List<DocumentationEntry> entries = provider.find(lookupText, lookup.type());

            if (entries == null || entries.isEmpty()) {
                closeDocumentation();
                return;
            }

            DocumentationEntry entry = entries.stream()
                    .filter(de -> de.sourceFile().equals(file))
                    .findFirst().orElse(entries.getFirst());

            lastDocPos = index;
            Platform.runLater(() -> displayDocPopup(entry, e.getScreenX(), e.getScreenY()));
        } catch (Exception ex) {
            closeDocumentation();
        }
    }

    private void displayDocPopup(DocumentationEntry entry, double screenX, double screenY) {
        closeDocumentation();

        // Try to parse as Markdown
        Parser parser = Parser.builder().build();
        org.commonmark.node.Node document = parser.parse(entry.doc());
        HtmlRenderer renderer = HtmlRenderer.builder()
                .escapeHtml(false)
                .softbreak("<br/>")
                .build();
        String html = renderer.render(document);

        // Load to webview
        String htmlBody = """
                <!DOCTYPE html>
                <html>
                    <head>
                        <link rel="stylesheet" href="%s">
                        <link rel="stylesheet" href="%s">
                    </head>
                    <body>
                        <h1 style="margin: 0">%s</h1>
                        %s
                        <script src="%s"></script>
                        <script>hljs.highlightAll();</script>
                    </body>
                </html>"""
                .formatted(
                        FXMLUtils.loadCSS(HIGHLIGHT_CSS),
                        FXMLUtils.loadCSS(DOCUMENTATION_CSS),
                        entry.name(),
                        html,
                        FXMLUtils.loadCSS(HIGHLIGHT_JS)
                );
        webView.getEngine().loadContent(htmlBody);

        VBox content = new VBox();
        content.setOpacity(0);
        content.setMaxWidth(500);
        content.setMaxHeight(400);
        content.getChildren().add(webView);

        content.setOnMouseExited(e -> docCloseTask = docScheduler.schedule(
                () -> Platform.runLater(this::closeDocumentation),
                DOCUMENTATION_DELAY.toMillis(),
                TimeUnit.MILLISECONDS
        ));
        content.setOnMouseEntered(e -> {
            if (docCloseTask != null && !docCloseTask.isDone()) {
                docCloseTask.cancel(false);
            }
        });

        docPopup = FXUtil.showPopup(this, screenX - 5, screenY - 5, content);
        // Fade-In Animation
        FadeTransition fadeIn = new FadeTransition(javafx.util.Duration.millis(500), content);
        fadeIn.setFromValue(0);
        fadeIn.setToValue(1);
        fadeIn.play();
        docPopup.setOnHidden(event -> {
            docPopup = null;
            lastDocPos = -1;
            if (docCloseTask != null && !docCloseTask.isDone()) {
                docCloseTask.cancel(false);
            }
        });
    }

    private void closeDocumentation() {
        if (docPopup != null) {
            docPopup.hide();
            docPopup = null;
            lastDocPos = -1;
        }
    }

    private void cancelDocumentationTask() {
        // Cancel existing doc lookup task
        if (docLookupTask != null && !docLookupTask.isDone()) {
            docLookupTask.cancel(false);
        }
    }

    private void scheduleDocumentationTask(MouseEvent event) {
        docLookupTask = docScheduler.schedule(
                () -> showDocumentation(event),
                DOCUMENTATION_DELAY.toMillis(),
                TimeUnit.MILLISECONDS
        );
    }

    private void createWebView() {
        webView = new WebView();
        webView.setPrefWidth(400);
        webView.setPrefHeight(500);
        webView.setContextMenuEnabled(false);
        webView.getEngine().documentProperty().addListener((obs, oldDoc, newDoc) -> {
            new Thread(() -> {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                if (newDoc != null) {
                    Platform.runLater(() -> {
                        try {
                            Object result = webView.getEngine().executeScript(
                                    "document.body.offsetHeight"
                            );
                            Object widthResult = webView.getEngine().executeScript(
                                    "document.body.offsetWidth"
                            );

                            double height = ((Number) result).doubleValue() + 40;
                            double width = ((Number) widthResult).doubleValue() + 20;

                            height = Math.min(height, 500);
                            width = Math.min(width, 400);

                            /*webView.setPrefWidth(width);
                            webView.setPrefHeight(height);*/

                            SizeTransition transition = new SizeTransition(
                                    webView,
                                    javafx.util.Duration.millis(1000)
                            );
                            transition.playTo(width, height);
                        } catch (Exception e) {
                            log.error(e);
                        }
                    });
                }
            }).start();
        });
    }

    private Task<StyleSpans<Collection<String>>> computeHighlightingAsync() {
        String text = codeArea.getText();
        Task<StyleSpans<Collection<String>>> task = new Task<>() {
            @Override
            protected StyleSpans<Collection<String>> call() {
                return new Styler(text, errorRanges).style();
            }
        };
        executor.execute(task);
        return task;
    }

    private void applyHighlighting(StyleSpans<Collection<String>> highlighting) {
        Platform.runLater(() -> {
            currentHighlighting = highlighting;
            codeArea.setStyleSpans(0, highlighting);
        });
    }

    private void highlightWordUnderMouse(double x, double y) {
        try {
            int index = codeArea.hit(x, y).getInsertionIndex();
            if (index < 0) return;

            int[] requireBounds = findRequireStringBoundsAtPosition(index, codeArea.getText());
            if (requireBounds != null) {
                applyHoverHighlight(requireBounds[0], requireBounds[1]);
                return;
            }

            String word = EditorUtil.getLuaWordAtPosition(codeArea, index);
            Collection<String> stylesAtPos = styleAtPosition(index);
            if (word.isEmpty() || Styler.isKeyword(word) || StringUtil.isNumber(word)
                    || Styler.isInsideDoubleQuotedString(codeArea.getText(), index)
                    || (stylesAtPos != null && stylesAtPos.contains("comment"))) {
                clearHover();
                return;
            }
            // find absolute start/end of this word
            int start = index;
            int end = index;
            String text = codeArea.getText();
            while (start > 0 && EditorUtil.isLuaIdChar(text.charAt(start - 1))) start--;
            while (end < text.length() && EditorUtil.isLuaIdChar(text.charAt(end))) end++;
            applyHoverHighlight(start, end);
        } catch (Exception ex) {
            clearHover();
        }
    }

    private void applyHoverHighlight(int start, int end) {
        if (currentHighlighting == null) return;
        if (start < 0 || end <= start) return;
        if (start == hoverStart && end == hoverEnd) return;
        codeArea.setCursor(Cursor.HAND);
        hoverStart = start;
        hoverEnd = end;

        StyleSpansBuilder<Collection<String>> builder = new StyleSpansBuilder<>();
        int pos = 0;
        for (StyleSpan<Collection<String>> span : currentHighlighting) {
            int len = span.getLength();
            int spanStart = pos;
            int spanEnd = pos + len;
            Collection<String> styles = span.getStyle();

            if (spanEnd <= start || spanStart >= end) {
                builder.add(styles, len);
            } else {
                int preLen = Math.max(0, start - spanStart);
                int overlapStart = Math.max(spanStart, start);
                int overlapEnd = Math.min(spanEnd, end);
                int overlapLen = overlapEnd - overlapStart;
                int postLen = Math.max(0, spanEnd - end);

                if (preLen > 0) builder.add(styles, preLen);
                if (overlapLen > 0) {
                    ArrayList<String> merged = new ArrayList<>(styles);
                    if (!merged.contains("hover")) merged.add("hover");
                    if (!merged.contains("underline")) merged.add("underline");
                    builder.add(merged, overlapLen);
                }
                if (postLen > 0) builder.add(styles, postLen);
            }
            pos += len;
        }

        StyleSpans<Collection<String>> merged = builder.create();
        Platform.runLater(() -> codeArea.setStyleSpans(0, merged));
    }

    private int[] findRequireStringBoundsAtPosition(int pos, String text) {
        if (text == null || text.isEmpty()) return null;
        Matcher m = STRING_PATTERN.matcher(text);
        while (m.find()) {
            if (pos >= m.start() && pos < m.end()) {
                // crude extraction not needed here; only check if this string is argument of require(...)
                int lookbackStart = Math.max(0, m.start() - 50);
                String before = text.substring(lookbackStart, m.start());
                Matcher rb = REQUIRE_BEFORE_PATTERN.matcher(before);
                if (rb.find() && rb.end() == before.length()) {
                    return new int[]{m.start(), m.end()};
                } else {
                    return null;
                }
            }
        }
        return null;
    }

    private void clearHover() {
        if (hoverStart == -1 && hoverEnd == -1) return;
        hoverStart = -1;
        hoverEnd = -1;
        lastCaretRanges = null;
        codeArea.setCursor(Cursor.TEXT);
        if (currentHighlighting != null) {
            Platform.runLater(() -> codeArea.setStyleSpans(0, currentHighlighting));
        }
    }

    private void applyCaretHighlight(int caretPos) {
        if (currentHighlighting == null) return;
        String text = codeArea.getText();
        if (text == null) text = "";

        int[][] idRanges = computeCaretHighlightRanges(text, caretPos);
        int[][] bracketRanges = computeBracketHighlightRanges(text, caretPos);

        List<int[]> combinedList = new ArrayList<>();
        if (idRanges != null) for (int[] r : idRanges) combinedList.add(r);
        if (bracketRanges != null) for (int[] r : bracketRanges) combinedList.add(r);

        int[][] normalized = normalizeRanges(combinedList.toArray(new int[0][]));

        if (areRangesEqual(lastCaretRanges, normalized)) return;
        lastCaretRanges = normalized;

        if (normalized.length == 0) {
            Platform.runLater(() -> codeArea.setStyleSpans(0, currentHighlighting));
            return;
        }

        StyleSpansBuilder<Collection<String>> builder = new StyleSpansBuilder<>();
        int pos = 0;
        for (StyleSpan<Collection<String>> span : currentHighlighting) {
            int len = span.getLength();
            int spanStart = pos;
            int spanEnd = pos + len;
            Collection<String> styles = span.getStyle();

            List<int[]> intersections = new ArrayList<>();
            for (int[] r : normalized) {
                int a = Math.max(spanStart, r[0]);
                int b = Math.min(spanEnd, r[1]);
                if (b > a) intersections.add(new int[]{a - spanStart, b - spanStart});
            }

            if (intersections.isEmpty()) {
                builder.add(styles, len);
            } else {
                int cursor = 0;
                for (int[] seg : intersections) {
                    int segStart = seg[0];
                    int segEnd = seg[1];
                    if (segStart > cursor) builder.add(styles, segStart - cursor);

                    ArrayList<String> merged = new ArrayList<>(styles);
                    if (!merged.contains("highlighted")) {
                        merged.add("highlighted");
                    }

                    // detect if this intersection covers a parenthesis/brace character -> add specific class
                    int absIndex = spanStart + segStart;
                    if (segEnd - segStart == 1 && absIndex >= 0 && absIndex < text.length()) {
                        char ch = text.charAt(absIndex);
                        if (ch == '(' || ch == ')') {
                            if (!merged.contains("paren")) merged.add("paren");
                        } else if (ch == '{' || ch == '}') {
                            if (!merged.contains("brace")) merged.add("brace");
                        }
                    }

                    builder.add(merged, segEnd - segStart);
                    cursor = segEnd;
                }
                if (cursor < len) builder.add(styles, len - cursor);
            }

            pos += len;
        }

        StyleSpans<Collection<String>> merged = builder.create();
        Platform.runLater(() -> codeArea.setStyleSpans(0, merged));
    }

    /**
     * Compute ranges for caret highlighting. If caret is within an identifier and that identifier is not a keyword,
     * return all occurrences of that identifier (word boundaries). Comments are still excluded, but strings are
     * allowed.
     */
    private int[][] computeCaretHighlightRanges(String text, int caretPos) {
        int len = text.length();
        if (caretPos < 0) caretPos = 0;
        if (caretPos > len) caretPos = len;

        // find identifier under caret
        int start = caretPos;
        int end = caretPos;
        if (start > 0 && start == len) start = len - 1;
        while (start > 0 && EditorUtil.isLuaIdChar(text.charAt(start - 1))) start--;
        while (end < len && EditorUtil.isLuaIdChar(text.charAt(end))) end++;
        if (start >= end) return new int[0][];

        String word = text.substring(start, end);
        if (word.isEmpty() || Styler.isKeyword(word) || StringUtil.isNumber(word)) return new int[0][];

        // find all occurrences with word boundaries
        List<int[]> out = new ArrayList<>();
        Pattern p = Pattern.compile("\\b" + Pattern.quote(word) + "\\b");
        Matcher m = p.matcher(text);
        while (m.find()) {
            int a = m.start();
            int b = m.end();
            // ensure occurrence is not inside comment by checking currentHighlighting styles
            Collection<String> styles = styleAtPosition(a);
            if (styles != null && styles.contains("comment")) continue;
            out.add(new int[]{a, b});
        }
        return out.toArray(new int[out.size()][]);
    }

    /**
     * Compute bracket highlight ranges (single-character ranges). Highlights '(' , ')' , '{' , '}' when caret touches
     * them; for parentheses and braces also tries to find matching pair when caret is between them and highlights
     * both.
     */
    private int[][] computeBracketHighlightRanges(String text, int caretPos) {
        List<Integer> indices = new ArrayList<>();
        int len = text.length();
        if (len == 0) return new int[0][];
        if (caretPos > 0) {
            char c = text.charAt(caretPos - 1);
            if (isBracketChar(c)) indices.add(caretPos - 1);
        }
        if (caretPos < len) {
            char c = text.charAt(caretPos);
            if (isBracketChar(c)) indices.add(caretPos);
        }

        // matching round parentheses
        int openParen = findMatchingOpen(text, caretPos, '(', ')');
        int closeParen = findMatchingClose(text, caretPos, '(', ')');
        if (openParen >= 0 && closeParen >= 0 && openParen < closeParen) {
            indices.add(openParen);
            indices.add(closeParen);
        }

        // matching braces
        int openBrace = findMatchingOpen(text, caretPos, '{', '}');
        int closeBrace = findMatchingClose(text, caretPos, '{', '}');
        if (openBrace >= 0 && closeBrace >= 0 && openBrace < closeBrace) {
            indices.add(openBrace);
            indices.add(closeBrace);
        }

        // remove duplicates and convert to ranges
        List<int[]> out = new ArrayList<>();
        indices.stream().distinct().sorted().forEach(i -> out.add(new int[]{i, i + 1}));
        return out.toArray(new int[out.size()][]);
    }

    private boolean isBracketChar(char c) {
        return c == '(' || c == ')' || c == '{' || c == '}';
    }

    /**
     * Find matching open char to the left of caret (ignoring nesting) using standard depth method. Scans left from
     * caret-1.
     */
    private int findMatchingOpen(String text, int caretPos, char openChar, char closeChar) {
        int depth = 0;
        for (int i = caretPos - 1; i >= 0; i--) {
            char ch = text.charAt(i);
            if (ch == closeChar) depth++;
            else if (ch == openChar) {
                if (depth == 0) return i;
                depth--;
            }
        }
        return -1;
    }

    /**
     * Find matching close char to the right of caret (ignoring nesting) using standard depth method. Scans right from
     * caret.
     */
    private int findMatchingClose(String text, int caretPos, char openChar, char closeChar) {
        int depth = 0;
        int len = text.length();
        for (int i = caretPos; i < len; i++) {
            char ch = text.charAt(i);
            if (ch == openChar) depth++;
            else if (ch == closeChar) {
                if (depth == 0) return i;
                depth--;
            }
        }
        return -1;
    }

    private Collection<String> styleAtPosition(int pos) {
        if (currentHighlighting == null) return null;
        int cursor = 0;
        for (StyleSpan<Collection<String>> span : currentHighlighting) {
            int len = span.getLength();
            if (pos >= cursor && pos < cursor + len) {
                return span.getStyle();
            }
            cursor += len;
        }
        return null;
    }

    private int[][] normalizeRanges(int[][] ranges) {
        if (ranges == null || ranges.length == 0) return new int[0][];
        int[][] copy = Arrays.copyOf(ranges, ranges.length);
        Arrays.sort(copy, Comparator.comparingInt(a -> a[0]));
        List<int[]> out = new ArrayList<>();
        int cs = copy[0][0];
        int ce = copy[0][1];
        for (int i = 1; i < copy.length; i++) {
            int s = copy[i][0];
            int e = copy[i][1];
            if (s <= ce) ce = Math.max(ce, e);
            else {
                out.add(new int[]{cs, ce});
                cs = s;
                ce = e;
            }
        }
        out.add(new int[]{cs, ce});
        return out.toArray(new int[out.size()][]);
    }

    private boolean areRangesEqual(int[][] a, int[][] b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            if (a[i][0] != b[i][0] || a[i][1] != b[i][1]) return false;
        }
        return true;
    }

    // Editor interface implementations (similar to XMLEditor)

    @Override
    public void loadFile(File file) {
        String contentLocal;
        try {
            contentLocal = FileUtils.readFileToString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            contentLocal = "Error loading file";
            loadError = true;
            log.error("Failed to load file: " + file.getAbsolutePath());
            log.error(e);
        }
        this.file = file;
        codeArea.replaceText(contentLocal);
        new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) { /* ignore */ }
            Platform.runLater(() -> {
                codeArea.moveTo(initialLine, initialColumn);
                codeArea.requestFollowCaret();
                codeArea.requestFocus();
                initialLine = initialColumn = -1;
            });
        }).start();
        setDirty(false);
    }

    @Override
    public void save() {
        if (file != null && !loadError) {
            String backup = content;
            content = codeArea.getText();
            try {
                FileUtils.write(file, content, StandardCharsets.UTF_8);
                setDirty(false);
            } catch (IOException e) {
                log.error("Failed to save file: " + file.getAbsolutePath());
                log.error(e);
                content = backup;
            }
        }
    }

    @Override
    public void saveAs(File file) {
        if (file != null) {
            this.file = file;
            save();
        }
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return dirty;
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        this.file = null;
        this.content = null;
        this.codeArea.dispose();
        this.executor.shutdown();
        if (highlightingSubscription != null) highlightingSubscription.unsubscribe();
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        if (destination.is(Integer[].class)) {
            Integer[] lineColumn = (Integer[]) destination.get();
            if (lineColumn.length > 0) {
                int line = lineColumn[0];
                int column = lineColumn.length > 1 ? lineColumn[1] : 0;
                if (initialColumn == 0 && initialLine == 0) {
                    initialLine = line - 1;
                    initialColumn = column;
                } else {
                    this.codeArea.moveTo(line - 1, column);
                    this.codeArea.requestFollowCaret();
                }
            }
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        if (listener != null) {
            unsavedChangesListeners.add(listener);
        }
    }

    private void setDirty(boolean isDirty) {
        if (dirty != isDirty) {
            dirty = isDirty;
            for (Consumer<Boolean> listener : unsavedChangesListeners) {
                listener.accept(dirty);
            }
        }
    }

    // -------------------------
    // Lua Styler (inner class)
    // -------------------------

    public static class Styler {
        // Lua keywords set
        private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
                "and", "break", "do", "else", "elseif", "end", "false", "for", "function",
                "goto", "if", "in", "local", "nil", "not", "or", "repeat", "return",
                "then", "true", "until", "while", "require"
        ));

        private static final Pattern LUA_PATTERN = Pattern.compile(
                "(?<COMMENT>--\\[\\[.*?\\]\\]|--.*?$)"
                        + "|(?<STRING>\\[\\[.*?\\]\\]|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')"
                        + "|(?<NUMBER>[+-]?(?:\\d+\\.\\d*|\\d*\\.\\d+|\\d+)(?:[eE][+-]?\\d+)?)"
                        + "|(?<IDENT>[A-Za-z_][A-Za-z0-9_]*)",
                Pattern.DOTALL | Pattern.MULTILINE
        );

        private final String text;
        private final StyleSpansBuilder<Collection<String>> spansBuilder;
        private final int[][] errorRanges;
        private int lastSpanEnd;

        public Styler(String text, int[][] errorRanges) {
            this.text = text == null ? "" : text;
            this.spansBuilder = new StyleSpansBuilder<>();
            this.errorRanges = errorRanges;
            this.lastSpanEnd = 0;
        }

        public StyleSpans<Collection<String>> style() {
            Matcher m = LUA_PATTERN.matcher(text);
            int len = text.length();
            while (m.find()) {
                if (m.start() > lastSpanEnd) {
                    Collection<String> styles = getStylesForRange();
                    spansBuilder.add(styles, m.start() - lastSpanEnd);
                    lastSpanEnd = m.start();
                }
                if (m.group("COMMENT") != null) {
                    Collection<String> styles = getStylesForPosition(m.start());
                    styles.add("comment");
                    spansBuilder.add(styles, m.end() - m.start());
                } else if (m.group("STRING") != null) {
                    Collection<String> styles = getStylesForPosition(m.start());
                    styles.add("string");
                    spansBuilder.add(styles, m.end() - m.start());
                } else if (m.group("NUMBER") != null) {
                    Collection<String> styles = getStylesForPosition(m.start());
                    styles.add("number");
                    spansBuilder.add(styles, m.end() - m.start());
                } else if (m.group("IDENT") != null) {
                    String id = m.group("IDENT");
                    int after = m.end();
                    boolean isFunction = false;
                    int i = after;
                    while (i < text.length() && Character.isWhitespace(text.charAt(i))) i++;
                    if (i < text.length() && text.charAt(i) == '(') isFunction = true;

                    Collection<String> styles = getStylesForPosition(m.start());
                    if (isKeyword(id)) {
                        styles.add("keyword");
                    } else if (isFunction) {
                        styles.add("function");
                    } else {
                        styles.add("identifier");
                    }
                    spansBuilder.add(styles, m.end() - m.start());
                }
                lastSpanEnd = m.end();
            }
            if (lastSpanEnd < len) {
                Collection<String> styles = getStylesForRange();
                spansBuilder.add(styles, len - lastSpanEnd);
                lastSpanEnd = len;
            }
            return spansBuilder.create();
        }

        private Collection<String> getStylesForPosition(int pos) {
            Collection<String> styles = new ArrayList<>();
            if (errorRanges == null) return styles;
            for (int[] range : errorRanges) {
                if (pos >= range[0] && pos < range[1]) {
                    styles.add("error");
                    break;
                }
            }
            return styles;
        }

        private Collection<String> getStylesForRange() {
            Collection<String> styles = new ArrayList<>();
            if (errorRanges == null) return styles;
            for (int[] range : errorRanges) {
                if (lastSpanEnd >= range[0] && lastSpanEnd < range[1]) {
                    styles.add("error");
                    break;
                }
            }
            return styles;
        }

        public static boolean isKeyword(String s) {
            return s != null && KEYWORDS.contains(s);
        }

        public static boolean isInsideDoubleQuotedString(String text, int pos) {
            if (text == null || text.isEmpty()) return false;
            Matcher m = LUA_PATTERN.matcher(text);
            while (m.find()) {
                if (m.group("STRING") != null) {
                    int s = m.start("STRING");
                    int e = m.end("STRING");
                    if (pos >= s && pos < e) {
                        String matched = m.group("STRING");
                        return matched.length() > 0 && matched.charAt(0) == '"';
                    }
                }
            }
            return false;
        }
    }
}
