package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.npe.tga.TGAFile;

/**
 * Icons that were added to the texture atlas of the mod in a form. The atlas is written when the editor saves.
 */
public final class Icons {

    private final List<MegaTextureDirectory.Change> changes = new ArrayList<>();
    private final Runnable onChanged;

    public Icons(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    static boolean canImport() {
        MegaTextureDirectory atlas = Instance.getMegaTextureDirectory();
        return atlas != null && atlas.isLoaded();
    }

    /**
     * Adds an image to the atlas.
     *
     * @return its name there, or null if the image could not be read or added
     */
    String add(File file) {
        try {
            BufferedImage image;
            if (file.getName().toLowerCase(Locale.ROOT).endsWith(".tga")) {
                TGAFile tga = new TGAFile(file);
                image = tga.getImage(0, 0, tga.getWidth(), tga.getHeight());
            } else {
                image = ImageIO.read(file);
            }
            // The atlas has the names of the old single files
            String name = file.getName().replaceFirst("\\.[^.]+$", "").toUpperCase(Locale.ROOT) + ".TGA";
            MegaTextureDirectory.Change change = image == null ? null
                    : Instance.getMegaTextureDirectory().addTexture(name, image);
            if (change == null) return null;
            changes.add(change);
            onChanged.run();
            return name;
        } catch (Exception e) {
            Logger.getClientInstance().error(e);
            return null;
        }
    }

    public boolean isChanged() {
        return !changes.isEmpty();
    }

    public void save() {
        if (changes.isEmpty()) return;
        Instance.getMegaTextureDirectory().saveFiles();
        changes.clear();
    }

    /** Takes back what was not saved. */
    public void discard() {
        for (MegaTextureDirectory.Change change : changes.reversed()) change.undo();
        changes.clear();
    }
}
