package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.AnchorPane;
import org.apache.commons.io.FileUtils;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class TextEditor extends AnchorPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private final CodeArea codeArea;
    private final List<Consumer<Boolean>> unsavedChangesListeners;

    private File file;
    private String content;

    private int initialLine = 0;
    private int initialColumn = 0;

    private boolean dirty = false;
    private boolean loadError = false;

    public TextEditor() {
        unsavedChangesListeners = new ArrayList<>();
        // Init Code Area
        codeArea = new CodeArea();
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));
        AnchorPane.setTopAnchor(codeArea, 0.0);
        AnchorPane.setLeftAnchor(codeArea, 0.0);
        AnchorPane.setRightAnchor(codeArea, 0.0);
        AnchorPane.setBottomAnchor(codeArea, 0.0);
        this.getChildren().add(codeArea);
        codeArea.plainTextChanges().subscribe(change -> setDirty(true));
        // Init Scrollbar
        ScrollBar vBar = new ScrollBar();
        vBar.setOrientation(Orientation.VERTICAL);
        vBar.setMin(0);
        codeArea.totalHeightEstimateProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            vBar.setMax(newVal);
            vBar.setVisibleAmount(getHeight());
            vBar.setVisible(newVal > getHeight());
        });
        codeArea.estimatedScrollYProperty().addListener((obs, oldVal, newVal) -> {
            double fac = newVal / codeArea.getTotalHeightEstimate();
            vBar.setValue(newVal + (getHeight() * fac));
        });
        vBar.valueProperty().addListener((obs, oldVal, newVal) -> {
            double fac = newVal.doubleValue() / vBar.getMax();
            codeArea.scrollYToPixel(newVal.doubleValue() - (getHeight() * fac));
        });
        AnchorPane.setRightAnchor(vBar, 0.0);
        AnchorPane.setTopAnchor(vBar, 0.0);
        AnchorPane.setBottomAnchor(vBar, 0.0);
        ScrollBar hBar = new ScrollBar();
        hBar.setOrientation(Orientation.HORIZONTAL);
        hBar.setMin(0);
        codeArea.totalWidthEstimateProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            hBar.setMax(newVal);
            hBar.setVisibleAmount(getWidth());
            hBar.setVisible(newVal > getWidth());
        });
        codeArea.estimatedScrollXProperty().addListener((obs, oldVal, newVal) -> {
            hBar.setValue(newVal);
        });
        hBar.valueProperty().addListener((obs, oldVal, newVal) -> {
            codeArea.scrollXToPixel(newVal.doubleValue());
        });
        AnchorPane.setBottomAnchor(hBar, 0.0);
        AnchorPane.setLeftAnchor(hBar, 0.0);
        AnchorPane.setRightAnchor(hBar, 0.0);
        this.getChildren().addAll(vBar, hBar);
    }

    // ---------
    // Editor --
    // ---------

    @Override
    public void loadFile(File file) {
        String content;
        try {
            content = FileUtils.readFileToString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            content = "Error loading file";
            loadError = true;
            log.error("Failed to load file: " + file.getAbsolutePath());
            log.error(e);
        }
        this.file = file;
        codeArea.replaceText(content);
        new Thread(() -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            Platform.runLater(() -> {
                codeArea.moveTo(initialLine, initialColumn);
                codeArea.requestFollowCaret();
                codeArea.requestFocus();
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
        if (this.dirty != isDirty) {
            this.dirty = isDirty;
            for (Consumer<Boolean> listener : unsavedChangesListeners) {
                listener.accept(isDirty);
            }
        }
    }
}
