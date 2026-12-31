package org.rawedit.unitseditor.util.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FileUtilTest {

    @TempDir
    Path temp;

    @Test
    void findsPathsWithoutCase() throws IOException {
        Path file = temp.resolve("DATA/Art/Models/Ship.ALO");
        Files.createDirectories(file.getParent());
        Files.createFile(file);
        assertEquals(file.toFile(), FileUtil.findSubFile(temp.toFile(), "Data", "art", "MODELS", "ship.alo"));
        assertEquals(file.toFile(), FileUtil.findSubFile(temp.toFile(), "Data\\Art/models", " ship.alo "));
        assertEquals(1, FileUtil.listFilesRecursively(temp.toFile(), null).size());
        assertEquals(1, FileUtil.listFilesRecursively(temp.toFile(), "alo").size());
    }

    /** It used to return the last folder that exists, so a missing file looked like an existing one. */
    @Test
    void missingFilesKeepTheirPath() throws IOException {
        Files.createDirectories(temp.resolve("Art"));
        File missing = FileUtil.findSubFile(temp.toFile(), "art", "Models", "x.alo");
        assertEquals(temp.resolve("Art/Models/x.alo").toFile(), missing);
        assertEquals(new File("/nowhere/XML"), FileUtil.findSubFile(new File("/nowhere"), "XML"));
    }
}
