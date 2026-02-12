package org.rawedit.unitseditor;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import org.apache.batik.transcoder.TranscoderException;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.rawedit.logging.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class IconManager {

    private static final Logger log = Logger.getClientInstance();

    private static final String ICON_BASE_PATH = "/org/rawedit/unitseditor/assets/file-icons/";
    private static final Map<String, Image> cache = new HashMap<>();
    private static final int DEFAULT_SIZE = 16;

    // Icon names as constants
    public static final String FOLDER = "folder/folder.svg";
    public static final String FOLDER_OPEN = "folder/folder-open.svg";
    public static final String FILE = "file.svg";

    public static Image getIcon(String iconName) {
        return getIcon(iconName, DEFAULT_SIZE);
    }

    /**
     * Loads an icon and caches it
     */
    public static Image getIcon(String iconName, int size) {
        synchronized (cache) {
            String key = iconName + "@" + size;
            return cache.computeIfAbsent(key, name -> {
                try {
                    if (iconName.toLowerCase().endsWith(".svg")) {
                        return Objects.requireNonNull(loadSvgIcon(ICON_BASE_PATH + iconName, size));
                    } else {
                        return new Image(
                                Objects.requireNonNull(
                                        IconManager.class.getResourceAsStream(ICON_BASE_PATH + iconName)));
                    }
                } catch (Exception e) {
                    log.error("Failed to load icon: " + name);
                    log.error(e);
                    return null;
                }
            });
        }
    }

    /**
     * Creates an ImageView with the icon
     */
    public static ImageView createIconView(String iconName) {
        return createIconView(iconName, DEFAULT_SIZE);
    }

    /**
     * Creates an ImageView with the specified size
     */
    public static ImageView createIconView(String iconName, int size) {
        Image image = getIcon(iconName);
        if (image == null) return new ImageView();

        ImageView view = new ImageView(image);
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    /**
     * Icon determined by file extension
     */
    public static String getIconForFile(String filename) {
        if (filename == null) return FILE;

        String lower = filename.toLowerCase();
        String[] parts = lower.split("\\.");
        String ext = parts[parts.length - 1];

        String potentialPath = ICON_BASE_PATH + ext + ".svg";
        InputStream stream = IconManager.class.getResourceAsStream(potentialPath);
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException e) {
                log.error(e);
                return FILE;
            }
            return ext + ".svg";
        }

        return FILE;
    }

    /**
     * Clears the cache (e.g., on theme change)
     */
    public static void clearCache() {
        cache.clear();
    }

    public static Image loadSvgIcon(String svgPath, int size) throws TranscoderException {
        InputStream svgStream = IconManager.class.getResourceAsStream(svgPath);

        // SVG → PNG
        PNGTranscoder transcoder = new PNGTranscoder();
        transcoder.addTranscodingHint(PNGTranscoder.KEY_WIDTH, (float) size);
        transcoder.addTranscodingHint(PNGTranscoder.KEY_HEIGHT, (float) size);

        TranscoderInput input = new TranscoderInput(svgStream);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        TranscoderOutput output = new TranscoderOutput(outputStream);

        transcoder.transcode(input, output);

        // Load as JavaFX image
        ByteArrayInputStream imageStream = new ByteArrayInputStream(outputStream.toByteArray());
        return new Image(imageStream);
    }
}
