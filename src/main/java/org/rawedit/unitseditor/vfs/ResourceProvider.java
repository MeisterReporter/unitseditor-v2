package org.rawedit.unitseditor.vfs;

/**
 * Finds the bytes the game would load for a data-relative path.
 */
public interface ResourceProvider {

    /**
     * Reads a resource.
     *
     * @param path e.g. {@code Data/Art/Shaders/MeshAlpha.fxo}, in any case, with {@code /} or {@code \}
     *
     * @return the bytes, or {@code null} if no tier has the file or it cannot be read
     */
    byte[] read(String path);

    /**
     * Whether any tier has the file.
     */
    boolean exists(String path);
}
