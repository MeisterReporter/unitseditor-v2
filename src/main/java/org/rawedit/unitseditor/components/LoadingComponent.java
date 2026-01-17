package org.rawedit.unitseditor.components;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

public class LoadingComponent extends VBox {

    private final StringProperty text = new SimpleStringProperty();
    private final DoubleProperty progress = new SimpleDoubleProperty();

    private final ProgressIndicator circularProgress;
    private final Label label;

    public LoadingComponent() {
        circularProgress = new ProgressIndicator();
        label = new Label();
        label.setWrapText(true);
        label.setMaxWidth(450);

        text.addListener((obs, oldText, newText) -> label.setText(newText));
        progress.addListener((obs, oldProg, newProg) -> circularProgress.setProgress(newProg.doubleValue()));
    }

    // ---------
    // Getter --
    // ---------

    public void setText(String text) {
        this.text.set(text);
    }

    public String getText() {
        return this.text.get();
    }

    public StringProperty textProperty() {
        return text;
    }

    public void setProgress(double prog) {
        this.progress.set(prog);
    }

    public double getProgress() {
        return this.progress.get();
    }

    public DoubleProperty progressProperty() {
        return progress;
    }

}
