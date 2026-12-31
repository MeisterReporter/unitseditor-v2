package org.rawedit.unitseditor.components.editors.common;

import javafx.scene.layout.AnchorPane;
import javafx.scene.Node;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.javafx.FXMLUtils;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.fxmisc.richtext.CodeArea;

import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Finds and replaces text in a {@link CodeArea}.
 */
public class FindBar extends GridPane {

    /** More matches are neither counted nor marked. */
    private static final int MAXIMUM_MATCHES = 20_000;

    /**
     * A found range of characters.
     */
    public record Match(int start, int end) {
    }

    private final CodeArea area;
    private final ResourceBundle bundle;
    private final TextField findField = new TextField();
    private final TextField replaceField = new TextField();
    private final Label countLabel = new Label();
    private final ToggleButton caseToggle;
    private final ToggleButton wordToggle;
    private final ToggleButton regexToggle;
    private final HBox replaceButtons;
    private final Runnable onMatchesChanged;

    private List<Match> matches = List.of();
    private int current = -1;

    /**
     * @param onMatchesChanged called when other text has to be marked
     */
    public FindBar(CodeArea area, ResourceBundle bundle, Runnable onMatchesChanged) {
        this.area = area;
        this.bundle = bundle;
        this.onMatchesChanged = onMatchesChanged;
        getStyleClass().add("find-bar");
        findField.setPromptText(bundle.getString("find.find"));
        findField.setPrefWidth(320);
        replaceField.setPromptText(bundle.getString("find.replace"));
        caseToggle = toggle("Aa", "find.case");
        wordToggle = toggle("W", "find.word");
        regexToggle = toggle(".*", "find.regex");
        countLabel.getStyleClass().add("small");
        countLabel.setMinWidth(80);
        HBox options = new HBox(2, caseToggle, wordToggle, regexToggle,
                EditorUi.iconButton("keyboard_arrow_up", bundle.getString("find.previous"), () -> move(-1)),
                EditorUi.iconButton("keyboard_arrow_down", bundle.getString("find.next"), () -> move(1)),
                countLabel, EditorUi.spacer(),
                EditorUi.iconButton("close", bundle.getString("find.close"), this::close));
        options.setAlignment(Pos.CENTER_LEFT);
        setHgrow(options, Priority.ALWAYS);
        Button replace = new Button(bundle.getString("find.replace"));
        replace.setOnAction(event -> replaceCurrent());
        Button replaceAll = new Button(bundle.getString("find.replace_all"));
        replaceAll.setOnAction(event -> replaceAll());
        replaceButtons = new HBox(6, replace, replaceAll);
        addRow(0, findField, options);
        addRow(1, replaceField, replaceButtons);

        findField.textProperty().addListener((obs, old, text) -> {
            search();
            select(firstFrom(area.getSelection().getStart()));
        });
        findField.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                move(event.isShiftDown() ? -1 : 1);
                event.consume();
            }
        });
        replaceField.setOnAction(event -> replaceCurrent());
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                close();
                event.consume();
            }
        });
        area.plainTextChanges().subscribe(change -> {
            if (isVisible()) search();
        });
        EditorUi.setShown(this, false);
    }

    /**
     * Adds a bar above the text of an editor, with the usual keys: Ctrl+F, Ctrl+H and F3.
     */
    public static FindBar installAbove(AnchorPane editor, CodeArea area) {
        FindBar bar = new FindBar(area, ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/asset_editors",
                Language.getLocale(), FindBar.class.getClassLoader()), () -> {
        });
        String css = FXMLUtils.loadCSS("/org/rawedit/unitseditor/assets/css/editors.css");
        bar.getStylesheets().add(css);
        AnchorPane.setTopAnchor(bar, 0.0);
        AnchorPane.setLeftAnchor(bar, 0.0);
        AnchorPane.setRightAnchor(bar, 0.0);
        List<Node> below = editor.getChildren().stream().filter(n -> AnchorPane.getTopAnchor(n) != null).toList();
        editor.getChildren().add(bar);
        Runnable move = () -> below.forEach(n -> AnchorPane.setTopAnchor(n, bar.isVisible() ? bar.getHeight() : 0.0));
        bar.heightProperty().addListener((obs, old, height) -> move.run());
        bar.visibleProperty().addListener((obs, old, visible) -> move.run());
        editor.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            if (event.isShortcutDown() && (code == KeyCode.F || code == KeyCode.H)) bar.open(code == KeyCode.H);
            else if (code == KeyCode.F3) bar.move(event.isShiftDown() ? -1 : 1);
            else return;
            event.consume();
        });
        return bar;
    }

    private ToggleButton toggle(String text, String tooltip) {
        ToggleButton button = EditorUi.textToggle(text, bundle.getString(tooltip));
        button.getStyleClass().add("tool-text");
        button.setOnAction(event -> {
            search();
            select(firstFrom(area.getSelection().getStart()));
        });
        return button;
    }

    /**
     * Shows the bar with the selected text as searched text.
     */
    public void open(boolean withReplace) {
        EditorUi.setShown(replaceField, withReplace);
        EditorUi.setShown(replaceButtons, withReplace);
        EditorUi.setShown(this, true);
        String selected = area.getSelectedText();
        if (!selected.isEmpty() && !selected.contains("\n")) {
            findField.setText(selected);
        }
        search();
        findField.requestFocus();
        findField.selectAll();
    }

    public void close() {
        EditorUi.setShown(this, false);
        matches = List.of();
        current = -1;
        onMatchesChanged.run();
        area.requestFocus();
    }

    public List<Match> getMatches() {
        return matches;
    }

    /**
     * The match that is selected, -1 if there is none.
     */
    public int getCurrent() {
        return current;
    }

    private Pattern pattern() {
        String input = findField.getText();
        if (input.isEmpty()) {
            return null;
        }
        String expression = regexToggle.isSelected() ? input : Pattern.quote(input);
        if (wordToggle.isSelected()) {
            expression = "(?<!\\w)(?:" + expression + ")(?!\\w)";
        }
        int flags = Pattern.MULTILINE;
        if (!caseToggle.isSelected()) {
            flags |= Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        }
        return Pattern.compile(expression, flags);
    }

    private void search() {
        List<Match> found = new ArrayList<>();
        boolean valid = true;
        try {
            Pattern pattern = pattern();
            if (pattern != null) {
                Matcher matcher = pattern.matcher(area.getText());
                while (found.size() < MAXIMUM_MATCHES && matcher.find()) {
                    if (matcher.end() > matcher.start()) {
                        found.add(new Match(matcher.start(), matcher.end()));
                    }
                }
            }
        } catch (PatternSyntaxException | StackOverflowError e) {
            valid = false;
        }
        matches = found;
        current = matches.indexOf(new Match(area.getSelection().getStart(), area.getSelection().getEnd()));
        updateCount(valid);
        onMatchesChanged.run();
    }

    private void updateCount(boolean valid) {
        boolean missing = !valid || matches.isEmpty() && !findField.getText().isEmpty();
        countLabel.setText(!valid ? bundle.getString("find.invalid")
                : findField.getText().isEmpty() ? ""
                : matches.isEmpty() ? bundle.getString("find.none")
                : "%s / %d%s".formatted(current < 0 ? "–" : String.valueOf(current + 1), matches.size(),
                matches.size() == MAXIMUM_MATCHES ? "+" : ""));
        countLabel.getStyleClass().remove("no-match");
        if (missing) {
            countLabel.getStyleClass().add("no-match");
        }
    }

    private int firstFrom(int position) {
        for (int i = 0; i < matches.size(); i++) {
            if (matches.get(i).start() >= position) {
                return i;
            }
        }
        return matches.isEmpty() ? -1 : 0;
    }

    private void select(int index) {
        if (index < 0) {
            return;
        }
        current = index;
        Match match = matches.get(index);
        area.selectRange(match.start(), match.end());
        area.requestFollowCaret();
        updateCount(true);
        onMatchesChanged.run();
    }

    /**
     * Goes to the next (1) or previous (-1) match and starts over at the end.
     */
    public void move(int direction) {
        if (!isVisible()) {
            open(false);
        }
        if (matches.isEmpty()) {
            return;
        }
        int index;
        if (direction > 0) {
            index = firstFrom(current >= 0 ? area.getSelection().getStart() + 1 : area.getSelection().getStart());
        } else {
            index = Math.floorMod(firstFrom(area.getSelection().getStart()) - 1, matches.size());
            if (matches.getLast().start() < area.getSelection().getStart()) {
                index = matches.size() - 1;
            }
        }
        select(index);
    }

    /**
     * The text a match is replaced by, with the groups ({@code $1}) of a regular expression.
     */
    private String replacement(Match match) {
        if (!regexToggle.isSelected()) {
            return replaceField.getText();
        }
        Matcher matcher = pattern().matcher(area.getText());
        matcher.find(match.start());
        StringBuilder result = new StringBuilder();
        matcher.appendReplacement(result, replaceField.getText());
        return result.substring(match.start());
    }

    private void replaceCurrent() {
        if (current < 0) {
            move(1);
            return;
        }
        Match match = matches.get(current);
        try {
            String replacement = replacement(match);
            area.replaceText(match.start(), match.end(), replacement);
            area.moveTo(match.start() + replacement.length());
            search();
            select(firstFrom(match.start() + replacement.length()));
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            updateCount(false);
        }
    }

    private void replaceAll() {
        if (matches.isEmpty()) {
            return;
        }
        try {
            String replacement = regexToggle.isSelected() ? replaceField.getText()
                    : Matcher.quoteReplacement(replaceField.getText());
            String text = area.getText();
            Matcher matcher = pattern().matcher(text);
            StringBuilder result = new StringBuilder();
            int count = 0;
            int first = -1;
            while (matcher.find()) {
                if (matcher.end() == matcher.start()) continue;
                if (first < 0) first = matcher.start();
                matcher.appendReplacement(result, replacement);
                count++;
            }
            matcher.appendTail(result);
            // Replaced as a whole, so that it is a single step for undo
            area.replaceText(first, text.length(), result.substring(first));
            area.moveTo(first);
            countLabel.setText(bundle.getString("find.replaced").formatted(count));
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            updateCount(false);
        }
    }
}
