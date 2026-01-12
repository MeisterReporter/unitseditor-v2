package org.rawedit.unitseditor.components;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

public class InfoComponent extends HBox {

    private final StringProperty tooltipText = new SimpleStringProperty();
    private final ObjectProperty<Node> graphic = new SimpleObjectProperty<>();
    private final DoubleProperty tooltipMaxWidth = new SimpleDoubleProperty(250.0);
    private Tooltip tooltip;

    public InfoComponent() {
        getStyleClass().addAll("button", "icon-button");
        graphic.addListener((obs, oldVal, newVal) -> {
            getChildren().clear();
            if (newVal != null) {
                getChildren().add(newVal);
            }
        });

        tooltipText.addListener((obs, oldVal, newVal) -> updateTooltip());
        tooltipMaxWidth.addListener((obs, oldVal, newVal) -> updateTooltipWidth());
    }

    private void updateTooltip() {
        String text = tooltipText.get();
        if (text != null && !text.isEmpty()) {
            if (tooltip == null) {
                tooltip = new Tooltip(text);
                tooltip.setWrapText(true);
                tooltip.setMaxWidth(tooltipMaxWidth.get());
                Tooltip.install(this, tooltip);
            } else {
                tooltip.setText(text);
            }
        }
    }

    private void updateTooltipWidth() {
        if (tooltip != null) {
            tooltip.setMaxWidth(tooltipMaxWidth.get());
        }
    }

    public void setGraphic(Node node) {
        graphic.set(node);
    }

    public Node getGraphic() {
        return graphic.get();
    }

    public ObjectProperty<Node> graphicProperty() {
        return graphic;
    }

    public void setTooltip(String text) {
        tooltipText.set(text);
    }

    public String getTooltip() {
        return tooltipText.get();
    }

    public StringProperty tooltipProperty() {
        return tooltipText;
    }

    public void setTooltipMaxWidth(double width) {
        tooltipMaxWidth.set(width);
    }

    public double getTooltipMaxWidth() {
        return tooltipMaxWidth.get();
    }

    public DoubleProperty tooltipMaxWidthProperty() {
        return tooltipMaxWidth;
    }
}
