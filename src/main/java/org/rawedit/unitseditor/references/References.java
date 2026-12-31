package org.rawedit.unitseditor.references;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.vfs.ResourceIndex;

/**
 * The names of the open project.
 */
public final class References {

    private static ReferenceSource current;

    static {
        Instance.addFilesChangedListener(files -> {
            ReferenceSource source;
            synchronized (References.class) {
                source = current;
            }
            if (source != null) source.filesChanged(files);
        });
    }

    private References() {
    }

    /**
     * The names of the open project, or null while it is still being loaded.
     */
    public static synchronized ReferenceSource current() {
        ResourceIndex resources = Instance.getResources();
        if (resources == null || !Instance.whenLoaded().isDone()) return null;
        if (current == null || current.resources() != resources || current.names() != Instance.getIdentifiers()) {
            current = new ReferenceSource(resources, Instance.getIdentifiers(), Instance::getLanguageCollection, () -> {
                MegaTextureDirectory atlas = Instance.getMegaTextureDirectory();
                return atlas != null && atlas.isLoaded() ? atlas.getTextureDirectory().getKeys() : null;
            });
        }
        return current;
    }
}
