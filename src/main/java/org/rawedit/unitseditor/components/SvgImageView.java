package org.rawedit.unitseditor.components;


import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import org.apache.batik.transcoder.TranscoderException;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.IconManager;

public class SvgImageView extends ImageView {

    /**
     * The path to the SVG file.
     * <p>
     * The path should begin with a '/' from the resources root.
     */
    private final ObjectProperty<String> path = new SimpleObjectProperty<>(SvgImageView.this, "path",
            "");
    private final ObjectProperty<Integer> rasteringSize = new SimpleObjectProperty<>(SvgImageView.this, "size",
            32);

    public SvgImageView() {
        path.addListener((obs, oldPath, newPath) -> updateImage());
        rasteringSize.addListener((obs, oldSize, newSize) -> updateImage());
        updateImage();
    }

    // --------------------
    // Component Methods --
    // --------------------

    private void updateImage() {
        String path = this.path.getValue();
        int size = this.rasteringSize.getValue();
        if (path == null || path.isEmpty()) {
            setImage(null);
            return;
        }
        Image image;
        try {
            image = IconManager.loadSvgIcon(path, size);
        } catch (TranscoderException e) {
            Logger.getClientInstance().error(e);
            return;
        }
        setImage(image);
    }

    // ------------------
    // Getter & Setter --
    // ------------------

    public String getPath() {
        return path.get();
    }

    public void setPath(String value) {
        path.set(value);
    }

    public ObjectProperty<String> pathProperty() {
        return path;
    }

    public Integer getRasteringSize() {
        return rasteringSize.get();
    }

    public void setRasteringSize(Integer value) {
        rasteringSize.set(value);
    }

    public ObjectProperty<Integer> rasteringSizeProperty() {
        return rasteringSize;
    }
}
