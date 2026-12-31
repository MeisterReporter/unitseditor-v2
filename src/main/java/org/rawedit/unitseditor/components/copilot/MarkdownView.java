package org.rawedit.unitseditor.components.copilot;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListItem;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;

import java.util.List;
import java.util.function.Consumer;

/**
 * Shows Markdown with JavaFX nodes. Much lighter than a web view, so that it can follow an answer while it is written.
 */
public class MarkdownView extends VBox {

    private static final Parser PARSER = Parser.builder().extensions(List.of(TablesExtension.create())).build();

    private String markdown = "";
    private Consumer<String> onLink;

    public MarkdownView() {
        getStyleClass().add("markdown");
    }

    public MarkdownView(String markdown) {
        this();
        setMarkdown(markdown);
    }

    /** Makes links clickable. Without this they are plain text, because a model may write any address. */
    public void setOnLink(Consumer<String> onLink) {
        this.onLink = onLink;
    }

    public String getMarkdown() {
        return markdown;
    }

    public void setMarkdown(String markdown) {
        if (markdown.equals(this.markdown)) return;
        this.markdown = markdown;
        getChildren().clear();
        blocks(PARSER.parse(markdown), this);
    }

    private void blocks(org.commonmark.node.Node parent, VBox target) {
        for (org.commonmark.node.Node n = parent.getFirstChild(); n != null; n = n.getNext()) {
            switch (n) {
                case Heading h -> target.getChildren().add(flow(h, "md-heading", "md-h" + Math.min(h.getLevel(), 4)));
                case Paragraph p -> target.getChildren().add(flow(p, "md-paragraph"));
                case FencedCodeBlock c -> target.getChildren().add(code(c.getLiteral()));
                case IndentedCodeBlock c -> target.getChildren().add(code(c.getLiteral()));
                case HtmlBlock h -> target.getChildren().add(code(h.getLiteral()));
                case BulletList l -> list(l, target, -1);
                case OrderedList l -> list(l, target, l.getMarkerStartNumber() == null ? 1 : l.getMarkerStartNumber());
                case BlockQuote q -> {
                    VBox box = new VBox();
                    box.getStyleClass().addAll("markdown", "md-quote");
                    blocks(q, box);
                    target.getChildren().add(box);
                }
                case ThematicBreak t -> {
                    Region line = new Region();
                    line.getStyleClass().add("md-line");
                    target.getChildren().add(line);
                }
                case TableBlock t -> target.getChildren().add(table(t));
                default -> blocks(n, target);
            }
        }
    }

    private void list(org.commonmark.node.Node list, VBox target, int number) {
        VBox box = new VBox();
        box.getStyleClass().add("md-list");
        for (org.commonmark.node.Node n = list.getFirstChild(); n != null; n = n.getNext()) {
            if (!(n instanceof ListItem)) continue;
            Label marker = new Label(number < 0 ? "•" : number++ + ".");
            marker.getStyleClass().add("md-marker");
            marker.setMinWidth(Region.USE_PREF_SIZE);
            VBox content = new VBox();
            content.getStyleClass().add("md-item");
            HBox.setHgrow(content, Priority.ALWAYS);
            blocks(n, content);
            box.getChildren().add(new HBox(6, marker, content));
        }
        target.getChildren().add(box);
    }

    private TextFlow flow(org.commonmark.node.Node node, String... classes) {
        TextFlow flow = new TextFlow();
        flow.getStyleClass().addAll(classes);
        inline(node, flow, false, false);
        return flow;
    }

    private void inline(org.commonmark.node.Node parent, TextFlow flow, boolean bold, boolean italic) {
        for (org.commonmark.node.Node n = parent.getFirstChild(); n != null; n = n.getNext()) {
            switch (n) {
                case org.commonmark.node.Text t -> text(flow, t.getLiteral(), bold, italic, null);
                case Code c -> text(flow, c.getLiteral(), bold, italic, "md-code");
                case StrongEmphasis s -> inline(s, flow, true, italic);
                case Emphasis e -> inline(e, flow, bold, true);
                case SoftLineBreak s -> text(flow, " ", bold, italic, null);
                case HardLineBreak h -> text(flow, "\n", bold, italic, null);
                case HtmlInline h -> text(flow, h.getLiteral(), bold, italic, "md-code");
                case Link l -> {
                    int first = flow.getChildren().size();
                    inline(l, flow, bold, italic);
                    if (onLink == null) continue;
                    for (Node part : flow.getChildren().subList(first, flow.getChildren().size())) {
                        part.getStyleClass().add("md-link");
                        part.setOnMouseClicked(e -> onLink.accept(l.getDestination()));
                    }
                }
                default -> inline(n, flow, bold, italic);
            }
        }
    }

    private static void text(TextFlow flow, String content, boolean bold, boolean italic, String style) {
        Text text = new Text(content);
        text.getStyleClass().add("md-text");
        if (bold) text.getStyleClass().add("md-bold");
        if (italic) text.getStyleClass().add("md-italic");
        if (style != null) text.getStyleClass().add(style);
        flow.getChildren().add(text);
    }

    private static Node code(String content) {
        String code = content.stripTrailing();
        Label label = new Label(code);
        label.getStyleClass().add("md-block-text");
        label.setMinWidth(Region.USE_PREF_SIZE);
        ScrollPane scroll = new ScrollPane(label);
        scroll.getStyleClass().add("md-block");
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFitToHeight(true);
        scroll.setMinHeight(Region.USE_PREF_SIZE);
        // Scrolling up and down belongs to the conversation
        scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (Math.abs(e.getDeltaY()) > Math.abs(e.getDeltaX()) && scroll.getParent() != null) {
                scroll.getParent().fireEvent(e.copyFor(scroll.getParent(), scroll.getParent()));
                e.consume();
            }
        });
        Button copy = new Button("⧉");
        copy.getStyleClass().addAll("icon-button", "md-copy");
        copy.setFocusTraversable(false);
        copy.setOnAction(e -> {
            ClipboardContent clip = new ClipboardContent();
            clip.putString(code);
            Clipboard.getSystemClipboard().setContent(clip);
        });
        StackPane pane = new StackPane(scroll, copy);
        StackPane.setAlignment(copy, javafx.geometry.Pos.TOP_RIGHT);
        copy.visibleProperty().bind(pane.hoverProperty());
        return pane;
    }

    private Node table(TableBlock table) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("md-table");
        int[] row = {0};
        int columns = 0;
        for (org.commonmark.node.Node part = table.getFirstChild(); part != null; part = part.getNext()) {
            for (org.commonmark.node.Node r = part.getFirstChild(); r != null; r = r.getNext()) {
                if (!(r instanceof TableRow)) continue;
                int column = 0;
                for (org.commonmark.node.Node c = r.getFirstChild(); c != null; c = c.getNext()) {
                    if (!(c instanceof TableCell cell)) continue;
                    TextFlow flow = new TextFlow();
                    flow.getStyleClass().add(cell.isHeader() ? "md-table-header" : "md-table-cell");
                    inline(cell, flow, cell.isHeader(), false);
                    grid.add(flow, column++, row[0]);
                }
                columns = Math.max(columns, column);
                row[0]++;
            }
        }
        for (int i = 0; i < columns; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / columns);
            grid.getColumnConstraints().add(c);
        }
        return grid;
    }
}
