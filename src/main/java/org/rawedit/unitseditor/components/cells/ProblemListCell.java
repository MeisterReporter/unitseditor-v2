package org.rawedit.unitseditor.components.cells;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.effect.Blend;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.ColorInput;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.data.OneOf;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;

public class ProblemListCell extends ListCell<OneOf<DisplayableProblem, String>> {

    private final HBox rootA;
    private final SvgImageView icon;
    private final VBox content;
    private final Label message;
    private final Label subMessage;
    private final Label rootB;

    public ProblemListCell() {
        rootA = new HBox();
        rootA.setPadding(new Insets(8));
        rootA.setSpacing(8);
        rootA.setAlignment(Pos.CENTER_LEFT);
        icon = new SvgImageView();
        icon.setFitWidth(32);
        icon.setFitHeight(32);
        icon.setPath("/org/rawedit/unitseditor/assets/icons/error_filled.svg");
        SvgImageView clip = new SvgImageView();
        clip.setFitWidth(32);
        clip.setFitHeight(32);
        clip.setPath("/org/rawedit/unitseditor/assets/icons/error_filled.svg");
        icon.setClip(clip);
        rootA.getChildren().add(icon);

        content = new VBox();
        content.setSpacing(8);
        message = new Label();
        subMessage = new Label();
        subMessage.setOpacity(0.5);
        subMessage.getStyleClass().add("small");
        content.getChildren().addAll(message, subMessage);
        rootA.getChildren().add(content);

        rootB = new Label();
        rootB.setPadding(new Insets(12));
        rootB.getStyleClass().add("header");
    }

    @Override
    protected void updateItem(OneOf<DisplayableProblem, String> item, boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setGraphic(null);
        } else {
            if (item.hasA()) {
                setGraphic(rootA);
                DisplayableProblem p = item.getA();
                message.setText(p.getText());
                subMessage.setText("Cause: %s, Tag: %s".formatted(
                        p.getCause() != null ? p.getCause().getClass().getName() : "n/a",
                        p.getTag()
                ));
                Color color = switch (p.getType()) {
                    case DisplayableProblem.Type.INFO -> Color.WHITE;
                    case DisplayableProblem.Type.WARNING -> Color.ORANGE;
                    case DisplayableProblem.Type.PROBLEM -> Color.RED;
                    case DisplayableProblem.Type.CRITICAL -> Color.VIOLET;
                };
                Blend effect = new Blend(
                        BlendMode.MULTIPLY,
                        new ColorAdjust(),
                        new ColorInput(
                                0, 0,
                                icon.getFitWidth(), icon.getFitHeight(),
                                color
                        )
                );
                icon.setEffect(effect);
            } else if (item.hasB()) {
                String name = item.getB();
                rootB.setText(name);
                setGraphic(rootB);
            } else {
                setGraphic(null);
            }
        }
    }
}
