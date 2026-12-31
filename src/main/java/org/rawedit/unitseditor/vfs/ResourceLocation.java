package org.rawedit.unitseditor.vfs;

import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive;
import org.rawedit.unitseditor.petroglyph.files.meg.MegEntry;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Where a resource comes from: a loose file, or an entry of an archive.
 *
 * @param path    the path relative to the tier's root in its original spelling, e.g. {@code Data/XML/GameConstants.xml}
 * @param tier    the tier it belongs to
 * @param file    the loose file, or {@code null} for an archive entry
 * @param archive the archive, or {@code null} for a loose file
 * @param entry   the entry in the archive, or {@code null} for a loose file
 */
public record ResourceLocation(String path, DataTier tier, File file, MegArchive archive, MegEntry entry) {

    public boolean isLoose() {
        return file != null;
    }

    public byte[] read() throws IOException {
        return isLoose() ? Files.readAllBytes(file.toPath()) : archive.read(entry);
    }

    public long size() {
        return isLoose() ? file.length() : entry.size();
    }

    public String fileName() {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * A short description of the source for the user, e.g. {@code Forces of Corruption › config.meg}.
     */
    public String describe() {
        return isLoose() ? tier.name() : tier.name() + " › " + archive.file().getName();
    }
}
