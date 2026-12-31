package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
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
import javafx.stage.Popup;
import org.apache.commons.io.FileUtils;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.data.XmlContext;
import org.rawedit.unitseditor.docs.core.AbstractDocumentationProvider;
import org.rawedit.unitseditor.docs.core.DocumentationEntry;
import org.rawedit.unitseditor.docs.ui.CompletionPopup;
import org.rawedit.unitseditor.docs.ui.DocumentationPopup;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.components.editor.CodeDocument;
import org.rawedit.unitseditor.components.editors.common.FindBar;
import org.rawedit.unitseditor.components.editor.CodeProblems;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.settings.Language;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XMLEditor extends AnchorPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private static final String XML_CSS = "/org/rawedit/unitseditor/assets/css/xml-editor.css";
    private static final javafx.util.Duration DOCUMENTATION_DELAY = javafx.util.Duration.millis(800);

    private final CodeArea codeArea;
    private final ScrollBar vBar;
    private final ScrollBar hBar;
    private final ExecutorService executor;
    private final Subscription highlightingSubscription;
    private final CodeDocument document;
    private final FindBar findBar;
    private final CodeProblems problems;


    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), getClass().getClassLoader());
    private final DocumentationPopup documentation = new DocumentationPopup(this);
    private final PauseTransition documentationDelay = new PauseTransition(DOCUMENTATION_DELAY);
    private final CompletionPopup completion;
    /**
     * Number of the latest lookup. Results of older ones are dropped.
     */
    private int documentationRequest = 0;

    private volatile StyleSpans<Collection<String>> currentHighlighting;

    private boolean skipVBarListener = false;
    private boolean skipHBarListener = false;
    private int hoverStart = -1;
    private int hoverEnd = -1;
    private int[][] lastCaretRanges = null;
    private double mouseX;
    private double mouseY;



    public XMLEditor() {
        // Init Code Area
        executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "highlighting");
            t.setDaemon(true);
            return t;
        });
        codeArea = new CodeArea();
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));
        codeArea.getStylesheets().add(FXMLUtils.loadCSS(XML_CSS));
        AnchorPane.setTopAnchor(codeArea, 0.0);
        AnchorPane.setLeftAnchor(codeArea, 0.0);
        AnchorPane.setRightAnchor(codeArea, 0.0);
        AnchorPane.setBottomAnchor(codeArea, 0.0);
        this.getChildren().add(codeArea);
        document = new CodeDocument(codeArea);
        codeArea.caretPositionProperty().addListener((obs, oldValue, newValue) -> {
            applyCaretHighlight(newValue);
        });
        codeArea.setOnMouseClicked(this::handleMouseClick);
        codeArea.setOnMouseMoved(this::handleMouseMove);
        codeArea.setOnKeyPressed(this::handleKeyPress);
        codeArea.setOnKeyReleased(this::handleKeyRelease);
        problems = new CodeProblems(codeArea, bundle);
        highlightingSubscription = codeArea.multiPlainChanges()
                .successionEnds(Duration.ofMillis(300))
                .retainLatestUntilLater(executor)
                .supplyTask(this::analyseAsync)
                .awaitLatest(codeArea.multiPlainChanges())
                .filterMap(t -> {
                    if (t.isSuccess()) {
                        return Optional.of(t.get());
                    } else {
                        log.error(new Exception(t.getFailure()));
                        return Optional.empty();
                    }
                })
                .subscribe(this::apply);
        completion = new CompletionPopup(codeArea, "xml", XMLEditor::startsCompletion);
        // Init Scrollbar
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
        findBar = FindBar.installAbove(this, codeArea);
    }

    private void handleMouseClick(MouseEvent event) {
        int caretPosition = codeArea.getCaretPosition();
        if (event.isControlDown() && event.getButton() == MouseButton.PRIMARY) {
            String word = EditorUtil.getXmlWordAtPosition(codeArea, caretPosition);
            Object[] tagInfo = EditorUtil.findOuterTag(codeArea, caretPosition);
            XmlContext context = EditorUtil.detectXMLContext(codeArea, caretPosition);
            if (!word.isEmpty() && (context == XmlContext.TAG || context == XmlContext.ATTRIBUTE)) {
                List<IdentifierEntry> identifier = Instance.listIdentifiers(word, (String) tagInfo[0]);
                if (!identifier.isEmpty()) {
                    if (identifier.size() == 1) {
                        IdentifierEntry entry = identifier.getFirst();
                        // single identifier found, open it
                        Instance.openEditorByIdentifier(entry);
                    } else {
                        // multiple identifiers found, display selection tooltip
                        final AtomicReference<Popup> popup = new AtomicReference<>();
                        List<Node> items = new ArrayList<>();
                        for (int i = 0; i < identifier.size(); i++) {
                            IdentifierEntry entry = identifier.get(i);
                            String format = "%d. %s (Line %d)";
                            if (entry.line() < 0) {
                                format = "%d. %s";
                            }
                            Button item = new Button(format
                                    .formatted(i + 1, entry.file().getName(), entry.line())
                            );
                            item.setMnemonicParsing(false);
                            item.setDefaultButton(false);
                            item.getStyleClass().add("icon-button");
                            item.setOnAction(e -> {
                                int index = items.indexOf((Node) e.getSource());
                                IdentifierEntry selected = identifier.get(index);
                                Instance.openEditorByIdentifier(selected);
                                if (popup.get() != null) {
                                    popup.get().hide();
                                }
                            });
                            items.add(item);
                        }
                        // show popup at mouse location
                        popup.set(FXUtil.showSelectionPopup(this, event.getScreenX(), event.getScreenY(), items, 300,
                                26));
                    }
                } else {
                    // no identifier found, display tooltip with message
                    Label item = new Label(bundle.getString("no_definition").formatted(word));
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
            // Schedule documentation lookup after delay
            scheduleDocumentationTask(event);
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
        }
    }

    // ----------------
    // Documentation --
    // ----------------

    private void showDocumentation(MouseEvent e) {
        AbstractDocumentationProvider provider = Instance.getDocsForLanguage("xml");
        if (provider == null || !codeArea.isHover() || documentation.isShowing() || completion.isShowing()) return;
        // Behind the end of a line there is no character
        OptionalInt index = codeArea.hit(e.getX(), e.getY()).getCharacterIndex();
        if (index.isEmpty()) return;
        String text = codeArea.getText();
        File current = document.file();
        int request = ++documentationRequest;
        executor.execute(() -> {
            List<DocumentationEntry> entries = provider.describe(text, index.getAsInt(), current);
            Platform.runLater(() -> {
                if (request != documentationRequest || !codeArea.isHover()) return;
                documentation.show(entries, e.getScreenX(), e.getScreenY());
            });
        });
    }

    /**
     * Whether suggestions open by themselves behind this text: in a name, and behind a start tag for its values.
     */
    private static boolean startsCompletion(String before) {
        if (before.isEmpty()) return false;
        char last = before.charAt(before.length() - 1);
        boolean startTag = last == '>' && before.lastIndexOf('<') >= 0
                && !before.startsWith("</", before.lastIndexOf('<')) && !before.endsWith("/>");
        return last == '<' || before.endsWith("</") || startTag || Character.isLetterOrDigit(last) || last == '_';
    }

    private void closeDocumentation() {
        documentation.hide();
    }

    private void cancelDocumentationTask() {
        documentationDelay.stop();
        documentationRequest++;
    }

    private void scheduleDocumentationTask(MouseEvent event) {
        documentationDelay.setOnFinished(e -> showDocumentation(event));
        documentationDelay.playFromStart();
    }

    // ---------------
    // Highlighting --
    // ---------------

    /** The colours of a text and what is wrong with it. */
    private record Analysis(StyleSpans<Collection<String>> highlighting, List<TagValidator.Finding> findings) {
    }

    private Task<Analysis> analyseAsync() {
        String text = codeArea.getText();
        Task<Analysis> task = new Task<>() {
            @Override
            protected Analysis call() {
                StyleSpans<Collection<String>> highlighting = new Styler(text).style();
                List<TagValidator.Finding> findings;
                try {
                    findings = ProjectValidator.validate(text);
                } catch (RuntimeException e) {
                    log.error(e);
                    findings = List.of();
                }
                return new Analysis(findings.isEmpty() ? highlighting : underline(highlighting, findings), findings);
            }
        };
        executor.execute(task);
        return task;
    }

    private static StyleSpans<Collection<String>> underline(StyleSpans<Collection<String>> highlighting,
                                                            List<TagValidator.Finding> findings) {
        StyleSpansBuilder<Collection<String>> marks = new StyleSpansBuilder<>();
        int end = 0;
        for (TagValidator.Finding finding : findings) {
            int start = finding.offset(), length = Math.min(finding.length(), highlighting.length() - start);
            if (start < end || length <= 0) continue;
            marks.add(List.of(), start - end);
            marks.add(List.of("problem"), length);
            end = start + length;
        }
        marks.add(List.of(), highlighting.length() - end);
        return highlighting.overlay(marks.create(), (styles, mark) -> {
            if (mark.isEmpty()) return styles;
            List<String> both = new ArrayList<>(styles);
            both.addAll(mark);
            return both;
        });
    }

    private void apply(Analysis analysis) {
        currentHighlighting = analysis.highlighting();
        codeArea.setStyleSpans(0, currentHighlighting);
        problems.show(analysis.findings());
    }

    /**
     * Lets another view show a problem.
     *
     * @param onOpen gets the place in the text and returns whether it has shown it
     */
    public void setOnOpenProblem(IntPredicate onOpen) {
        problems.setOnOpen(onOpen);
    }

    @Override
    public Node[] bottomBarItems() {
        return new Node[]{problems.node()};
    }

    // -----------------------
    // Highlight: Underline --
    // -----------------------

    private void highlightWordUnderMouse(double x, double y) {
        try {
            int index = codeArea.hit(x, y).getInsertionIndex();
            if (index < 0) return;

            String word = EditorUtil.getXmlWordAtPosition(codeArea, index);
            XmlContext context = EditorUtil.detectXMLContext(codeArea, index);
            if (word.isEmpty() || context == XmlContext.TEXT || StringUtil.isNumber(word)) {
                clearHover();
                return;
            }
            int start = index;
            int end = index;
            String text = codeArea.getText();
            while (start > 0 && !EditorUtil.isXMLDelimiter(text.charAt(start - 1))) start--;
            while (end < text.length() && !EditorUtil.isXMLDelimiter((text.charAt(end)))) end++;

            applyHoverHighlight(start, end);
        } catch (Exception ex) {
            clearHover();
        }
    }

    private void applyHoverHighlight(int start, int end) {
        if (currentHighlighting == null) return;
        if (start < 0 || end <= start) return;

        if (start == hoverStart && end == hoverEnd) return;
        hoverStart = start;
        hoverEnd = end;
        codeArea.setCursor(Cursor.HAND);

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

                if (preLen > 0) {
                    builder.add(styles, preLen);
                }

                if (overlapLen > 0) {
                    ArrayList<String> merged = new ArrayList<>(styles);
                    if (!merged.contains("hover")) merged.add("hover");
                    if (!merged.contains("underline")) merged.add("underline");
                    builder.add(merged, overlapLen);
                }

                if (postLen > 0) {
                    builder.add(styles, postLen);
                }
            }
            pos += len;
        }

        StyleSpans<Collection<String>> merged = builder.create();
        Platform.runLater(() -> codeArea.setStyleSpans(0, merged));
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

    // -------------------
    // Highlight: Caret --
    // -------------------

    /**
     * Compute ranges to highlight for a caret position and apply merged styles. Highlights either attribute
     * name+equals, attribute value (with quotes) or the tag that contains the caret plus its matching counterpart.
     */
    private void applyCaretHighlight(int caretPos) {
        if (currentHighlighting == null) return;
        String text = codeArea.getText();
        if (text == null) text = "";

        // compute highlight ranges (array of [start,end))
        int[][] ranges = computeCaretHighlightRanges(text, caretPos);
        int[][] normalized = normalizeRanges(ranges);

        // if unchanged, skip
        if (areRangesEqual(lastCaretRanges, normalized)) return;
        lastCaretRanges = normalized;

        // if no ranges -> restore base highlighting
        if (normalized.length == 0) {
            Platform.runLater(() -> codeArea.setStyleSpans(0, currentHighlighting));
            return;
        }

        // merge currentHighlighting and add "highlighted" to overlapping spans
        StyleSpansBuilder<Collection<String>> builder = new StyleSpansBuilder<>();
        int pos = 0;
        for (StyleSpan<Collection<String>> span : currentHighlighting) {
            int len = span.getLength();
            int spanStart = pos;
            int spanEnd = pos + len;
            Collection<String> styles = span.getStyle();

            boolean overlaps = false;
            int overlapPre = 0, overlapMid = 0, overlapPost = 0;

            // compute overlap with any highlight range
            int preLen = 0;
            int remaining = len;
            int cur = spanStart;
            // iterate over ranges to split span if needed
            int offset = 0;
            List<int[]> intersections = new ArrayList<>();
            for (int[] r : normalized) {
                int a = Math.max(spanStart, r[0]);
                int b = Math.min(spanEnd, r[1]);
                if (b > a) intersections.add(new int[]{a - spanStart, b - spanStart}); // relative to span
            }

            if (intersections.isEmpty()) {
                // no overlap, keep original
                builder.add(styles, len);
            } else {
                // build segments: possibly leading non-overlap, then alternating overlap/non-overlap
                int cursor = 0;
                for (int[] seg : intersections) {
                    int segStart = seg[0];
                    int segEnd = seg[1];
                    if (segStart > cursor) {
                        builder.add(styles, segStart - cursor);
                    }
                    // overlapping segment: merge "highlighted"
                    ArrayList<String> merged = new ArrayList<>(styles);
                    if (!merged.contains("highlighted")) merged.add("highlighted");
                    builder.add(merged, segEnd - segStart);
                    cursor = segEnd;
                }
                if (cursor < len) {
                    builder.add(styles, len - cursor);
                }
            }

            pos += len;
        }

        StyleSpans<Collection<String>> merged = builder.create();
        Platform.runLater(() -> codeArea.setStyleSpans(0, merged));
    }

    /**
     * Compute absolute ranges to highlight for caret position. Returns array of [ [start,end), ... ] or empty array if
     * none.
     */
    private int[][] computeCaretHighlightRanges(String text, int caretPos) {
        int len = text.length();
        if (caretPos < 0) caretPos = 0;
        if (caretPos > len) caretPos = len;

        // detect if caret is inside a comment and highlight whole comment
        int searchFrom = Math.max(0, caretPos - 1);
        int commentStart = text.lastIndexOf("<!--", searchFrom);
        if (commentStart != -1) {
            int commentEndIdx = text.indexOf("-->", commentStart + 4);
            int commentEnd = (commentEndIdx == -1) ? len : commentEndIdx + 3;
            if (caretPos >= commentStart && caretPos <= commentEnd) {
                return new int[][]{{commentStart, commentEnd}};
            }
        }

        // try attribute inside tag
        int[] tagBounds = findTagBoundsAround(text, caretPos);
        if (tagBounds != null) {
            int tagStart = tagBounds[0];
            int tagEnd = tagBounds[1];
            String attrs = text.substring(tagStart, tagEnd);
            Matcher m = Styler.ATTRIBUTES.matcher(attrs);
            while (m.find()) {
                int nameStart = tagStart + m.start(1);
                int nameEnd = tagStart + m.end(1);
                int eqStart = tagStart + m.end(1);
                int eqEnd = tagStart + m.end(2);
                int valStart = tagStart + m.start(3);
                int valEnd = tagStart + m.end(3);

                // if caret inside name or on '=' then highlight name + '='
                if (caretPos >= nameStart && caretPos <= eqEnd) {
                    return new int[][]{{nameStart, eqEnd}};
                }
                // if caret inside value (including quotes)
                if (caretPos >= valStart && caretPos <= valEnd) {
                    return new int[][]{{valStart, valEnd}};
                }
            }

            // if not attribute, and caret inside tag -> highlight tag and counterpart
            if (caretPos >= tagStart && caretPos <= tagEnd) {
                // determine tag name and whether closing
                int openLen = 1;
                if (tagStart + 1 < tagEnd && text.charAt(tagStart + 1) == '/') openLen = 2;
                int nameStart = tagStart + openLen;
                while (nameStart < tagEnd && Character.isWhitespace(text.charAt(nameStart))) nameStart++;
                int nameEnd = nameStart;
                while (nameEnd < tagEnd) {
                    char c = text.charAt(nameEnd);
                    if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                    nameEnd++;
                }
                if (nameEnd <= nameStart) return new int[0][];
                String tagName = text.substring(nameStart, nameEnd);
                boolean isClosing = (openLen == 2);
                int counterpartStart = -1, counterpartEnd = -1;
                if (!isClosing) {
                    int[] f = findMatchingClosingTag(text, tagEnd, tagName);
                    if (f != null) {
                        counterpartStart = f[0];
                        counterpartEnd = f[1];
                    }
                } else {
                    int[] b = findMatchingOpeningTag(text, tagStart, tagName);
                    if (b != null) {
                        counterpartStart = b[0];
                        counterpartEnd = b[1];
                    }
                }
                if (counterpartStart != -1) {
                    return new int[][]{{tagStart, tagEnd}, {counterpartStart, counterpartEnd}};
                } else {
                    return new int[][]{{tagStart, tagEnd}};
                }
            }
        }

        // nothing to highlight
        return new int[0][];
    }

    /**
     * Find bounds [start,end) of the tag markup that surrounds or is left of caret. returns null if no tag markup is
     * found around caret.
     */
    private int[] findTagBoundsAround(String text, int caretPos) {
        int len = text.length();
        // search backward for '<' until encountering a '>' (which would mean caret not inside tag)
        int lt = -1;
        for (int i = caretPos - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == '>') {
                // there's a closing bracket before a '<' -> not inside a tag
                return null;
            }
            if (c == '<') {
                lt = i;
                break;
            }
        }
        if (lt == -1) return null;

        // search forward for closing '>' skipping quoted '>' characters
        int j = lt + 1;
        boolean inQuote = false;
        char quote = 0;
        while (j < len) {
            char c = text.charAt(j);
            if (inQuote) {
                if (c == quote) inQuote = false;
            } else {
                if (c == '"' || c == '\'') {
                    inQuote = true;
                    quote = c;
                } else if (c == '>') {
                    return new int[]{lt, j + 1};
                }
            }
            j++;
        }
        // if no closing '>' found, take until end
        return new int[]{lt, len};
    }

    /**
     * Find matching closing tag (naive stack) for an opening tag starting at searchFrom returns [start,end) of matching
     * closing tag or null.
     */
    private int[] findMatchingClosingTag(String text, int searchFrom, String tagName) {
        int len = text.length();
        int depth = 0;
        int pos = searchFrom;
        while (pos < len) {
            int idx = text.indexOf('<', pos);
            if (idx == -1) break;
            // skip comments and processing instructions quickly
            if (idx + 4 <= len && text.startsWith("<!--", idx)) {
                int end = text.indexOf("-->", idx + 4);
                pos = (end == -1) ? len : end + 3;
                continue;
            }
            if (idx + 2 <= len && (text.startsWith("<?", idx) || text.startsWith("<!", idx))) {
                int end = text.indexOf('>', idx + 2);
                pos = (end == -1) ? len : end + 1;
                continue;
            }
            // find tag end (respect quotes)
            int j = idx + 1;
            boolean inQuote = false;
            char q = 0;
            while (j < len) {
                char c = text.charAt(j);
                if (inQuote) {
                    if (c == q) inQuote = false;
                } else {
                    if (c == '"' || c == '\'') {
                        inQuote = true;
                        q = c;
                    } else if (c == '>') break;
                }
                j++;
            }
            int tagEnd = (j < len) ? j + 1 : len;
            // determine if closing or self-closing or opening
            boolean closing = idx + 1 < len && text.charAt(idx + 1) == '/';
            // find tag name
            int nstart = idx + (closing ? 2 : 1);
            while (nstart < tagEnd && Character.isWhitespace(text.charAt(nstart))) nstart++;
            int nend = nstart;
            while (nend < tagEnd) {
                char c = text.charAt(nend);
                if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                nend++;
            }
            if (nend > nstart) {
                String name = text.substring(nstart, nend);
                if (name.equals(tagName)) {
                    if (closing) {
                        if (depth == 0) {
                            return new int[]{idx, tagEnd};
                        } else {
                            depth--;
                        }
                    } else {
                        // self closing?
                        if (tagEnd - 2 >= idx && text.charAt(tagEnd - 2) == '/') {
                            // self-closing: ignore
                        } else {
                            depth++;
                        }
                    }
                }
            }
            pos = tagEnd;
        }
        return null;
    }

    /**
     * Find matching opening tag (naive stack) for a closing tag at searchFrom (search backward). returns [start,end) of
     * matching opening tag or null.
     */
    private int[] findMatchingOpeningTag(String text, int searchTo, String tagName) {
        int pos = searchTo - 1;
        int depth = 0;
        while (pos >= 0) {
            int idx = text.lastIndexOf('<', pos);
            if (idx == -1) break;
            // skip comments/PI quickly
            if (idx + 4 <= text.length() && text.startsWith("<!--", idx)) {
                int start = text.lastIndexOf("<!--", idx);
                pos = (start == -1) ? -1 : start - 1;
                continue;
            }
            // find tag end (respect quotes)
            int j = idx + 1;
            boolean inQuote = false;
            char q = 0;
            while (j < text.length() && j <= pos) {
                char c = text.charAt(j);
                if (inQuote) {
                    if (c == q) inQuote = false;
                } else {
                    if (c == '"' || c == '\'') {
                        inQuote = true;
                        q = c;
                    } else if (c == '>') break;
                }
                j++;
            }
            int tagEnd = (j < text.length()) ? j + 1 : text.length();
            boolean closing = idx + 1 < text.length() && text.charAt(idx + 1) == '/';
            int nstart = idx + (closing ? 2 : 1);
            while (nstart < tagEnd && Character.isWhitespace(text.charAt(nstart))) nstart++;
            int nend = nstart;
            while (nend < tagEnd) {
                char c = text.charAt(nend);
                if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                nend++;
            }
            if (nend > nstart) {
                String name = text.substring(nstart, nend);
                if (name.equals(tagName)) {
                    if (!closing) {
                        if (depth == 0) {
                            return new int[]{idx, tagEnd};
                        } else {
                            depth--;
                        }
                    } else {
                        depth++;
                    }
                }
            }
            pos = idx - 1;
        }
        return null;
    }

    private int[][] normalizeRanges(int[][] ranges) {
        if (ranges == null || ranges.length == 0) return new int[0][];
        // clone to avoid mutating caller
        int[][] copy = Arrays.copyOf(ranges, ranges.length);
        // sort by start
        Arrays.sort(copy, Comparator.comparingInt(a -> a[0]));

        List<int[]> out = new ArrayList<>();
        int cs = copy[0][0];
        int ce = copy[0][1];
        for (int i = 1; i < copy.length; i++) {
            int s = copy[i][0];
            int e = copy[i][1];
            if (s <= ce) { // overlap or adjacent => merge
                ce = Math.max(ce, e);
            } else {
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

    // ---------
    // Editor --
    // ---------

    @Override
    public void loadFile(File file) {
        document.load(file);
    }

    @Override
    public void save() {
        if (!GameFiles.save(this)) document.save();
    }

    @Override
    public void saveAs(File file) {
        document.saveAs(file);
    }

    @Override
    public boolean hasUnsavedChanges() {
        return document.isDirty();
    }

    @Override
    public File getCurrentFile() {
        return document.file();
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        document.goTo(destination);
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        document.addDirtyListener(listener);
    }

    @Override
    public CodeArea codeArea() {
        return codeArea;
    }

    @Override
    public void find(boolean replace) {
        findBar.open(replace);
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public void dispose() {
        cancelDocumentationTask();
        closeDocumentation();
        this.completion.hide();
        document.dispose();
        problems.dispose();
        this.executor.shutdown();
        if (highlightingSubscription != null) highlightingSubscription.unsubscribe();
    }

    // ---------------
    // Styler Class --
    // ---------------

    public static class Styler {
        public static final Pattern ATTRIBUTES = Pattern.compile("(\\w+\\h*)(=)(\\h*\"[^\"]+\")");

        private final String text;
        private final StyleSpansBuilder<Collection<String>> spansBuilder;
        private int lastSpanEnd;

        public Styler(String text) {
            this.text = text == null ? "" : text;
            this.spansBuilder = new StyleSpansBuilder<>();
            this.lastSpanEnd = 0;
        }

        public StyleSpans<Collection<String>> style() {
            int len = text.length();
            int pos = 0;

            while (pos < len) {
                int idx = text.indexOf('<', pos);
                if (idx == -1) {
                    // rest as plain
                    spansBuilder.add(Collections.emptyList(), len - lastSpanEnd);
                    lastSpanEnd = len;
                    break;
                }

                // plain text before next '<'
                if (idx > lastSpanEnd) {
                    spansBuilder.add(Collections.emptyList(), idx - lastSpanEnd);
                    lastSpanEnd = idx;
                }

                // comment?
                if (idx + 4 <= len && text.startsWith("<!--", idx)) {
                    int end = text.indexOf("-->", idx + 4);
                    int endPos = end == -1 ? len : end + 3;
                    spansBuilder.add(Collections.singleton("comment"), endPos - idx);
                    lastSpanEnd = endPos;
                    pos = endPos;
                    continue;
                }

                // processing instruction?
                if (idx + 2 <= len && text.startsWith("<?", idx)) {
                    int end = text.indexOf("?>", idx + 2);
                    int endPos = end == -1 ? len : end + 2;

                    // add '<?' tagmark
                    int tagmarkLen = Math.min(2, endPos - idx);
                    if (tagmarkLen > 0) spansBuilder.add(Collections.singleton("tagmark"), tagmarkLen);

                    // parse PI name
                    int nameStart = idx + 2;
                    while (nameStart < endPos && Character.isWhitespace(text.charAt(nameStart))) nameStart++;
                    int nameEnd = nameStart;
                    while (nameEnd < endPos) {
                        char c = text.charAt(nameEnd);
                        if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                        nameEnd++;
                    }
                    if (nameEnd > nameStart) {
                        spansBuilder.add(Collections.singleton("anytag"), nameEnd - (idx + tagmarkLen));
                    }

                    // attributes between nameEnd and endPos-2
                    int attrsStart = nameEnd;
                    int attrsEnd = Math.max(attrsStart, endPos - 2); // exclude '?>'
                    if (attrsEnd > attrsStart) {
                        addAttributesSpans(attrsStart, attrsEnd);
                    }

                    // add '?>' tagmark (if present)
                    if (end != -1) {
                        spansBuilder.add(Collections.singleton("tagmark"), 2);
                    }

                    lastSpanEnd = endPos;
                    pos = endPos;
                    continue;
                }

                // normal element: find closing '>' (respect quotes)
                int j = idx + 1;
                boolean inQuote = false;
                char quote = 0;
                while (j < len) {
                    char c = text.charAt(j);
                    if (inQuote) {
                        if (c == quote) inQuote = false;
                    } else {
                        if (c == '"' || c == '\'') {
                            inQuote = true;
                            quote = c;
                        } else if (c == '>') {
                            break;
                        }
                    }
                    j++;
                }
                int endPos = (j < len) ? j + 1 : len;

                // determine open-mark length
                int openLen = 1;
                if (idx + 1 < endPos && text.charAt(idx + 1) == '/') openLen = 2;
                int openEnd = idx + openLen;

                // find element name
                int nameStart = openEnd;
                while (nameStart < endPos && Character.isWhitespace(text.charAt(nameStart))) nameStart++;
                int nameEnd = nameStart;
                while (nameEnd < endPos) {
                    char c = text.charAt(nameEnd);
                    if (!(Character.isLetterOrDigit(c) || c == '_' || c == ':' || c == '-' || c == '.')) break;
                    nameEnd++;
                }

                // compute closing bracket start (exclude trailing / before '>')
                int closeStart = endPos - 1;
                if (closeStart > nameEnd && text.charAt(closeStart - 1) == '/') closeStart--;

                // Add opening tagmark
                if (openEnd > idx) spansBuilder.add(Collections.singleton("tagmark"), openEnd - idx);

                // Add element name
                if (nameEnd > openEnd) spansBuilder.add(Collections.singleton("anytag"), nameEnd - openEnd);

                // Attributes region
                if (closeStart > nameEnd) {
                    addAttributesSpans(nameEnd, closeStart);
                } else if (closeStart == nameEnd) {
                    // nothing
                }

                // closing tagmark
                if (endPos > closeStart) spansBuilder.add(Collections.singleton("tagmark"), endPos - closeStart);

                lastSpanEnd = endPos;
                pos = endPos;
            }

            return spansBuilder.create();
        }

        // helper: parse attributes on the substring [absStart, absEnd) and append spans to builder
        private void addAttributesSpans(int absStart, int absEnd) {
            if (absEnd <= absStart) return;
            String attrs = text.substring(absStart, absEnd);
            int innerLast = 0;
            Matcher am = ATTRIBUTES.matcher(attrs);
            while (am.find()) {
                // gap before attribute
                if (am.start() > innerLast) {
                    spansBuilder.add(Collections.emptyList(), am.start() - innerLast);
                }
                // attribute name
                spansBuilder.add(Collections.singleton("attribute"),
                        am.end(1) - am.start(1));
                // '='
                spansBuilder.add(Collections.singleton("tagmark"),
                        am.end(2) - am.end(1));
                // value
                spansBuilder.add(Collections.singleton("avalue"),
                        am.end(3) - am.end(2));
                innerLast = am.end();
            }
            if (attrs.length() > innerLast) {
                spansBuilder.add(Collections.emptyList(), attrs.length() - innerLast);
            }
        }
    }
}
