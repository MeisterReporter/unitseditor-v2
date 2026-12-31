package org.rawedit.unitseditor.petroglyph.files.meg;

/**
 * One file inside a {@link MegArchive}.
 *
 * @param name   the name exactly as stored, e.g. {@code DATA\XML\GAMECONSTANTS.XML}
 * @param offset start of the data from the beginning of the archive
 * @param size   size of the data in bytes
 */
public record MegEntry(String name, long offset, int size) {

    /**
     * The stored name with forward slashes.
     */
    public String path() {
        return name.replace('\\', '/');
    }

    public String fileName() {
        String path = path();
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
