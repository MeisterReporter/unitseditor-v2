package org.rawedit.unitseditor.components.cells;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.data.PropertyChange;

public class PropertyChangeListCell<P, V> extends ListCell<PropertyChange<P, V>> {

    private final HBox containerA;
    private final Label changedProperty;
    private final ImageView arrowIcon;
    private final Label newValue;
    private final HBox containerB;
    private final ImageView titleIcon;
    private final Label title;

    public PropertyChangeListCell() {
        containerA = new HBox();
        containerA.setSpacing(8);
        containerA.setPadding(new Insets(4, 8, 4, 16));
        containerA.setAlignment(Pos.CENTER_LEFT);
        changedProperty = new Label();
        changedProperty.setStyle("-fx-font-weight: bold;");
        arrowIcon = new SvgImageView();
        arrowIcon.setFitHeight(24);
        arrowIcon.setFitWidth(24);
        ((SvgImageView) arrowIcon).setPath("/org/rawedit/unitseditor/assets/icons/arrow_right.svg");
        newValue = new Label();
        containerA.getChildren().addAll(changedProperty, arrowIcon, newValue);

        containerB = new HBox();
        containerB.setSpacing(8);
        containerB.setPadding(new Insets(4));
        containerB.setAlignment(Pos.CENTER_LEFT);
        titleIcon = new ImageView();
        title = new Label();
        title.getStyleClass().add("header");
        containerB.getChildren().addAll(titleIcon, title);
    }

    @Override
    protected void updateItem(PropertyChange<P, V> item, boolean empty) {
        super.updateItem(item, empty);

        if (item == null || empty) {
            setGraphic(null);
        } else if (item.getValue() != null) {
            setGraphic(containerA);
            changedProperty.setText(item.getProperty().toString());
            newValue.setText(item.getValue().toString());
        } else {
            setGraphic(containerB);
            title.setText(item.getProperty().toString());
            if (item.getIconPath() != null && !item.getIconPath().isEmpty()) {
                titleIcon.setImage(new Image(item.getIconPath()));
                titleIcon.setFitWidth(24);
                titleIcon.setFitHeight(24);
                titleIcon.setVisible(true);
                titleIcon.setManaged(true);
            } else {
                titleIcon.setImage(null);
                titleIcon.setVisible(false);
                titleIcon.setManaged(false);
            }
        }
    }
}
